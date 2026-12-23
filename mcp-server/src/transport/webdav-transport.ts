import type { WebDavConfig } from '../config.js'
import { sha256Hex } from '../protocol/hash.js'
import {
  CloudStorageError,
  type CommitBatchRequest,
  type CommitBatchResult,
  type StorageTransport,
} from './storage-transport.js'

const PROPFIND_RESOURCETYPE_BODY = `<?xml version="1.0" encoding="utf-8"?>
<d:propfind xmlns:d="DAV:"><d:prop><d:resourcetype/></d:prop></d:propfind>`

export class WebDavStorageTransport implements StorageTransport {
  readonly provider = 'webdav' as const
  readonly displayTarget: string
  readonly cacheScopeKey: string

  private readonly config: WebDavConfig
  private readonly fetchFn: typeof fetch
  private readonly authHeader: string
  private readonly ensuredDirs = new Set<string>()

  constructor(config: WebDavConfig, fetchFn: typeof fetch = globalThis.fetch) {
    this.config = config
    this.fetchFn = fetchFn
    this.displayTarget = config.displayTarget
    this.authHeader = `Basic ${Buffer.from(`${config.username}:${config.password}`, 'utf8').toString('base64')}`
    this.cacheScopeKey = sha256Hex(
      `webdav|${config.serverUrl}|${config.remoteDir}|${config.username}`
    ).slice(0, 16)
  }

  private buildUrl(relativePath = '', trailingSlash = false): string {
    const base = new URL(
      this.config.serverUrl.endsWith('/') ? this.config.serverUrl : `${this.config.serverUrl}/`
    )
    const segments: string[] = []
    for (const seg of this.config.remoteDir.split('/')) {
      if (seg.trim().length > 0) segments.push(seg.trim())
    }
    for (const seg of relativePath.replace(/\\/g, '/').split('/')) {
      if (seg.trim().length > 0) segments.push(seg.trim())
    }
    const basePath = base.pathname.replace(/\/+$/, '')
    const encodedTail = segments.map((s) => encodeURIComponent(s)).join('/')
    base.pathname = encodedTail ? `${basePath}/${encodedTail}` : `${basePath}/`
    let built = base.toString()
    if (trailingSlash && !built.endsWith('/')) built += '/'
    return built
  }

  private buildBaseOnlyUrl(): string {
    return this.config.serverUrl.endsWith('/')
      ? this.config.serverUrl
      : `${this.config.serverUrl}/`
  }

  private parseRetryAfter(resp: Response): number | undefined {
    const header = resp.headers.get('retry-after')
    if (!header) return undefined
    const parsed = Number(header.trim())
    return Number.isFinite(parsed) && parsed > 0 ? Math.ceil(parsed) : undefined
  }

  private mapHttpError(status: number, pathHint = '', retryAfter?: number): CloudStorageError {
    let message: string
    switch (status) {
      case 401:
        message = 'WebDAV authentication failed (401): check username and app password.'
        break
      case 403:
        message = 'WebDAV access denied (403): check account permissions or remote directory.'
        break
      case 404:
        message = `WebDAV path not found (404): ${pathHint || this.config.remoteDir}`
        break
      case 405:
        message = 'WebDAV server rejected method (405): check server URL.'
        break
      case 409:
        message = `WebDAV parent directory missing or conflict (409): ${pathHint}`
        break
      case 423:
        message = 'WebDAV resource is locked (423). Please retry later.'
        break
      case 429:
        message = 'WebDAV rate limit reached (429). Please retry later.'
        break
      case 503:
        message = 'WebDAV service temporarily unavailable or rate-limited (503).'
        break
      case 507:
        message = 'WebDAV insufficient storage space (507).'
        break
      default:
        message = `WebDAV request failed (HTTP ${status})${pathHint ? `: ${pathHint}` : ''}`
    }
    return new CloudStorageError(message, {
      statusCode: status,
      isConflict: status === 409 || status === 423,
      isRateLimited: status === 429 || status === 503,
      retryAfterSeconds: retryAfter,
    })
  }

  private async ensureDirectoryChain(relativeDir: string): Promise<void> {
    const segments: string[] = []
    for (const seg of this.config.remoteDir.split('/')) {
      if (seg.trim().length > 0) segments.push(seg.trim())
    }
    for (const seg of relativeDir.replace(/\\/g, '/').split('/')) {
      if (seg.trim().length > 0) segments.push(seg.trim())
    }
    if (segments.length === 0) return

    const base = new URL(this.buildBaseOnlyUrl())
    const basePath = base.pathname.replace(/\/+$/, '')
    const accumulated: string[] = []

    for (const segment of segments) {
      accumulated.push(segment)
      const dirUrl = new URL(base.toString())
      dirUrl.pathname = `${basePath}/${accumulated.map((s) => encodeURIComponent(s)).join('/')}/`
      const urlStr = dirUrl.toString()
      if (this.ensuredDirs.has(urlStr)) continue

      const resp = await this.fetchFn(urlStr, {
        method: 'MKCOL',
        headers: {
          Authorization: this.authHeader,
        },
      })
      const code = resp.status
      // 201 Created, 200/204, 301/302, 405 Method Not Allowed (already exists)
      if ((code >= 200 && code < 300) || code === 301 || code === 302 || code === 405) {
        this.ensuredDirs.add(urlStr)
      } else {
        throw this.mapHttpError(code, accumulated.join('/'), this.parseRetryAfter(resp))
      }
    }
  }

  private async putSingleFile(
    relativePath: string,
    bytes: Uint8Array,
    contentType = 'application/json; charset=utf-8'
  ): Promise<void> {
    const url = this.buildUrl(relativePath)
    const executePut = async () =>
      this.fetchFn(url, {
        method: 'PUT',
        headers: {
          Authorization: this.authHeader,
          'Content-Type': contentType,
        },
        body: Buffer.from(bytes),
      })

    let resp = await executePut()
    if (resp.status === 404 || resp.status === 409) {
      this.ensuredDirs.clear()
      const cleaned = relativePath.replace(/\\/g, '/').replace(/^\/+|\/+$/g, '')
      const parentDir = cleaned.includes('/') ? cleaned.slice(0, cleaned.lastIndexOf('/')) : ''
      await this.ensureDirectoryChain(parentDir)
      resp = await executePut()
    }
    if (!resp.ok) {
      throw this.mapHttpError(resp.status, relativePath, this.parseRetryAfter(resp))
    }
  }

  private async deleteSingleFile(relativePath: string): Promise<void> {
    const url = this.buildUrl(relativePath)
    const resp = await this.fetchFn(url, {
      method: 'DELETE',
      headers: {
        Authorization: this.authHeader,
      },
    })
    if (!resp.ok && resp.status !== 404) {
      throw this.mapHttpError(resp.status, relativePath, this.parseRetryAfter(resp))
    }
  }

  async testConnection(): Promise<string> {
    const baseUrl = this.buildBaseOnlyUrl()
    const probeResp = await this.fetchFn(baseUrl, {
      method: 'PROPFIND',
      headers: {
        Authorization: this.authHeader,
        Depth: '0',
        'Content-Type': 'application/xml; charset=utf-8',
      },
      body: PROPFIND_RESOURCETYPE_BODY,
    })
    const probeCode = probeResp.status
    if ((probeCode < 200 || probeCode >= 300) && probeCode !== 207) {
      if (probeCode === 401 || probeCode === 403 || probeCode === 429 || probeCode >= 500) {
        throw this.mapHttpError(probeCode, '', this.parseRetryAfter(probeResp))
      }
    }

    this.ensuredDirs.clear()
    await this.ensureDirectoryChain('')

    const indexResp = await this.fetchFn(this.buildUrl('sync_index.json'), {
      method: 'GET',
      headers: { Authorization: this.authHeader },
    })
    if (!indexResp.ok && indexResp.status !== 404) {
      throw this.mapHttpError(indexResp.status, 'sync_index.json', this.parseRetryAfter(indexResp))
    }

    return `Connected to WebDAV sync folder ${this.displayTarget} with read/write access.`
  }

  async getBytes(relativePath: string): Promise<Uint8Array | null> {
    const url = this.buildUrl(relativePath)
    const resp = await this.fetchFn(url, {
      method: 'GET',
      headers: { Authorization: this.authHeader },
    })
    if (resp.status === 404) return null
    if (!resp.ok) {
      throw this.mapHttpError(resp.status, relativePath, this.parseRetryAfter(resp))
    }
    return new Uint8Array(await resp.arrayBuffer())
  }

  private parsePropfindEntries(
    xml: string,
    rootPathname: string
  ): { files: string[]; subdirs: string[] } {
    const files: string[] = []
    const subdirs: string[] = []
    const normalizedRoot = rootPathname.replace(/\/+$/, '') + '/'

    const responseBlocks = xml.match(/<(?:[a-z0-9_-]+:)?response\b[\s\S]*?<\/(?:[a-z0-9_-]+:)?response>/gi) ?? []
    for (const block of responseBlocks) {
      const hrefMatch = /<(?:[a-z0-9_-]+:)?href\b[^>]*>([\s\S]*?)<\/(?:[a-z0-9_-]+:)?href>/i.exec(block)
      if (!hrefMatch) continue
      const rawHref = hrefMatch[1].trim()
      let pathname: string
      try {
        pathname = rawHref.startsWith('http://') || rawHref.startsWith('https://')
          ? new URL(rawHref).pathname
          : rawHref
      } catch {
        pathname = rawHref
      }

      const decodedPath = pathname
        .split('/')
        .map((seg) => {
          try {
            return decodeURIComponent(seg)
          } catch {
            return seg
          }
        })
        .join('/')

      if (!decodedPath.startsWith(normalizedRoot)) continue
      const rel = decodedPath.slice(normalizedRoot.length).replace(/\/+$/, '')
      if (!rel) continue

      const isCollection =
        /<(?:[a-z0-9_-]+:)?collection\b/i.test(block) || pathname.endsWith('/')
      if (isCollection) {
        subdirs.push(rel)
      } else {
        files.push(rel)
      }
    }

    return { files, subdirs }
  }

  async listFiles(relativePrefix: string): Promise<string[]> {
    const cleanPrefix = relativePrefix.replace(/\\/g, '/').replace(/^\/+|\/+$/g, '')
    const rootPathname = new URL(this.buildUrl('', true)).pathname
      .split('/')
      .map((s) => {
        try {
          return decodeURIComponent(s)
        } catch {
          return s
        }
      })
      .join('/')

    const collectedFiles = new Set<string>()
    const visitedDirs = new Set<string>()

    const walk = async (dirRel: string, depth: number) => {
      if (depth > 4 || visitedDirs.has(dirRel)) return
      visitedDirs.add(dirRel)

      const url = this.buildUrl(dirRel, true)
      const resp = await this.fetchFn(url, {
        method: 'PROPFIND',
        headers: {
          Authorization: this.authHeader,
          Depth: '1',
          'Content-Type': 'application/xml; charset=utf-8',
        },
        body: PROPFIND_RESOURCETYPE_BODY,
      })

      if (resp.status === 404) return
      if (!resp.ok && resp.status !== 207) {
        throw this.mapHttpError(resp.status, dirRel, this.parseRetryAfter(resp))
      }

      const xml = await resp.text()
      const { files, subdirs } = this.parsePropfindEntries(xml, rootPathname)
      for (const f of files) {
        if (!cleanPrefix || f.startsWith(`${cleanPrefix}/`) || f === cleanPrefix) {
          collectedFiles.add(f)
        }
      }
      for (const sub of subdirs) {
        if (sub !== dirRel && (!cleanPrefix || sub.startsWith(`${cleanPrefix}/`) || sub === cleanPrefix)) {
          await walk(sub, depth + 1)
        }
      }
    }

    await walk(cleanPrefix, 0)
    return Array.from(collectedFiles).sort()
  }

  async commitBatch(request: CommitBatchRequest): Promise<CommitBatchResult> {
    // Write non-index files first (backups & note payloads), then deletes, then sync_index.json last
    const indexWrites = request.writes.filter((w) => w.relativePath === 'sync_index.json')
    const otherWrites = request.writes.filter((w) => w.relativePath !== 'sync_index.json')

    for (const write of otherWrites) {
      await this.putSingleFile(write.relativePath, write.bytes, write.contentType)
    }
    for (const delPath of request.deletes ?? []) {
      await this.deleteSingleFile(delPath)
    }
    for (const write of indexWrites) {
      await this.putSingleFile(write.relativePath, write.bytes, write.contentType)
    }
    return {}
  }
}

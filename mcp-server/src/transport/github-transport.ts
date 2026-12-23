import type { GitHubConfig } from '../config.js'
import { sha256Hex } from '../protocol/hash.js'
import {
  CloudStorageError,
  type CommitBatchRequest,
  type CommitBatchResult,
  type RemoteCommitSummary,
  type StorageTransport,
} from './storage-transport.js'

const API_BASE = 'https://api.github.com'
const ACCEPT_JSON = 'application/vnd.github+json'
const ACCEPT_RAW = 'application/vnd.github.raw+json'
const API_VERSION = '2022-11-28'
const USER_AGENT = 'KoriNote-MCP-Server'

interface RemoteTreeEntry {
  sha: string
  size?: number
}

interface TreeSnapshot {
  commitSha: string
  treeSha: string
  truncated: boolean
  isRepoEmpty: boolean
  blobs: Map<string, RemoteTreeEntry>
}

export class GitHubStorageTransport implements StorageTransport {
  readonly provider = 'github' as const
  readonly displayTarget: string
  readonly cacheScopeKey: string

  private readonly config: GitHubConfig
  private readonly fetchFn: typeof fetch
  private cachedSnapshot: TreeSnapshot | null = null

  constructor(config: GitHubConfig, fetchFn: typeof fetch = globalThis.fetch) {
    this.config = config
    this.fetchFn = fetchFn
    this.displayTarget = config.displayTarget
    this.cacheScopeKey = sha256Hex(
      `github|${config.repository}|${config.branch}|${config.remoteDir}`
    ).slice(0, 16)
  }

  private fullRepoPath(relativePath: string): string {
    const parts: string[] = []
    for (const seg of this.config.remoteDir.split('/')) {
      if (seg.trim().length > 0) parts.push(seg.trim())
    }
    for (const seg of relativePath.replace(/\\/g, '/').split('/')) {
      if (seg.trim().length > 0) parts.push(seg.trim())
    }
    return parts.join('/')
  }

  private toRelativePath(repoPath: string): string | null {
    const prefix = this.config.remoteDir
      ? `${this.config.remoteDir.replace(/^\/+|\/+$/g, '')}/`
      : ''
    if (prefix) {
      if (!repoPath.startsWith(prefix)) return null
      return repoPath.slice(prefix.length)
    }
    return repoPath
  }

  private repoApiUrl(...segments: string[]): string {
    const encodedParts = [
      'repos',
      encodeURIComponent(this.config.owner),
      encodeURIComponent(this.config.repoName),
    ]
    for (const seg of segments) {
      for (const part of seg.split('/').filter((p) => p.length > 0)) {
        encodedParts.push(encodeURIComponent(part))
      }
    }
    return `${API_BASE}/${encodedParts.join('/')}`
  }

  private buildHeaders(accept = ACCEPT_JSON, extra?: Record<string, string>): Record<string, string> {
    return {
      Authorization: `Bearer ${this.config.token}`,
      Accept: accept,
      'X-GitHub-Api-Version': API_VERSION,
      'User-Agent': USER_AGENT,
      ...extra,
    }
  }

  private parseRetryAfter(resp: Response): number | undefined {
    const retryAfter = resp.headers.get('retry-after')
    if (retryAfter) {
      const parsed = Number(retryAfter.trim())
      if (Number.isFinite(parsed) && parsed > 0) return Math.ceil(parsed)
    }
    const remaining = resp.headers.get('x-ratelimit-remaining')
    const reset = resp.headers.get('x-ratelimit-reset')
    if (remaining === '0' && reset) {
      const resetEpoch = Number(reset.trim())
      const nowEpoch = Math.floor(Date.now() / 1000)
      if (Number.isFinite(resetEpoch) && resetEpoch > nowEpoch) {
        return resetEpoch - nowEpoch
      }
    }
    return undefined
  }

  private async mapHttpError(resp: Response, hint = ''): Promise<CloudStorageError> {
    const code = resp.status
    let apiMsg = ''
    try {
      const text = await resp.text()
      const parsed = JSON.parse(text) as { message?: string }
      if (typeof parsed?.message === 'string') apiMsg = parsed.message
    } catch {
      // ignore non-json error body
    }

    const retryAfter = this.parseRetryAfter(resp)
    const isRateLimit =
      code === 429 ||
      (code === 403 &&
        (retryAfter !== undefined || apiMsg.toLowerCase().includes('rate limit')))

    if (isRateLimit) {
      return new CloudStorageError('GitHub API rate limit reached. Please retry later.', {
        statusCode: 429,
        isRateLimited: true,
        retryAfterSeconds: retryAfter,
      })
    }

    let message: string
    switch (code) {
      case 401:
        message = 'GitHub token invalid or expired (401). Please check KORINOTE_GITHUB_TOKEN.'
        break
      case 403:
        message = `GitHub permission denied (403): verify Contents read/write access on ${this.config.repository}.`
        break
      case 404:
        message = `GitHub repository or path not found (404): ${hint || this.config.repository}.`
        break
      case 409:
        message = `GitHub repository conflict (409): ${apiMsg || 'Please retry.'}`
        break
      case 422:
        message = `GitHub commit rejected (422): ${apiMsg || 'Remote branch has new commits; re-read and retry.'}`
        break
      default:
        message = `GitHub API error (HTTP ${code})${apiMsg ? `: ${apiMsg}` : ''}`
    }

    return new CloudStorageError(message, {
      statusCode: code,
      isConflict: code === 409 || code === 422,
      retryAfterSeconds: retryAfter,
    })
  }

  private async fetchRepoMetadata(): Promise<{
    isPrivate: boolean
    defaultBranch: string
    size: number
    canPush?: boolean
  }> {
    const resp = await this.fetchFn(this.repoApiUrl(), {
      method: 'GET',
      headers: this.buildHeaders(),
    })
    if (!resp.ok) {
      throw await this.mapHttpError(resp, this.config.repository)
    }
    const data = (await resp.json()) as {
      private?: boolean
      default_branch?: string
      size?: number
      permissions?: { push?: boolean }
    }
    return {
      isPrivate: Boolean(data.private),
      defaultBranch: data.default_branch || 'main',
      size: typeof data.size === 'number' ? data.size : 0,
      canPush: data.permissions?.push,
    }
  }

  private async fetchHeadRefSha(): Promise<{ sha: string | null; isRepoEmpty: boolean }> {
    const refUrl = this.repoApiUrl('git', 'ref', 'heads', this.config.branch)
    const resp = await this.fetchFn(refUrl, {
      method: 'GET',
      headers: this.buildHeaders(),
    })
    if (resp.ok) {
      const parsed = (await resp.json()) as { object?: { sha?: string } }
      const sha = parsed?.object?.sha
      if (!sha) {
        throw new CloudStorageError('GitHub branch ref response missing commit SHA.')
      }
      return { sha, isRepoEmpty: false }
    }
    if (resp.status === 409) {
      return { sha: null, isRepoEmpty: true }
    }
    if (resp.status === 404) {
      const repo = await this.fetchRepoMetadata()
      if (repo.size === 0) {
        return { sha: null, isRepoEmpty: true }
      }
      throw new CloudStorageError(
        `Branch "${this.config.branch}" not found (default branch is "${repo.defaultBranch}").`,
        { statusCode: 404 }
      )
    }
    throw await this.mapHttpError(resp, this.config.branch)
  }

  private async loadFreshTreeSnapshot(forceRefresh = false): Promise<TreeSnapshot> {
    const { sha, isRepoEmpty } = await this.fetchHeadRefSha()
    if (isRepoEmpty || !sha) {
      const emptySnap: TreeSnapshot = {
        commitSha: '',
        treeSha: '',
        truncated: false,
        isRepoEmpty: true,
        blobs: new Map(),
      }
      this.cachedSnapshot = emptySnap
      return emptySnap
    }

    if (!forceRefresh && this.cachedSnapshot && this.cachedSnapshot.commitSha === sha) {
      return this.cachedSnapshot
    }

    const commitResp = await this.fetchFn(this.repoApiUrl('git', 'commits', sha), {
      method: 'GET',
      headers: this.buildHeaders(),
    })
    if (!commitResp.ok) {
      throw await this.mapHttpError(commitResp, `git/commits/${sha}`)
    }
    const commitData = (await commitResp.json()) as { tree?: { sha?: string } }
    const treeSha = commitData?.tree?.sha
    if (!treeSha) {
      throw new CloudStorageError('GitHub commit response missing tree SHA.')
    }

    const treeUrl = `${this.repoApiUrl('git', 'trees', treeSha)}?recursive=1`
    const treeResp = await this.fetchFn(treeUrl, {
      method: 'GET',
      headers: this.buildHeaders(),
    })
    if (!treeResp.ok) {
      throw await this.mapHttpError(treeResp, `git/trees/${treeSha}`)
    }
    const treeData = (await treeResp.json()) as {
      truncated?: boolean
      tree?: Array<{ path?: string; type?: string; sha?: string; size?: number }>
    }

    const blobs = new Map<string, RemoteTreeEntry>()
    for (const item of treeData.tree ?? []) {
      if (item.type === 'blob' && item.path && item.sha) {
        blobs.set(item.path, { sha: item.sha, size: item.size })
      }
    }

    const snap: TreeSnapshot = {
      commitSha: sha,
      treeSha,
      truncated: Boolean(treeData.truncated),
      isRepoEmpty: false,
      blobs,
    }
    this.cachedSnapshot = snap
    return snap
  }

  private async ensureRepoInitialized(snapshot: TreeSnapshot): Promise<TreeSnapshot> {
    if (!snapshot.isRepoEmpty && snapshot.commitSha && snapshot.treeSha) {
      return snapshot
    }

    const markerPath = this.fullRepoPath('.korinote-sync')
    const contentBase64 = Buffer.from('KoriNote cloud sync storage\n', 'utf8').toString('base64')
    const resp = await this.fetchFn(this.repoApiUrl('contents', markerPath), {
      method: 'PUT',
      headers: this.buildHeaders(ACCEPT_JSON, { 'Content-Type': 'application/json; charset=utf-8' }),
      body: JSON.stringify({
        message: 'Initialize KoriNote sync',
        content: contentBase64,
        branch: this.config.branch,
      }),
    })
    if (!resp.ok) {
      throw await this.mapHttpError(resp, markerPath)
    }
    const data = (await resp.json()) as {
      content?: { sha?: string; size?: number }
      commit?: { sha?: string; tree?: { sha?: string } }
    }
    const commitSha = data.commit?.sha
    const treeSha = data.commit?.tree?.sha
    if (!commitSha || !treeSha) {
      throw new CloudStorageError('GitHub repository initialization response missing commit/tree SHA.')
    }
    const blobs = new Map<string, RemoteTreeEntry>()
    if (data.content?.sha) {
      blobs.set(markerPath, { sha: data.content.sha, size: data.content.size })
    }
    const initialized: TreeSnapshot = {
      commitSha,
      treeSha,
      truncated: false,
      isRepoEmpty: false,
      blobs,
    }
    this.cachedSnapshot = initialized
    return initialized
  }

  private async createBlob(bytes: Uint8Array): Promise<string> {
    const resp = await this.fetchFn(this.repoApiUrl('git', 'blobs'), {
      method: 'POST',
      headers: this.buildHeaders(ACCEPT_JSON, { 'Content-Type': 'application/json; charset=utf-8' }),
      body: JSON.stringify({
        content: Buffer.from(bytes).toString('base64'),
        encoding: 'base64',
      }),
    })
    if (!resp.ok) {
      throw await this.mapHttpError(resp, 'git/blobs')
    }
    const data = (await resp.json()) as { sha?: string }
    if (!data.sha) {
      throw new CloudStorageError('GitHub create blob response missing SHA.')
    }
    return data.sha
  }

  async testConnection(): Promise<string> {
    const repo = await this.fetchRepoMetadata()
    if (repo.canPush === false) {
      throw new CloudStorageError(
        `Token does not have push access to ${this.config.repository}. Grant Contents: Read and write.`,
        { statusCode: 403 }
      )
    }
    const privacyWarning = !repo.isPrivate
      ? ' (WARNING: Repository is public! Consider making it private to protect your notes.)'
      : ''
    const { isRepoEmpty } = await this.fetchHeadRefSha()
    if (isRepoEmpty) {
      return `Connected to empty GitHub repo ${this.config.repository} (${this.config.branch}); will auto-initialize on first write.${privacyWarning}`
    }
    return `Connected to GitHub repo ${this.config.repository} (${this.config.branch}) with read/write access.${privacyWarning}`
  }

  async getRemoteHeadToken(): Promise<string | null> {
    const snap = await this.loadFreshTreeSnapshot(false)
    return snap.isRepoEmpty ? null : snap.commitSha
  }

  async getBytes(relativePath: string): Promise<Uint8Array | null> {
    // Always refresh ref for sync_index.json to avoid stale reads; reuse snapshot for notes in the same head
    const forceCheckRef = relativePath === 'sync_index.json' || !this.cachedSnapshot
    const snap = forceCheckRef
      ? await this.loadFreshTreeSnapshot(false)
      : this.cachedSnapshot!

    if (snap.isRepoEmpty) return null

    const repoPath = this.fullRepoPath(relativePath)
    const entry = snap.blobs.get(repoPath)
    if (entry) {
      const resp = await this.fetchFn(this.repoApiUrl('git', 'blobs', entry.sha), {
        method: 'GET',
        headers: this.buildHeaders(ACCEPT_RAW),
      })
      if (resp.status === 404) return null
      if (!resp.ok) throw await this.mapHttpError(resp, repoPath)
      return new Uint8Array(await resp.arrayBuffer())
    }

    if (!snap.truncated) {
      return null
    }

    // Fallback for truncated huge trees
    const contentsUrl = `${this.repoApiUrl('contents', repoPath)}?ref=${encodeURIComponent(this.config.branch)}`
    const resp = await this.fetchFn(contentsUrl, {
      method: 'GET',
      headers: this.buildHeaders(ACCEPT_RAW),
    })
    if (resp.status === 404) return null
    if (!resp.ok) throw await this.mapHttpError(resp, repoPath)
    return new Uint8Array(await resp.arrayBuffer())
  }

  async listFiles(relativePrefix: string): Promise<string[]> {
    const snap = await this.loadFreshTreeSnapshot(false)
    if (snap.isRepoEmpty) return []
    const fullPrefix = this.fullRepoPath(relativePrefix)
    const normalizedPrefix = fullPrefix ? `${fullPrefix.replace(/\/+$/, '')}/` : ''
    const results: string[] = []
    for (const repoPath of snap.blobs.keys()) {
      if (!normalizedPrefix || repoPath.startsWith(normalizedPrefix) || repoPath === fullPrefix) {
        const rel = this.toRelativePath(repoPath)
        if (rel !== null) {
          results.push(rel)
        }
      }
    }
    return results.sort()
  }

  async commitBatch(request: CommitBatchRequest): Promise<CommitBatchResult> {
    let snap = await this.loadFreshTreeSnapshot(false)

    if (
      request.expectedBaseRefSha &&
      snap.commitSha &&
      snap.commitSha !== request.expectedBaseRefSha
    ) {
      throw new CloudStorageError(
        'Remote GitHub branch advanced since last read (concurrent edit detected). Please re-read and retry.',
        { statusCode: 422, isConflict: true }
      )
    }

    snap = await this.ensureRepoInitialized(snap)

    const pendingTreeEntries: Array<{
      path: string
      mode: '100644'
      type: 'blob'
      sha: string | null
    }> = []
    const stagedBlobSizes = new Map<string, number>()

    // Upload blobs with bounded concurrency (4)
    const writes = request.writes
    const concurrency = 4
    let cursor = 0
    const uploadResults: Array<{ repoPath: string; sha: string; size: number }> = []

    const worker = async () => {
      while (cursor < writes.length) {
        const idx = cursor++
        const item = writes[idx]
        const repoPath = this.fullRepoPath(item.relativePath)
        const sha = await this.createBlob(item.bytes)
        uploadResults[idx] = { repoPath, sha, size: item.bytes.byteLength }
      }
    }
    await Promise.all(Array.from({ length: Math.min(concurrency, writes.length) }, () => worker()))

    const writtenPaths = new Set<string>()
    for (const res of uploadResults) {
      writtenPaths.add(res.repoPath)
      stagedBlobSizes.set(res.repoPath, res.size)
      pendingTreeEntries.push({
        path: res.repoPath,
        mode: '100644',
        type: 'blob',
        sha: res.sha,
      })
    }

    for (const delRelPath of request.deletes ?? []) {
      const repoPath = this.fullRepoPath(delRelPath)
      if (!writtenPaths.has(repoPath) && snap.blobs.has(repoPath)) {
        pendingTreeEntries.push({
          path: repoPath,
          mode: '100644',
          type: 'blob',
          sha: null,
        })
      }
    }

    if (pendingTreeEntries.length === 0) {
      return { commitSha: snap.commitSha }
    }

    // 1. Create single Git tree
    const treeResp = await this.fetchFn(this.repoApiUrl('git', 'trees'), {
      method: 'POST',
      headers: this.buildHeaders(ACCEPT_JSON, { 'Content-Type': 'application/json; charset=utf-8' }),
      body: JSON.stringify({
        base_tree: snap.treeSha,
        tree: pendingTreeEntries,
      }),
    })
    if (!treeResp.ok) {
      throw await this.mapHttpError(treeResp, 'git/trees')
    }
    const newTreeSha = ((await treeResp.json()) as { sha?: string }).sha
    if (!newTreeSha) {
      throw new CloudStorageError('GitHub create tree response missing SHA.')
    }

    // 2. Create atomic Git commit
    const commitResp = await this.fetchFn(this.repoApiUrl('git', 'commits'), {
      method: 'POST',
      headers: this.buildHeaders(ACCEPT_JSON, { 'Content-Type': 'application/json; charset=utf-8' }),
      body: JSON.stringify({
        message: request.commitMessage,
        tree: newTreeSha,
        parents: [snap.commitSha],
      }),
    })
    if (!commitResp.ok) {
      throw await this.mapHttpError(commitResp, 'git/commits')
    }
    const newCommitSha = ((await commitResp.json()) as { sha?: string }).sha
    if (!newCommitSha) {
      throw new CloudStorageError('GitHub create commit response missing SHA.')
    }

    // 3. Fast-forward ref (force: false prevents silent overwrite of concurrent phone push)
    const refResp = await this.fetchFn(
      this.repoApiUrl('git', 'refs', 'heads', this.config.branch),
      {
        method: 'PATCH',
        headers: this.buildHeaders(ACCEPT_JSON, {
          'Content-Type': 'application/json; charset=utf-8',
        }),
        body: JSON.stringify({
          sha: newCommitSha,
          force: false,
        }),
      }
    )
    if (refResp.status === 422) {
      this.cachedSnapshot = null
      throw new CloudStorageError(
        'Remote GitHub repository received a new commit during this write. Please re-read the note and retry to avoid overwriting mobile edits.',
        { statusCode: 422, isConflict: true }
      )
    }
    if (!refResp.ok) {
      this.cachedSnapshot = null
      throw await this.mapHttpError(refResp, this.config.branch)
    }

    // Update local tree cache
    const nextBlobs = new Map(snap.blobs)
    for (const entry of pendingTreeEntries) {
      if (entry.sha !== null) {
        nextBlobs.set(entry.path, {
          sha: entry.sha,
          size: stagedBlobSizes.get(entry.path),
        })
      } else {
        nextBlobs.delete(entry.path)
      }
    }
    this.cachedSnapshot = {
      commitSha: newCommitSha,
      treeSha: newTreeSha,
      truncated: snap.truncated,
      isRepoEmpty: false,
      blobs: nextBlobs,
    }

    return { commitSha: newCommitSha }
  }

  async listRecentCommits(limit = 10): Promise<RemoteCommitSummary[]> {
    const safeLimit = Math.max(1, Math.min(50, limit))
    const url = `${this.repoApiUrl('commits')}?sha=${encodeURIComponent(this.config.branch)}&per_page=${safeLimit}`
    const resp = await this.fetchFn(url, {
      method: 'GET',
      headers: this.buildHeaders(),
    })
    if (resp.status === 409 || resp.status === 404) return []
    if (!resp.ok) {
      throw await this.mapHttpError(resp, 'commits')
    }
    const items = (await resp.json()) as Array<{
      sha?: string
      commit?: {
        message?: string
        author?: { name?: string; date?: string }
      }
    }>
    return items.map((item) => ({
      sha: item.sha ?? '',
      message: item.commit?.message ?? '',
      date: item.commit?.author?.date ?? '',
      author: item.commit?.author?.name ?? '',
    }))
  }
}

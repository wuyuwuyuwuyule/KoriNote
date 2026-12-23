import assert from 'node:assert/strict'
import { describe, it } from 'node:test'
import type { WebDavConfig } from '../src/config.js'
import { WebDavStorageTransport } from '../src/transport/webdav-transport.js'

describe('WebDavStorageTransport', () => {
  const config: WebDavConfig = {
    serverUrl: 'https://dav.example.com/dav',
    remoteDir: 'KoriNote',
    username: 'alice@example.com',
    password: 'app-password-123',
    displayTarget: 'https://dav.example.com/dav/KoriNote',
  }

  it('handles Basic auth, MKCOL auto-recovery on 404/409, ordered writes, and PROPFIND listing', async () => {
    const dirs = new Set<string>(['/dav/'])
    const files = new Map<string, Uint8Array>()
    const putOrder: string[] = []

    const mockFetch: typeof fetch = async (input, init) => {
      const url = new URL(typeof input === 'string' ? input : input.toString())
      const method = (init?.method ?? 'GET').toUpperCase()
      const headers = new Headers(init?.headers)

      const expectedAuth = `Basic ${Buffer.from('alice@example.com:app-password-123').toString('base64')}`
      if (headers.get('authorization') !== expectedAuth) {
        return new Response('Unauthorized', { status: 401 })
      }

      const pathname = decodeURIComponent(url.pathname)

      if (method === 'MKCOL') {
        const normalized = pathname.endsWith('/') ? pathname : `${pathname}/`
        if (dirs.has(normalized)) return new Response('', { status: 405 })
        dirs.add(normalized)
        return new Response('', { status: 201 })
      }

      if (method === 'PUT') {
        const parentDir = pathname.slice(0, pathname.lastIndexOf('/') + 1)
        if (!dirs.has(parentDir)) {
          return new Response('Conflict: missing parent', { status: 409 })
        }
        const body = init?.body as Buffer | Uint8Array | string
        const bytes =
          typeof body === 'string'
            ? Buffer.from(body)
            : body instanceof Uint8Array
              ? new Uint8Array(body)
              : new Uint8Array()
        files.set(pathname, bytes)
        putOrder.push(pathname)
        return new Response('', { status: 201 })
      }

      if (method === 'GET') {
        const data = files.get(pathname)
        if (!data) return new Response('Not Found', { status: 404 })
        return new Response(Buffer.from(data), { status: 200 })
      }

      if (method === 'PROPFIND') {
        const dirPath = pathname.endsWith('/') ? pathname : `${pathname}/`
        if (!dirs.has(dirPath)) return new Response('Not Found', { status: 404 })

        const entries: string[] = [
          `<d:response><d:href>${dirPath}</d:href><d:propstat><d:prop><d:resourcetype><d:collection/></d:resourcetype></d:prop></d:propstat></d:response>`,
        ]

        for (const d of dirs) {
          if (d !== dirPath && d.startsWith(dirPath)) {
            const rest = d.slice(dirPath.length).replace(/\/$/, '')
            if (rest && !rest.includes('/')) {
              entries.push(
                `<d:response><d:href>${d}</d:href><d:propstat><d:prop><d:resourcetype><d:collection/></d:resourcetype></d:prop></d:propstat></d:response>`
              )
            }
          }
        }
        for (const f of files.keys()) {
          if (f.startsWith(dirPath)) {
            const rest = f.slice(dirPath.length)
            if (rest && !rest.includes('/')) {
              entries.push(
                `<d:response><d:href>${f}</d:href><d:propstat><d:prop><d:resourcetype/></d:prop></d:propstat></d:response>`
              )
            }
          }
        }

        const xml = `<?xml version="1.0" encoding="utf-8"?><d:multistatus xmlns:d="DAV:">${entries.join('')}</d:multistatus>`
        return new Response(xml, { status: 207, headers: { 'Content-Type': 'application/xml' } })
      }

      return new Response('Method Not Allowed', { status: 405 })
    }

    const transport = new WebDavStorageTransport(config, mockFetch)

    const connMsg = await transport.testConnection()
    assert.ok(connMsg.includes('Connected to WebDAV'))

    await transport.commitBatch({
      writes: [
        { relativePath: 'sync_index.json', bytes: Buffer.from('{"revision":1}') },
        { relativePath: '.mcp_backups/n1/2026_abc.json', bytes: Buffer.from('{"backup":1}') },
        { relativePath: 'notes/n1.json', bytes: Buffer.from('{"note":{"id":"n1"}}') },
      ],
      commitMessage: 'test batch',
    })

    assert.deepEqual(putOrder, [
      '/dav/KoriNote/.mcp_backups/n1/2026_abc.json',
      '/dav/KoriNote/notes/n1.json',
      '/dav/KoriNote/sync_index.json',
    ])

    const fetched = await transport.getBytes('notes/n1.json')
    assert.equal(Buffer.from(fetched!).toString('utf8'), '{"note":{"id":"n1"}}')

    const listedBackups = await transport.listFiles('.mcp_backups')
    assert.deepEqual(listedBackups, ['.mcp_backups/n1/2026_abc.json'])
  })
})

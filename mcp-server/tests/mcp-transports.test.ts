import assert from 'node:assert/strict'
import { afterEach, describe, it } from 'node:test'
import { Client } from '@modelcontextprotocol/sdk/client/index.js'
import { SSEClientTransport } from '@modelcontextprotocol/sdk/client/sse.js'
import { StreamableHTTPClientTransport } from '@modelcontextprotocol/sdk/client/streamableHttp.js'
import { InMemoryTransport } from '@modelcontextprotocol/sdk/inMemory.js'
import type { KoriNoteMcpConfig } from '../src/config.js'
import { startHttpServer, type RunningHttpServer } from '../src/mcp/http.js'
import { createKoriNoteMcpServer } from '../src/mcp/server.js'
import { KoriNoteService } from '../src/store/korinote-service.js'
import { LocalIncrementalCache } from '../src/store/local-cache.js'
import type {
  CommitBatchRequest,
  CommitBatchResult,
  StorageTransport,
} from '../src/transport/storage-transport.js'

class SimpleMemoryTransport implements StorageTransport {
  readonly provider = 'github' as const
  readonly displayTarget = 'demo/KoriNote-Sync (main) · KoriNote'
  readonly cacheScopeKey = 'e2e'
  readonly files = new Map<string, Uint8Array>()

  async testConnection(): Promise<string> {
    return 'Connected OK'
  }
  async getBytes(relativePath: string): Promise<Uint8Array | null> {
    return this.files.get(relativePath) ?? null
  }
  async listFiles(relativePrefix: string): Promise<string[]> {
    const clean = relativePrefix.replace(/^\/+|\/+$/g, '')
    return Array.from(this.files.keys())
      .filter((k) => !clean || k.startsWith(`${clean}/`) || k === clean)
      .sort()
  }
  async commitBatch(request: CommitBatchRequest): Promise<CommitBatchResult> {
    for (const w of request.writes) {
      this.files.set(w.relativePath, new Uint8Array(w.bytes))
    }
    return { commitSha: 'sha-123' }
  }
}

function makeTestService(): KoriNoteService {
  const config: KoriNoteMcpConfig = {
    provider: 'github',
    github: {
      repository: 'demo/KoriNote-Sync',
      owner: 'demo',
      repoName: 'KoriNote-Sync',
      branch: 'main',
      remoteDir: 'KoriNote',
      token: 'gh-tok',
      displayTarget: 'demo/KoriNote-Sync (main) · KoriNote',
    },
    permissionLevel: 'safe-write',
    maxShrinkRatio: 0.3,
    minShrinkCheckChars: 50,
    deviceId: 'test-mcp',
    cacheDir: '',
    transport: 'http',
    http: { host: '127.0.0.1', port: 0, token: 'super-secret-bearer-token' },
  }
  const transport = new SimpleMemoryTransport()
  return new KoriNoteService(config, transport, new LocalIncrementalCache(null, 'e2e'))
}

describe('MCP protocol & transports (InMemory, Streamable HTTP, Legacy SSE + Bearer Auth)', () => {
  const runningServers: RunningHttpServer[] = []

  afterEach(async () => {
    while (runningServers.length > 0) {
      const srv = runningServers.pop()!
      await srv.close()
    }
  })

  it('registers all 20 planned tools with zero permanent-delete tools', async () => {
    const service = makeTestService()
    const server = createKoriNoteMcpServer(service)
    const [clientTransport, serverTransport] = InMemoryTransport.createLinkedPair()
    const client = new Client({ name: 'test-client', version: '1.0.0' })

    await Promise.all([server.connect(serverTransport), client.connect(clientTransport)])

    const { tools } = await client.listTools()
    const names = tools.map((t) => t.name).sort()
    assert.deepEqual(
      names,
      [
        'list_notes',
        'search_notes',
        'read_note',
        'create_note',
        'append_note',
        'update_note',
        'batch_organize_notes',
        'trash_note',
        'restore_note',
        'list_folders',
        'create_folder',
        'rename_folder',
        'list_todos',
        'create_todo',
        'update_todo',
        'toggle_todo',
        'delete_todo',
        'list_note_backups',
        'restore_note_backup',
        'get_sync_status',
      ].sort()
    )

    await client.close()
    await server.close()
  })

  it('serves Streamable HTTP (/mcp) and Legacy SSE (/sse) with strict Bearer auth', async () => {
    const service = makeTestService()
    const httpSrv = await startHttpServer(service, {
      host: '127.0.0.1',
      port: 0,
      token: 'super-secret-bearer-token',
      quiet: true,
    })
    runningServers.push(httpSrv)

    const healthResp = await fetch(`${httpSrv.baseUrl}/health`)
    assert.equal(healthResp.status, 200)
    const healthJson = (await healthResp.json()) as Record<string, unknown>
    assert.equal(healthJson.status, 'ok')
    assert.ok(!JSON.stringify(healthJson).includes('super-secret'))

    const unauthMcp = await fetch(`${httpSrv.baseUrl}/mcp`, { method: 'POST', body: '{}' })
    assert.equal(unauthMcp.status, 401)
    const badAuthSse = await fetch(`${httpSrv.baseUrl}/sse`, {
      headers: { Authorization: 'Bearer wrong-token' },
    })
    assert.equal(badAuthSse.status, 401)

    const streamableClient = new Client({ name: 'streamable-test', version: '1.0.0' })
    const streamableTransport = new StreamableHTTPClientTransport(
      new URL(`${httpSrv.baseUrl}/mcp`),
      {
        requestInit: {
          headers: { Authorization: 'Bearer super-secret-bearer-token' },
        },
      }
    )
    await streamableClient.connect(streamableTransport)
    const createRes = await streamableClient.callTool({
      name: 'create_note',
      arguments: {
        title: '来自 Streamable HTTP',
        content: '# 测试\n\n连接成功！',
      },
    })
    const createdText = (createRes.content as Array<{ type: string; text: string }>)[0].text
    const createdObj = JSON.parse(createdText)
    assert.equal(createdObj.note.title, '来自 Streamable HTTP')
    await streamableClient.close()

    const sseClient = new Client({ name: 'sse-test', version: '1.0.0' })
    const sseTransport = new SSEClientTransport(new URL(`${httpSrv.baseUrl}/sse`), {
      eventSourceInit: {
        fetch: (url, init) =>
          fetch(url, {
            ...init,
            headers: {
              ...(init?.headers as Record<string, string>),
              Authorization: 'Bearer super-secret-bearer-token',
            },
          }),
      },
      requestInit: {
        headers: { Authorization: 'Bearer super-secret-bearer-token' },
      },
    })
    await sseClient.connect(sseTransport)
    const listRes = await sseClient.callTool({
      name: 'list_notes',
      arguments: {},
    })
    const listText = (listRes.content as Array<{ type: string; text: string }>)[0].text
    const listObj = JSON.parse(listText)
    assert.equal(listObj.total, 1)
    assert.equal(listObj.notes[0].title, '来自 Streamable HTTP')
    await sseClient.close()
  })
})

import { randomUUID, timingSafeEqual } from 'node:crypto'
import http, { type IncomingMessage, type ServerResponse } from 'node:http'
import type { AddressInfo } from 'node:net'
import type { McpServer } from '@modelcontextprotocol/sdk/server/mcp.js'
import { SSEServerTransport } from '@modelcontextprotocol/sdk/server/sse.js'
import { StreamableHTTPServerTransport } from '@modelcontextprotocol/sdk/server/streamableHttp.js'
import { isInitializeRequest } from '@modelcontextprotocol/sdk/types.js'
import type { KoriNoteService } from '../store/korinote-service.js'
import { createKoriNoteMcpServer } from './server.js'

export interface RunningHttpServer {
  server: http.Server
  host: string
  port: number
  baseUrl: string
  close: () => Promise<void>
}

interface StreamableSession {
  server: McpServer
  transport: StreamableHTTPServerTransport
}

interface LegacySseSession {
  server: McpServer
  transport: SSEServerTransport
}

function constantTimeTokenMatch(provided: string, expected: string): boolean {
  const a = Buffer.from(provided, 'utf8')
  const b = Buffer.from(expected, 'utf8')
  if (a.length !== b.length) return false
  return timingSafeEqual(a, b)
}

function extractBearerToken(req: IncomingMessage): string | null {
  const auth = req.headers.authorization
  if (!auth) return null
  const match = /^Bearer\s+(.+)$/i.exec(auth.trim())
  return match ? match[1].trim() : null
}

function sendJson(res: ServerResponse, statusCode: number, body: unknown): void {
  const payload = JSON.stringify(body)
  res.writeHead(statusCode, {
    'Content-Type': 'application/json; charset=utf-8',
    'Content-Length': Buffer.byteLength(payload),
  })
  res.end(payload)
}

function setCorsHeaders(res: ServerResponse): void {
  res.setHeader('Access-Control-Allow-Origin', '*')
  res.setHeader('Access-Control-Allow-Methods', 'GET, POST, DELETE, OPTIONS')
  res.setHeader(
    'Access-Control-Allow-Headers',
    'Content-Type, Authorization, Mcp-Session-Id, Last-Event-ID'
  )
  res.setHeader('Access-Control-Expose-Headers', 'Mcp-Session-Id')
}

async function readJsonBody(req: IncomingMessage, maxBytes = 4 * 1024 * 1024): Promise<unknown> {
  const chunks: Buffer[] = []
  let total = 0
  for await (const chunk of req) {
    const buf = Buffer.isBuffer(chunk) ? chunk : Buffer.from(chunk)
    total += buf.length
    if (total > maxBytes) {
      throw new Error('Request body exceeds 4MB limit')
    }
    chunks.push(buf)
  }
  const text = Buffer.concat(chunks).toString('utf8').trim()
  if (!text) return undefined
  return JSON.parse(text)
}

export async function startHttpServer(
  service: KoriNoteService,
  options?: {
    host?: string
    port?: number
    token?: string
    quiet?: boolean
  }
): Promise<RunningHttpServer> {
  const host = options?.host ?? service.config.http.host
  const port = options?.port ?? service.config.http.port
  const token = (options?.token ?? service.config.http.token).trim()

  if (!token) {
    throw new Error(
      'KORINOTE_HTTP_TOKEN is required when running in HTTP/SSE transport mode to prevent unauthorized access to your notes.'
    )
  }

  const streamableSessions = new Map<string, StreamableSession>()
  const sseSessions = new Map<string, LegacySseSession>()

  const httpServer = http.createServer(async (req, res) => {
    setCorsHeaders(res)

    if (req.method === 'OPTIONS') {
      res.writeHead(204)
      res.end()
      return
    }

    const url = new URL(req.url ?? '/', `http://${req.headers.host ?? `${host}:${port}`}`)
    const pathname = url.pathname

    // Unauthenticated minimal health endpoint (exposes no note data or secrets)
    if (pathname === '/health' && req.method === 'GET') {
      sendJson(res, 200, {
        status: 'ok',
        server: 'korinote-mcp-server',
        version: '1.0.0',
        provider: service.config.provider,
        permissionLevel: service.config.permissionLevel,
        endpoints: {
          streamableHttp: '/mcp',
          legacySse: '/sse',
          legacySseMessages: '/messages',
        },
        activeSessions: {
          streamableHttp: streamableSessions.size,
          legacySse: sseSessions.size,
        },
      })
      return
    }

    // Enforce Bearer token auth on all MCP endpoints
    const providedToken = extractBearerToken(req)
    if (!providedToken || !constantTimeTokenMatch(providedToken, token)) {
      res.setHeader('WWW-Authenticate', 'Bearer realm="korinote-mcp"')
      sendJson(res, 401, {
        error: 'UNAUTHORIZED',
        message: 'Missing or invalid Authorization: Bearer <KORINOTE_HTTP_TOKEN> header.',
      })
      return
    }

    try {
      // -----------------------------------------------------------------------
      // Streamable HTTP Transport: POST / GET / DELETE /mcp
      // -----------------------------------------------------------------------
      if (pathname === '/mcp') {
        const sessionIdHeader = req.headers['mcp-session-id']
        const sessionId = Array.isArray(sessionIdHeader) ? sessionIdHeader[0] : sessionIdHeader

        if (req.method === 'POST') {
          let body: unknown
          try {
            body = await readJsonBody(req)
          } catch (err) {
            sendJson(res, 400, {
              jsonrpc: '2.0',
              error: {
                code: -32700,
                message: err instanceof Error ? err.message : 'Invalid JSON body',
              },
              id: null,
            })
            return
          }

          let session = sessionId ? streamableSessions.get(sessionId) : undefined

          if (!session && !sessionId && isInitializeRequest(body)) {
            const mcpServer = createKoriNoteMcpServer(service)
            const transport = new StreamableHTTPServerTransport({
              sessionIdGenerator: () => randomUUID(),
              onsessioninitialized: (sid) => {
                streamableSessions.set(sid, { server: mcpServer, transport })
              },
            })
            transport.onclose = () => {
              if (transport.sessionId) {
                streamableSessions.delete(transport.sessionId)
              }
            }
            await mcpServer.connect(transport)
            await transport.handleRequest(req, res, body)
            return
          }

          if (!session) {
            sendJson(res, sessionId ? 404 : 400, {
              jsonrpc: '2.0',
              error: {
                code: -32000,
                message: sessionId
                  ? `Unknown or expired MCP session "${sessionId}". Re-initialize a new session.`
                  : 'Bad Request: expected an initialize request or valid Mcp-Session-Id header.',
              },
              id: null,
            })
            return
          }

          await session.transport.handleRequest(req, res, body)
          return
        }

        if (req.method === 'GET' || req.method === 'DELETE') {
          if (!sessionId) {
            sendJson(res, 400, {
              error: 'BAD_REQUEST',
              message: 'Missing Mcp-Session-Id header.',
            })
            return
          }
          const session = streamableSessions.get(sessionId)
          if (!session) {
            sendJson(res, 404, {
              error: 'SESSION_NOT_FOUND',
              message: `Unknown or expired MCP session "${sessionId}".`,
            })
            return
          }
          await session.transport.handleRequest(req, res)
          if (req.method === 'DELETE') {
            streamableSessions.delete(sessionId)
          }
          return
        }

        sendJson(res, 405, { error: 'METHOD_NOT_ALLOWED' })
        return
      }

      // -----------------------------------------------------------------------
      // Legacy SSE Transport: GET /sse + POST /messages?sessionId=...
      // (Supported by RikkaHub, dshgo, Cherry Studio, older desktop clients)
      // -----------------------------------------------------------------------
      if (pathname === '/sse' && req.method === 'GET') {
        const mcpServer = createKoriNoteMcpServer(service)
        const transport = new SSEServerTransport('/messages', res)
        sseSessions.set(transport.sessionId, { server: mcpServer, transport })

        res.on('close', () => {
          sseSessions.delete(transport.sessionId)
          void mcpServer.close().catch(() => undefined)
        })

        await mcpServer.connect(transport)
        return
      }

      if (pathname === '/messages' && req.method === 'POST') {
        const sessionId = url.searchParams.get('sessionId') ?? ''
        const session = sseSessions.get(sessionId)
        if (!session) {
          sendJson(res, 404, {
            error: 'SESSION_NOT_FOUND',
            message: `Unknown SSE sessionId "${sessionId}". Connect to GET /sse first.`,
          })
          return
        }
        let body: unknown
        try {
          body = await readJsonBody(req)
        } catch (err) {
          sendJson(res, 400, {
            error: 'INVALID_JSON',
            message: err instanceof Error ? err.message : 'Invalid JSON body',
          })
          return
        }
        await session.transport.handlePostMessage(req, res, body)
        return
      }

      sendJson(res, 404, {
        error: 'NOT_FOUND',
        message: `Unknown endpoint "${pathname}". Available MCP endpoints: /mcp (Streamable HTTP), /sse + /messages (Legacy SSE), /health.`,
      })
    } catch (err) {
      if (!res.headersSent) {
        sendJson(res, 500, {
          error: 'INTERNAL_SERVER_ERROR',
          message: err instanceof Error ? err.message : String(err),
        })
      }
    }
  })

  await new Promise<void>((resolve, reject) => {
    httpServer.once('error', reject)
    httpServer.listen(port, host, () => {
      httpServer.off('error', reject)
      resolve()
    })
  })

  const addr = httpServer.address() as AddressInfo
  const boundPort = addr.port
  const baseUrl = `http://${host}:${boundPort}`

  if (!options?.quiet) {
    console.error(`[korinote-mcp] HTTP/SSE server listening on ${baseUrl}`)
    console.error(`  - Streamable HTTP : ${baseUrl}/mcp`)
    console.error(`  - Legacy SSE      : ${baseUrl}/sse (messages -> /messages)`)
    console.error(`  - Health check    : ${baseUrl}/health`)
    console.error(
      `  - Provider=${service.config.provider}, Permission=${service.config.permissionLevel}, Auth=Bearer`
    )
  }

  return {
    server: httpServer,
    host,
    port: boundPort,
    baseUrl,
    close: async () => {
      for (const s of streamableSessions.values()) {
        await s.transport.close().catch(() => undefined)
        await s.server.close().catch(() => undefined)
      }
      streamableSessions.clear()
      for (const s of sseSessions.values()) {
        await s.transport.close().catch(() => undefined)
        await s.server.close().catch(() => undefined)
      }
      sseSessions.clear()
      await new Promise<void>((resolve) => httpServer.close(() => resolve()))
    },
  }
}

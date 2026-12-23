import { StdioServerTransport } from '@modelcontextprotocol/sdk/server/stdio.js'
import type { KoriNoteService } from '../store/korinote-service.js'
import { createKoriNoteMcpServer } from './server.js'

export async function startStdioServer(service: KoriNoteService): Promise<void> {
  const server = createKoriNoteMcpServer(service)
  const transport = new StdioServerTransport()
  await server.connect(transport)
  // Always log diagnostics to stderr so stdout stays 100% pure MCP JSON-RPC
  console.error(
    `[korinote-mcp] stdio server ready (provider=${service.config.provider}, permission=${service.config.permissionLevel})`
  )
}

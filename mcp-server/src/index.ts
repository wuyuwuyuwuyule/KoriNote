#!/usr/bin/env node
import fs from 'node:fs'
import path from 'node:path'
import { fileURLToPath } from 'node:url'
import dotenv from 'dotenv'
import { loadConfigFromEnv, type KoriNoteMcpConfig } from './config.js'
import { startHttpServer } from './mcp/http.js'
import { startStdioServer } from './mcp/stdio.js'
import { KoriNoteService } from './store/korinote-service.js'
import { GitHubStorageTransport } from './transport/github-transport.js'
import type { StorageTransport } from './transport/storage-transport.js'
import { WebDavStorageTransport } from './transport/webdav-transport.js'

interface CliArgs {
  transport?: 'stdio' | 'http'
  host?: string
  port?: number
  envFile?: string
  checkOnly?: boolean
  help?: boolean
}

function parseCliArgs(argv: string[]): CliArgs {
  const args: CliArgs = {}
  for (let i = 0; i < argv.length; i++) {
    const arg = argv[i]
    switch (arg) {
      case '--transport':
      case '-t': {
        const val = (argv[++i] ?? '').toLowerCase()
        if (val !== 'stdio' && val !== 'http') {
          throw new Error(`Invalid --transport "${val}". Expected "stdio" or "http".`)
        }
        args.transport = val
        break
      }
      case '--host':
        args.host = argv[++i]
        break
      case '--port':
      case '-p':
        args.port = Number(argv[++i])
        break
      case '--env-file':
        args.envFile = argv[++i]
        break
      case '--check':
        args.checkOnly = true
        break
      case '--help':
      case '-h':
        args.help = true
        break
      default:
        break
    }
  }
  return args
}

function printHelp(): void {
  console.error(`KoriNote MCP Server v1.0.0

Usage:
  korinote-mcp [options]

Options:
  -t, --transport <stdio|http>  Transport mode (default: stdio, or KORINOTE_TRANSPORT)
  --host <addr>                 HTTP listen host (default: 127.0.0.1)
  -p, --port <port>             HTTP listen port (default: 3789)
  --env-file <path>             Load environment variables from a specific .env file
  --check                       Test cloud sync connection & print status, then exit
  -h, --help                    Show this help message

Key Environment Variables:
  KORINOTE_PROVIDER             "github" (default) or "webdav"
  KORINOTE_GITHUB_REPO          owner/repo (e.g. alice/KoriNote-Sync)
  KORINOTE_GITHUB_BRANCH        Branch name (default: main)
  KORINOTE_GITHUB_REMOTE_DIR    Sync directory in repo (default: KoriNote)
  KORINOTE_GITHUB_TOKEN         GitHub Fine-grained PAT (Contents: Read & Write)
  KORINOTE_WEBDAV_URL           WebDAV server URL (e.g. https://dav.jianguoyun.com/dav/)
  KORINOTE_WEBDAV_REMOTE_DIR    Sync directory (default: KoriNote)
  KORINOTE_WEBDAV_USERNAME      WebDAV username
  KORINOTE_WEBDAV_PASSWORD      WebDAV password / app password
  KORINOTE_PERMISSION_LEVEL     "read-only" | "safe-write" (default) | "full"
  KORINOTE_HTTP_TOKEN           Bearer token required for HTTP/SSE mode
`)
}

export function createTransportFromConfig(config: KoriNoteMcpConfig): StorageTransport {
  if (config.provider === 'github' && config.github) {
    return new GitHubStorageTransport(config.github)
  }
  if (config.provider === 'webdav' && config.webdav) {
    return new WebDavStorageTransport(config.webdav)
  }
  throw new Error(`Unsupported or unconfigured provider: ${config.provider}`)
}

async function main(): Promise<void> {
  const cli = parseCliArgs(process.argv.slice(2))
  if (cli.help) {
    printHelp()
    process.exit(0)
  }

  // Load .env from explicit path, CWD, or package root without polluting stdout
  const __dirname = path.dirname(fileURLToPath(import.meta.url))
  const defaultEnvPath = path.resolve(__dirname, '..', '.env')
  if (cli.envFile) {
    dotenv.config({ path: cli.envFile, quiet: true } as Parameters<typeof dotenv.config>[0])
  } else {
    dotenv.config({ quiet: true } as Parameters<typeof dotenv.config>[0])
    dotenv.config({ path: defaultEnvPath, quiet: true } as Parameters<typeof dotenv.config>[0])
  }

  const config = loadConfigFromEnv(process.env, {
    transport: cli.transport,
    host: cli.host,
    port: cli.port,
  })

  const transport = createTransportFromConfig(config)
  const service = new KoriNoteService(config, transport)

  if (cli.checkOnly) {
    const status = await service.getSyncStatus({ checkConnection: true })
    console.log(JSON.stringify(status, null, 2))
    process.exit(0)
  }

  if (config.transport === 'http') {
    const running = await startHttpServer(service)
    const shutdown = async () => {
      console.error('[korinote-mcp] shutting down HTTP/SSE server...')
      await running.close()
      process.exit(0)
    }
    process.on('SIGINT', () => void shutdown())
    process.on('SIGTERM', () => void shutdown())
  } else {
    await startStdioServer(service)
  }
}

function resolveCanonicalPath(p: string): string {
  try {
    return fs.realpathSync(p)
  } catch {
    return path.resolve(p)
  }
}

const isDirectRun =
  Boolean(process.argv[1]) &&
  resolveCanonicalPath(process.argv[1]) === resolveCanonicalPath(fileURLToPath(import.meta.url))

if (isDirectRun) {
  main().catch((err) => {
    console.error('[korinote-mcp] Fatal startup error:', err instanceof Error ? err.message : err)
    process.exit(1)
  })
}

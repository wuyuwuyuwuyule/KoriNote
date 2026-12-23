import os from 'node:os'
import path from 'node:path'
import type { CloudSyncProvider, PermissionLevel } from './protocol/types.js'

export interface GitHubConfig {
  repository: string
  owner: string
  repoName: string
  branch: string
  remoteDir: string
  token: string
  displayTarget: string
}

export interface WebDavConfig {
  serverUrl: string
  remoteDir: string
  username: string
  password: string
  displayTarget: string
}

export interface HttpServerConfig {
  host: string
  port: number
  token: string
}

export interface KoriNoteMcpConfig {
  provider: CloudSyncProvider
  github?: GitHubConfig
  webdav?: WebDavConfig
  permissionLevel: PermissionLevel
  maxShrinkRatio: number
  minShrinkCheckChars: number
  deviceId: string
  cacheDir: string
  transport: 'stdio' | 'http'
  http: HttpServerConfig
}

/**
 * Exact match to GitHubSyncConfig.normalizedRepository in CloudSyncModels.kt
 */
export function normalizeGitHubRepository(rawInput: string): {
  repository: string
  owner: string
  repoName: string
} {
  let raw = rawInput.trim()
  raw = raw
    .replace(/^https?:\/\/github\.com\//i, '')
    .replace(/^github\.com\//i, '')
    .replace(/^\/+|\/+$/g, '')
    .replace(/\.git$/i, '')
  const parts = raw.split('/').filter((s) => s.trim().length > 0)
  const repository = parts.length >= 2 ? `${parts[0]}/${parts[1]}` : raw
  const owner = parts[0] ?? ''
  const repoName = parts[1] ?? ''
  return { repository, owner, repoName }
}

export function normalizeRemoteDir(raw: string | undefined, defaultDir: string): string {
  if (raw === undefined) return defaultDir
  return raw.trim().replace(/\\/g, '/').replace(/^\/+|\/+$/g, '')
}

export function normalizeWebDavUrl(raw: string): string {
  return raw.trim().replace(/\/+$/, '')
}

export function parsePermissionLevel(raw: string | undefined): PermissionLevel {
  const val = (raw ?? 'safe-write').trim().toLowerCase()
  if (val === 'read-only' || val === 'readonly') return 'read-only'
  if (val === 'safe-write' || val === 'safewrite') return 'safe-write'
  if (val === 'full') return 'full'
  throw new Error(
    `Invalid KORINOTE_PERMISSION_LEVEL="${raw}". Expected "read-only", "safe-write", or "full".`
  )
}

export function loadConfigFromEnv(
  env: Record<string, string | undefined> = process.env,
  cliOverrides?: {
    transport?: 'stdio' | 'http'
    host?: string
    port?: number
  }
): KoriNoteMcpConfig {
  const rawProvider = (env.KORINOTE_PROVIDER ?? 'github').trim().toLowerCase()
  let provider: CloudSyncProvider
  if (rawProvider === 'github') {
    provider = 'github'
  } else if (rawProvider === 'webdav') {
    provider = 'webdav'
  } else {
    throw new Error(
      `Invalid KORINOTE_PROVIDER="${env.KORINOTE_PROVIDER}". Expected "github" or "webdav".`
    )
  }

  let github: GitHubConfig | undefined
  let webdav: WebDavConfig | undefined

  if (provider === 'github') {
    const repoInput = env.KORINOTE_GITHUB_REPO ?? ''
    const token = (env.KORINOTE_GITHUB_TOKEN ?? '').trim()
    const { repository, owner, repoName } = normalizeGitHubRepository(repoInput)
    const branch = (env.KORINOTE_GITHUB_BRANCH ?? '').trim() || 'main'
    // Allow explicit empty string for repo root (matching GitHubSyncConfig.normalizedRemoteDir)
    const remoteDir =
      env.KORINOTE_GITHUB_REMOTE_DIR !== undefined
        ? normalizeRemoteDir(env.KORINOTE_GITHUB_REMOTE_DIR, '')
        : 'KoriNote'

    if (!owner || !repoName || !token) {
      throw new Error(
        'GitHub sync backend is not fully configured. Set KORINOTE_GITHUB_REPO (owner/repo) and KORINOTE_GITHUB_TOKEN.'
      )
    }

    const displayTarget = remoteDir
      ? `${repository} (${branch}) · ${remoteDir}`
      : `${repository} (${branch})`

    github = {
      repository,
      owner,
      repoName,
      branch,
      remoteDir,
      token,
      displayTarget,
    }
  } else {
    const serverUrl = normalizeWebDavUrl(env.KORINOTE_WEBDAV_URL ?? '')
    const remoteDir =
      normalizeRemoteDir(env.KORINOTE_WEBDAV_REMOTE_DIR, 'KoriNote') || 'KoriNote'
    const username = (env.KORINOTE_WEBDAV_USERNAME ?? '').trim()
    const password = env.KORINOTE_WEBDAV_PASSWORD ?? ''

    if (
      !(
        serverUrl.toLowerCase().startsWith('http://') ||
        serverUrl.toLowerCase().startsWith('https://')
      ) ||
      !username ||
      !password
    ) {
      throw new Error(
        'WebDAV sync backend is not fully configured. Set KORINOTE_WEBDAV_URL, KORINOTE_WEBDAV_USERNAME, and KORINOTE_WEBDAV_PASSWORD.'
      )
    }

    webdav = {
      serverUrl,
      remoteDir,
      username,
      password,
      displayTarget: `${serverUrl}/${remoteDir}`,
    }
  }

  const permissionLevel = parsePermissionLevel(env.KORINOTE_PERMISSION_LEVEL)

  const maxShrinkRaw = Number(env.KORINOTE_MAX_SHRINK_RATIO ?? '0.30')
  const maxShrinkRatio =
    Number.isFinite(maxShrinkRaw) && maxShrinkRaw >= 0 && maxShrinkRaw <= 1
      ? maxShrinkRaw
      : 0.3

  const minShrinkCharsRaw = Number(env.KORINOTE_MIN_SHRINK_CHECK_CHARS ?? '50')
  const minShrinkCheckChars =
    Number.isFinite(minShrinkCharsRaw) && minShrinkCharsRaw >= 0
      ? Math.trunc(minShrinkCharsRaw)
      : 50

  const deviceId = (env.KORINOTE_DEVICE_ID ?? '').trim() || 'korinote-mcp-server'

  const cacheDir =
    (env.KORINOTE_CACHE_DIR ?? '').trim() ||
    path.join(os.homedir(), '.cache', 'korinote-mcp')

  const envTransport = (env.KORINOTE_TRANSPORT ?? 'stdio').trim().toLowerCase()
  const transport: 'stdio' | 'http' =
    cliOverrides?.transport ?? (envTransport === 'http' ? 'http' : 'stdio')

  const host = cliOverrides?.host ?? ((env.KORINOTE_HTTP_HOST ?? '').trim() || '127.0.0.1')
  const portRaw = cliOverrides?.port ?? Number(env.KORINOTE_HTTP_PORT ?? '3789')
  const port = Number.isInteger(portRaw) && portRaw > 0 && portRaw <= 65535 ? portRaw : 3789
  const httpToken = (env.KORINOTE_HTTP_TOKEN ?? '').trim()

  return {
    provider,
    github,
    webdav,
    permissionLevel,
    maxShrinkRatio,
    minShrinkCheckChars,
    deviceId,
    cacheDir,
    transport,
    http: {
      host,
      port,
      token: httpToken,
    },
  }
}

export function getConfigDisplayTarget(config: KoriNoteMcpConfig): string {
  if (config.provider === 'github' && config.github) {
    return config.github.displayTarget
  }
  if (config.provider === 'webdav' && config.webdav) {
    return config.webdav.displayTarget
  }
  return 'unconfigured'
}

import type { CloudSyncProvider } from '../protocol/types.js'

export class CloudStorageError extends Error {
  readonly statusCode?: number
  readonly isConflict: boolean
  readonly isRateLimited: boolean
  readonly retryAfterSeconds?: number

  constructor(
    message: string,
    options?: {
      statusCode?: number
      isConflict?: boolean
      isRateLimited?: boolean
      retryAfterSeconds?: number
      cause?: unknown
    }
  ) {
    super(message, { cause: options?.cause })
    this.name = 'CloudStorageError'
    this.statusCode = options?.statusCode
    this.isConflict = Boolean(
      options?.isConflict || options?.statusCode === 409 || options?.statusCode === 422
    )
    this.isRateLimited = Boolean(
      options?.isRateLimited || options?.statusCode === 429 || options?.statusCode === 503
    )
    this.retryAfterSeconds = options?.retryAfterSeconds
  }
}

export interface StagedWrite {
  relativePath: string
  bytes: Uint8Array
  contentType?: string
}

export interface CommitBatchRequest {
  writes: StagedWrite[]
  deletes?: string[]
  commitMessage: string
  /** Optional optimistic branch head SHA check on GitHub (captured during read) */
  expectedBaseRefSha?: string
}

export interface CommitBatchResult {
  commitSha?: string
}

export interface RemoteCommitSummary {
  sha: string
  message: string
  date: string
  author: string
}

export interface StorageTransport {
  readonly provider: CloudSyncProvider
  readonly displayTarget: string
  readonly cacheScopeKey: string

  /** Test credentials and reachability without modifying data. */
  testConnection(): Promise<string>

  /**
   * Read a file relative to the KoriNote sync root (e.g. `sync_index.json`, `notes/<id>.json`).
   * Returns null if not found (HTTP 404).
   */
  getBytes(relativePath: string): Promise<Uint8Array | null>

  /**
   * List relative file paths under a prefix (e.g. `.mcp_backups/` or `.mcp_backups/<noteId>`).
   */
  listFiles(relativePrefix: string): Promise<string[]>

  /**
   * Atomically (on GitHub) or sequentially (on WebDAV) apply a batch of file writes/deletes.
   * For GitHub, creates blobs -> single tree -> single commit -> fast-forward ref (`force: false`).
   */
  commitBatch(request: CommitBatchRequest): Promise<CommitBatchResult>

  /**
   * Optional: returns the latest remote snapshot identifier (e.g. GitHub HEAD commit SHA).
   */
  getRemoteHeadToken?(): Promise<string | null>

  /**
   * Optional: returns recent remote commit history (GitHub backend).
   */
  listRecentCommits?(limit?: number): Promise<RemoteCommitSummary[]>
}

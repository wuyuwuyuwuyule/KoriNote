import { randomUUID } from 'node:crypto'
import type { KoriNoteMcpConfig } from '../config.js'
import {
  buildPreviewSnippet,
  extractPlainText,
  extractProtectedMediaFromHtml,
  findPlaceholdersInText,
  markdownToTipTapHtml,
  plainTextToTipTapHtml,
  richHtmlToMarkdown,
  type ProtectedMediaItem,
} from '../converter/rich-text.js'
import {
  buildFolderTree,
  canAssignParentFolder,
  collectFolderAndSubfolderIds,
  computeExcludedFolderIds,
  formatFolderPath,
  resolveFolderColorValue,
  type FolderTreeItem,
} from '../protocol/folder-hierarchy.js'
import {
  computeFolderHash,
  computeNoteHash,
  computeTodoHash,
} from '../protocol/hash.js'
import { extractBackupMediaRelativePaths } from '../protocol/media.js'
import {
  createEmptySyncIndex,
  decodeTodoSubTasks,
  encodeTodoSubTasks,
  normalizeSyncIndex,
  type BackupSnapshot,
  type FolderEntity,
  type NoteEntity,
  type NoteType,
  type PermissionLevel,
  type SyncIndexPayload,
  type SyncNotePayload,
  type TodoEntity,
  type TodoSubTask,
} from '../protocol/types.js'
import type {
  RemoteCommitSummary,
  StagedWrite,
  StorageTransport,
} from '../transport/storage-transport.js'
import { LocalIncrementalCache, type CacheStats } from './local-cache.js'

const INDEX_FILE = 'sync_index.json'
const NOTES_DIR = 'notes'
const BACKUPS_DIR = '.mcp_backups'
const TODO_BACKUPS_DIR = `${BACKUPS_DIR}/todos`

export class GuardrailError extends Error {
  readonly code:
    | 'PERMISSION_DENIED'
    | 'CONFLICT'
    | 'DESTRUCTIVE_EDIT_BLOCKED'
    | 'DRAWING_PROTECTED'
    | 'VALIDATION_ERROR'
    | 'NOT_FOUND'
  readonly details?: Record<string, unknown>

  constructor(
    code: GuardrailError['code'],
    message: string,
    details?: Record<string, unknown>
  ) {
    super(message)
    this.name = 'GuardrailError'
    this.code = code
    this.details = details
  }
}

export type ContentFormat = 'markdown' | 'html' | 'plain'

export interface NoteListItem {
  id: string
  title: string
  preview: string
  folderId: string | null
  folderPath: string
  noteType: NoteType
  isPinned: boolean
  isDeleted: boolean
  isTemplate: boolean
  mediaCount: number
  hash: string
  createdAt: string
  updatedAt: string
}

export interface SearchNoteHit extends NoteListItem {
  snippet: string
  matchScore: number
}

export interface ReadNoteResult {
  id: string
  title: string
  folderId: string | null
  folderPath: string
  noteType: NoteType
  isPinned: boolean
  isDeleted: boolean
  isTemplate: boolean
  createdAt: string
  updatedAt: string
  hash: string
  indexRevision: number
  contentFormat: 'markdown' | 'plain' | 'drawing'
  content: string
  plainTextLength: number
  mediaItems: Array<{
    placeholder: string
    type: 'image' | 'attachment'
    src: string
    mediaPath: string | null
    alt?: string
    scale?: number
    name?: string
    size?: number
    mime?: string
  }>
  mediaPaths: string[]
  rawHtml?: string
  warning?: string
}

export interface BatchOrganizeOperation {
  noteId: string
  folderId?: string | null
  isPinned?: boolean
  trash?: boolean
  expectedHash?: string
}

export interface TodoListItem {
  id: string
  title: string
  note: string
  isCompleted: boolean
  isPinned: boolean
  dueDate: string | null
  urgency: 'overdue' | 'today' | 'upcoming' | 'completed' | 'none'
  subtasks: TodoSubTask[]
  completedSubtasks: number
  totalSubtasks: number
  sortOrder: number
  createdAt: string
  updatedAt: string
  completedAt: string | null
  hash: string
}

export interface BackupListItem {
  backupId: string
  kind: 'note' | 'todo'
  relativePath: string
  entityId: string
  title: string
  reason: string
  createdAt: string
  entityHash: string
  indexRevision: number
}

function encodeJsonBytes(value: unknown): Uint8Array {
  return Buffer.from(JSON.stringify(value), 'utf8')
}

function decodeJsonBytes<T>(bytes: Uint8Array): T {
  return JSON.parse(Buffer.from(bytes).toString('utf8')) as T
}

function makeBackupTimestamp(iso: string): string {
  return iso.replace(/[:.]/g, '-')
}

function validateDueDate(dueDate: string | null | undefined): string | null {
  if (dueDate === undefined || dueDate === null || dueDate.trim() === '') {
    return null
  }
  const trimmed = dueDate.trim()
  if (!/^\d{4}-\d{2}-\d{2}$/.test(trimmed)) {
    throw new GuardrailError(
      'VALIDATION_ERROR',
      `Invalid dueDate "${dueDate}". Expected YYYY-MM-DD (e.g. "2026-12-20") or null.`
    )
  }
  const parsed = new Date(`${trimmed}T00:00:00Z`)
  if (Number.isNaN(parsed.getTime()) || parsed.toISOString().slice(0, 10) !== trimmed) {
    throw new GuardrailError(
      'VALIDATION_ERROR',
      `Invalid calendar date "${dueDate}". Expected a valid YYYY-MM-DD date.`
    )
  }
  return trimmed
}

function classifyTodoUrgency(
  dueDate: string | null,
  isCompleted: boolean,
  todayStr: string
): TodoListItem['urgency'] {
  if (isCompleted) return 'completed'
  if (!dueDate) return 'none'
  if (dueDate < todayStr) return 'overdue'
  if (dueDate === todayStr) return 'today'
  return 'upcoming'
}

function getTodayDateString(): string {
  const now = new Date()
  const y = now.getFullYear()
  const m = String(now.getMonth() + 1).padStart(2, '0')
  const d = String(now.getDate()).padStart(2, '0')
  return `${y}-${m}-${d}`
}

export class KoriNoteService {
  readonly config: KoriNoteMcpConfig
  private readonly transport: StorageTransport
  private readonly cache: LocalIncrementalCache
  private writeQueue: Promise<void> = Promise.resolve()

  constructor(
    config: KoriNoteMcpConfig,
    transport: StorageTransport,
    cache?: LocalIncrementalCache
  ) {
    this.config = config
    this.transport = transport
    this.cache =
      cache ?? new LocalIncrementalCache(config.cacheDir, transport.cacheScopeKey)
  }

  /**
   * Serializes mutating operations within this server process so parallel tool calls
   * never race on sync_index.json revision increments or GitHub ref updates.
   */
  private async withWriteLock<T>(fn: () => Promise<T>): Promise<T> {
    const prev = this.writeQueue
    let release!: () => void
    this.writeQueue = new Promise<void>((resolve) => {
      release = resolve
    })
    await prev
    try {
      return await fn()
    } finally {
      release()
    }
  }

  private assertPermission(required: PermissionLevel, actionDescription: string): void {
    const rank: Record<PermissionLevel, number> = {
      'read-only': 0,
      'safe-write': 1,
      full: 2,
    }
    if (rank[this.config.permissionLevel] < rank[required]) {
      throw new GuardrailError(
        'PERMISSION_DENIED',
        `Action "${actionDescription}" requires permission level "${required}", but server is configured with "${this.config.permissionLevel}". Update KORINOTE_PERMISSION_LEVEL=${required} to allow this action.`,
        {
          currentPermissionLevel: this.config.permissionLevel,
          requiredPermissionLevel: required,
          action: actionDescription,
        }
      )
    }
  }

  private async fetchRemoteIndex(): Promise<{
    index: SyncIndexPayload
    exists: boolean
    headRefSha?: string
  }> {
    const headRefSha = this.transport.getRemoteHeadToken
      ? (await this.transport.getRemoteHeadToken()) ?? undefined
      : undefined
    const raw = await this.transport.getBytes(INDEX_FILE)
    if (!raw || raw.byteLength === 0) {
      return {
        index: createEmptySyncIndex(this.config.deviceId),
        exists: false,
        headRefSha,
      }
    }
    const parsed = decodeJsonBytes<Partial<SyncIndexPayload>>(raw)
    return {
      index: normalizeSyncIndex(parsed),
      exists: true,
      headRefSha,
    }
  }

  private async loadNotePayload(
    noteId: string,
    index: SyncIndexPayload
  ): Promise<SyncNotePayload | null> {
    const entry = index.notes[noteId]
    if (!entry) return null

    const cached = await this.cache.getNote(noteId, entry.hash)
    if (cached) return cached

    const raw = await this.transport.getBytes(`${NOTES_DIR}/${noteId}.json`)
    if (!raw) return null
    const payload = decodeJsonBytes<SyncNotePayload>(raw)
    if (!payload?.note) return null
    await this.cache.putNote(payload)
    return payload
  }

  private async loadNotePayloadsBatch(
    noteIds: string[],
    index: SyncIndexPayload
  ): Promise<Map<string, SyncNotePayload>> {
    const results = new Map<string, SyncNotePayload>()
    const concurrency = 6
    let cursor = 0

    const worker = async () => {
      while (cursor < noteIds.length) {
        const id = noteIds[cursor++]
        const payload = await this.loadNotePayload(id, index)
        if (payload) {
          results.set(id, payload)
        }
      }
    }

    await Promise.all(
      Array.from({ length: Math.min(concurrency, noteIds.length) }, () => worker())
    )
    return results
  }

  private getAllFolders(index: SyncIndexPayload): FolderEntity[] {
    return Object.values(index.folders).map((p) => ({
      ...p.folder,
      excludeFromAll: Boolean(p.folder.excludeFromAll),
    }))
  }

  private buildNoteBackupWrite(
    note: NoteEntity,
    noteHash: string,
    mediaPaths: string[],
    indexRevision: number,
    reason: string
  ): { write: StagedWrite; snapshot: BackupSnapshot } {
    const nowIso = new Date().toISOString()
    const shortHash = noteHash.slice(0, 8)
    const backupId = `${makeBackupTimestamp(nowIso)}_${shortHash}`
    const relativePath = `${BACKUPS_DIR}/${note.id}/${backupId}.json`
    const snapshot: BackupSnapshot = {
      version: 1,
      kind: 'note',
      backupId,
      relativePath,
      createdAt: nowIso,
      reason,
      actor: this.config.deviceId,
      indexRevision,
      note,
      noteHash,
      mediaPaths,
    }
    return {
      write: {
        relativePath,
        bytes: encodeJsonBytes(snapshot),
        contentType: 'application/json; charset=utf-8',
      },
      snapshot,
    }
  }

  private buildTodoBackupWrite(
    todo: TodoEntity,
    todoHash: string,
    indexRevision: number,
    reason: string
  ): { write: StagedWrite; snapshot: BackupSnapshot } {
    const nowIso = new Date().toISOString()
    const shortHash = todoHash.slice(0, 8)
    const backupId = `${makeBackupTimestamp(nowIso)}_${shortHash}`
    const relativePath = `${TODO_BACKUPS_DIR}/${todo.id}/${backupId}.json`
    const snapshot: BackupSnapshot = {
      version: 1,
      kind: 'todo',
      backupId,
      relativePath,
      createdAt: nowIso,
      reason,
      actor: this.config.deviceId,
      indexRevision,
      todo,
      todoHash,
    }
    return {
      write: {
        relativePath,
        bytes: encodeJsonBytes(snapshot),
        contentType: 'application/json; charset=utf-8',
      },
      snapshot,
    }
  }

  private buildNextIndex(
    current: SyncIndexPayload,
    nowIso: string
  ): SyncIndexPayload {
    return {
      ...current,
      schemaVersion: 1,
      revision: current.revision + 1,
      updatedAt: nowIso,
      deviceId: this.config.deviceId,
    }
  }

  // ===========================================================================
  // 1. NOTES TOOLS
  // ===========================================================================

  async listNotes(options?: {
    folderId?: string | null
    includeSubfolders?: boolean
    excludeHiddenFolders?: boolean
    includeDeleted?: boolean
    onlyDeleted?: boolean
    includeTemplates?: boolean
    onlyPinned?: boolean
    noteType?: NoteType
    sortBy?: 'updatedAt' | 'createdAt' | 'title'
    limit?: number
    offset?: number
  }): Promise<{
    total: number
    count: number
    offset: number
    indexRevision: number
    notes: NoteListItem[]
  }> {
    const { index } = await this.fetchRemoteIndex()
    const folders = this.getAllFolders(index)
    const includeDeleted = Boolean(options?.includeDeleted || options?.onlyDeleted)
    const onlyDeleted = Boolean(options?.onlyDeleted)
    const includeTemplates = Boolean(options?.includeTemplates)
    const includeSubfolders = options?.includeSubfolders ?? true

    // Pre-filter using lightweight sync_index.json entries before loading note payloads
    const candidateIds = Object.entries(index.notes)
      .filter(([, entry]) => {
        if (onlyDeleted) return entry.isDeleted
        if (!includeDeleted && entry.isDeleted) return false
        return true
      })
      .map(([id]) => id)

    const payloads = await this.loadNotePayloadsBatch(candidateIds, index)

    const allowedFolderIds =
      options?.folderId && options.folderId !== '__uncategorized__'
        ? collectFolderAndSubfolderIds(options.folderId, folders, includeSubfolders)
        : null
    const excludedFolderIds =
      options?.excludeHiddenFolders && !allowedFolderIds && options?.folderId !== '__uncategorized__' && options?.folderId !== ''
        ? computeExcludedFolderIds(folders)
        : null

    const filtered: NoteListItem[] = []
    for (const id of candidateIds) {
      const payload = payloads.get(id)
      if (!payload) continue
      const note = payload.note

      if (onlyDeleted && !note.isDeleted) continue
      if (!includeDeleted && note.isDeleted) continue
      if (!includeTemplates && note.isTemplate) continue
      if (options?.onlyPinned && !note.isPinned) continue
      if (options?.noteType && note.noteType !== options.noteType) continue

      if (options?.folderId === '__uncategorized__' || options?.folderId === '') {
        if (note.folderId !== null && note.folderId !== '') continue
      } else if (allowedFolderIds) {
        if (!note.folderId || !allowedFolderIds.has(note.folderId)) continue
      } else if (excludedFolderIds && note.folderId && excludedFolderIds.has(note.folderId)) {
        continue
      }

      filtered.push({
        id: note.id,
        title: note.title,
        preview: buildPreviewSnippet(note.content, note.noteType),
        folderId: note.folderId,
        folderPath: formatFolderPath(note.folderId, folders),
        noteType: note.noteType,
        isPinned: note.isPinned,
        isDeleted: note.isDeleted,
        isTemplate: note.isTemplate,
        mediaCount: payload.mediaPaths.length,
        hash: payload.hash,
        createdAt: note.createdAt,
        updatedAt: note.updatedAt,
      })
    }

    const sortBy = options?.sortBy ?? 'updatedAt'
    filtered.sort((a, b) => {
      if (a.isPinned !== b.isPinned) return a.isPinned ? -1 : 1
      if (sortBy === 'title') {
        return a.title.localeCompare(b.title)
      }
      if (sortBy === 'createdAt') {
        return b.createdAt.localeCompare(a.createdAt)
      }
      return b.updatedAt.localeCompare(a.updatedAt)
    })

    const offset = Math.max(0, options?.offset ?? 0)
    const limit = Math.max(1, Math.min(200, options?.limit ?? 50))
    const page = filtered.slice(offset, offset + limit)

    return {
      total: filtered.length,
      count: page.length,
      offset,
      indexRevision: index.revision,
      notes: page,
    }
  }

  async searchNotes(options: {
    query: string
    folderId?: string
    includeSubfolders?: boolean
    includeDeleted?: boolean
    limit?: number
  }): Promise<{
    query: string
    total: number
    indexRevision: number
    hits: SearchNoteHit[]
  }> {
    const rawQuery = options.query.trim()
    if (!rawQuery) {
      throw new GuardrailError('VALIDATION_ERROR', 'Search query cannot be empty.')
    }

    const { index } = await this.fetchRemoteIndex()
    const folders = this.getAllFolders(index)
    const includeDeleted = Boolean(options.includeDeleted)
    const includeSubfolders = options.includeSubfolders ?? true

    const candidateIds = Object.entries(index.notes)
      .filter(([, entry]) => includeDeleted || !entry.isDeleted)
      .map(([id]) => id)

    const payloads = await this.loadNotePayloadsBatch(candidateIds, index)
    const allowedFolderIds = options.folderId
      ? collectFolderAndSubfolderIds(options.folderId, folders, includeSubfolders)
      : null

    const lowerQuery = rawQuery.toLowerCase()
    const terms = lowerQuery.split(/\s+/).filter((t) => t.length > 0)
    const hits: SearchNoteHit[] = []

    for (const id of candidateIds) {
      const payload = payloads.get(id)
      if (!payload) continue
      const note = payload.note
      if (!includeDeleted && note.isDeleted) continue
      if (note.isTemplate) continue
      if (allowedFolderIds && (!note.folderId || !allowedFolderIds.has(note.folderId))) {
        continue
      }

      const titleLower = note.title.toLowerCase()
      const plain = extractPlainText(note.content, note.noteType)
      const plainLower = plain.toLowerCase()
      const combined = `${titleLower}\n${plainLower}`

      if (!terms.every((t) => combined.includes(t))) {
        continue
      }

      let score = 0
      if (titleLower.includes(lowerQuery)) score += 10
      for (const term of terms) {
        if (titleLower.includes(term)) score += 4
        if (plainLower.includes(term)) score += 2
      }
      if (plainLower.includes(lowerQuery)) score += 5

      // Build contextual snippet around first matching term
      let matchIdx = plainLower.indexOf(lowerQuery)
      if (matchIdx === -1) {
        for (const term of terms) {
          const idx = plainLower.indexOf(term)
          if (idx !== -1) {
            matchIdx = idx
            break
          }
        }
      }

      let snippet: string
      if (matchIdx === -1) {
        snippet = buildPreviewSnippet(note.content, note.noteType, 180)
      } else {
        const start = Math.max(0, matchIdx - 60)
        const end = Math.min(plain.length, matchIdx + 120)
        snippet = `${start > 0 ? '…' : ''}${plain.slice(start, end).replace(/\s+/g, ' ').trim()}${end < plain.length ? '…' : ''}`
      }

      hits.push({
        id: note.id,
        title: note.title,
        preview: buildPreviewSnippet(note.content, note.noteType),
        snippet,
        matchScore: score,
        folderId: note.folderId,
        folderPath: formatFolderPath(note.folderId, folders),
        noteType: note.noteType,
        isPinned: note.isPinned,
        isDeleted: note.isDeleted,
        isTemplate: note.isTemplate,
        mediaCount: payload.mediaPaths.length,
        hash: payload.hash,
        createdAt: note.createdAt,
        updatedAt: note.updatedAt,
      })
    }

    hits.sort((a, b) => {
      if (b.matchScore !== a.matchScore) return b.matchScore - a.matchScore
      return b.updatedAt.localeCompare(a.updatedAt)
    })

    const limit = Math.max(1, Math.min(100, options.limit ?? 20))
    return {
      query: rawQuery,
      total: hits.length,
      indexRevision: index.revision,
      hits: hits.slice(0, limit),
    }
  }

  async readNote(options: {
    noteId: string
    includeRawHtml?: boolean
  }): Promise<ReadNoteResult> {
    const { index } = await this.fetchRemoteIndex()
    const folders = this.getAllFolders(index)
    const payload = await this.loadNotePayload(options.noteId, index)
    if (!payload) {
      throw new GuardrailError('NOT_FOUND', `Note "${options.noteId}" not found.`)
    }

    const note = payload.note
    const folderPath = formatFolderPath(note.folderId, folders)
    const plainTextLength = extractPlainText(note.content, note.noteType).length

    if (note.noteType === 'Drawing') {
      return {
        id: note.id,
        title: note.title,
        folderId: note.folderId,
        folderPath,
        noteType: note.noteType,
        isPinned: note.isPinned,
        isDeleted: note.isDeleted,
        isTemplate: note.isTemplate,
        createdAt: note.createdAt,
        updatedAt: note.updatedAt,
        hash: payload.hash,
        indexRevision: index.revision,
        contentFormat: 'drawing',
        content: '[Handwriting / Drawing note — body cannot be edited as text via MCP]',
        plainTextLength: 0,
        mediaItems: [],
        mediaPaths: payload.mediaPaths,
        warning:
          'This is a Drawing note. Only metadata (title, folderId, isPinned) may be updated via update_note.',
      }
    }

    if (note.noteType === 'RICH_TEXT') {
      const { markdown, mediaItems } = richHtmlToMarkdown(note.content)
      return {
        id: note.id,
        title: note.title,
        folderId: note.folderId,
        folderPath,
        noteType: note.noteType,
        isPinned: note.isPinned,
        isDeleted: note.isDeleted,
        isTemplate: note.isTemplate,
        createdAt: note.createdAt,
        updatedAt: note.updatedAt,
        hash: payload.hash,
        indexRevision: index.revision,
        contentFormat: 'markdown',
        content: markdown,
        plainTextLength,
        mediaItems: mediaItems.map((m) => ({
          placeholder: m.placeholder,
          type: m.type,
          src: m.src,
          mediaPath: m.mediaPath,
          alt: m.alt,
          scale: m.scale,
          name: m.name,
          size: m.size,
          mime: m.mime,
        })),
        mediaPaths: payload.mediaPaths,
        rawHtml: options.includeRawHtml ? note.content : undefined,
      }
    }

    return {
      id: note.id,
      title: note.title,
      folderId: note.folderId,
      folderPath,
      noteType: note.noteType,
      isPinned: note.isPinned,
      isDeleted: note.isDeleted,
      isTemplate: note.isTemplate,
      createdAt: note.createdAt,
      updatedAt: note.updatedAt,
      hash: payload.hash,
      indexRevision: index.revision,
      contentFormat: note.noteType === 'MARKDOWN' ? 'markdown' : 'plain',
      content: note.content,
      plainTextLength,
      mediaItems: [],
      mediaPaths: payload.mediaPaths,
    }
  }

  private convertInputContentForNote(
    content: string,
    noteType: NoteType,
    contentFormat: ContentFormat,
    existingMediaItems: ProtectedMediaItem[] = []
  ): string {
    if (noteType !== 'RICH_TEXT') {
      return content
    }
    if (contentFormat === 'html') {
      return content
    }
    if (contentFormat === 'plain') {
      return plainTextToTipTapHtml(content)
    }
    return markdownToTipTapHtml(content, existingMediaItems)
  }

  async createNote(options: {
    title: string
    content?: string
    contentFormat?: ContentFormat
    noteType?: NoteType
    folderId?: string | null
    isPinned?: boolean
  }): Promise<{
    note: NoteListItem
    indexRevision: number
    commitSha?: string
  }> {
    this.assertPermission('safe-write', 'create_note')

    return this.withWriteLock(async () => {
      const { index, headRefSha } = await this.fetchRemoteIndex()
      const folders = this.getAllFolders(index)

      const noteType: NoteType = options.noteType ?? 'RICH_TEXT'
      if (noteType === 'Drawing') {
        throw new GuardrailError(
          'VALIDATION_ERROR',
          'Cannot create Drawing notes via MCP. Use RICH_TEXT, MARKDOWN, PLAIN_TEXT, or TODO.'
        )
      }

      const normalizedFolderId =
        options.folderId && options.folderId.trim().length > 0
          ? options.folderId.trim()
          : null
      if (normalizedFolderId && !index.folders[normalizedFolderId]) {
        throw new GuardrailError(
          'VALIDATION_ERROR',
          `Folder "${normalizedFolderId}" does not exist. Call list_folders or create_folder first.`
        )
      }

      const nowIso = new Date().toISOString()
      const noteId = randomUUID()
      const contentFormat: ContentFormat = options.contentFormat ?? 'markdown'
      const storedContent = this.convertInputContentForNote(
        options.content ?? '',
        noteType,
        contentFormat
      )

      const note: NoteEntity = {
        id: noteId,
        title: options.title,
        content: storedContent,
        createdAt: nowIso,
        updatedAt: nowIso,
        isPinned: Boolean(options.isPinned),
        isDeleted: false,
        folderId: normalizedFolderId,
        noteType,
        isTemplate: false,
      }

      const hash = computeNoteHash(note)
      const mediaPaths = extractBackupMediaRelativePaths(note)
      const payload: SyncNotePayload = { note, hash, mediaPaths }

      const nextIndex = this.buildNextIndex(index, nowIso)
      nextIndex.notes[noteId] = {
        hash,
        updatedAt: nowIso,
        isDeleted: false,
        mediaPaths,
      }
      delete nextIndex.noteTombstones[noteId]

      const commitRes = await this.transport.commitBatch({
        writes: [
          {
            relativePath: `${NOTES_DIR}/${noteId}.json`,
            bytes: encodeJsonBytes(payload),
            contentType: 'application/json; charset=utf-8',
          },
          {
            relativePath: INDEX_FILE,
            bytes: encodeJsonBytes(nextIndex),
            contentType: 'application/json; charset=utf-8',
          },
        ],
        commitMessage: `KoriNote MCP #${nextIndex.revision}: create note "${note.title.slice(0, 40)}"`,
        expectedBaseRefSha: headRefSha,
      })

      await this.cache.putNote(payload)

      return {
        note: {
          id: note.id,
          title: note.title,
          preview: buildPreviewSnippet(note.content, note.noteType),
          folderId: note.folderId,
          folderPath: formatFolderPath(note.folderId, folders),
          noteType: note.noteType,
          isPinned: note.isPinned,
          isDeleted: note.isDeleted,
          isTemplate: note.isTemplate,
          mediaCount: mediaPaths.length,
          hash,
          createdAt: note.createdAt,
          updatedAt: note.updatedAt,
        },
        indexRevision: nextIndex.revision,
        commitSha: commitRes.commitSha,
      }
    })
  }

  async appendNote(options: {
    noteId: string
    content: string
    contentFormat?: ContentFormat
    expectedHash?: string
    separator?: string
  }): Promise<{
    noteId: string
    title: string
    previousHash: string
    newHash: string
    backupPath: string
    indexRevision: number
    commitSha?: string
  }> {
    this.assertPermission('safe-write', 'append_note')
    if (!options.content || options.content.trim().length === 0) {
      throw new GuardrailError('VALIDATION_ERROR', 'Content to append cannot be empty.')
    }

    return this.withWriteLock(async () => {
      const { index, headRefSha } = await this.fetchRemoteIndex()
      const currentPayload = await this.loadNotePayload(options.noteId, index)
      if (!currentPayload) {
        throw new GuardrailError('NOT_FOUND', `Note "${options.noteId}" not found.`)
      }

      const currentNote = currentPayload.note
      const currentHash = computeNoteHash(currentNote)

      if (options.expectedHash && options.expectedHash !== currentHash) {
        throw new GuardrailError(
          'CONFLICT',
          `Optimistic concurrency check failed for note "${options.noteId}". Expected hash ${options.expectedHash}, but remote hash is ${currentHash}. Re-read the note before appending.`,
          { expectedHash: options.expectedHash, currentHash }
        )
      }

      if (currentNote.noteType === 'Drawing') {
        throw new GuardrailError(
          'DRAWING_PROTECTED',
          'Cannot append text to a Drawing note.'
        )
      }

      const format: ContentFormat = options.contentFormat ?? 'markdown'
      let nextContent: string
      if (currentNote.noteType === 'RICH_TEXT') {
        const appendedHtml = this.convertInputContentForNote(
          options.content,
          'RICH_TEXT',
          format
        )
        const existing = currentNote.content.trim()
        nextContent = existing ? `${existing}\n${appendedHtml}` : appendedHtml
      } else {
        const sep = options.separator ?? '\n\n'
        const existing = currentNote.content
        nextContent = existing.trim().length > 0 ? `${existing}${sep}${options.content}` : options.content
      }

      const nowIso = new Date().toISOString()
      const updatedNote: NoteEntity = {
        ...currentNote,
        content: nextContent,
        updatedAt: nowIso,
      }
      const newHash = computeNoteHash(updatedNote)
      const mediaPaths = extractBackupMediaRelativePaths(updatedNote)
      const nextPayload: SyncNotePayload = {
        note: updatedNote,
        hash: newHash,
        mediaPaths,
      }

      const backup = this.buildNoteBackupWrite(
        currentNote,
        currentHash,
        currentPayload.mediaPaths,
        index.revision,
        'pre-append'
      )

      const nextIndex = this.buildNextIndex(index, nowIso)
      nextIndex.notes[updatedNote.id] = {
        hash: newHash,
        updatedAt: nowIso,
        isDeleted: updatedNote.isDeleted,
        mediaPaths,
      }

      const commitRes = await this.transport.commitBatch({
        writes: [
          backup.write,
          {
            relativePath: `${NOTES_DIR}/${updatedNote.id}.json`,
            bytes: encodeJsonBytes(nextPayload),
            contentType: 'application/json; charset=utf-8',
          },
          {
            relativePath: INDEX_FILE,
            bytes: encodeJsonBytes(nextIndex),
            contentType: 'application/json; charset=utf-8',
          },
        ],
        commitMessage: `KoriNote MCP #${nextIndex.revision}: append note "${updatedNote.title.slice(0, 40)}"`,
        expectedBaseRefSha: headRefSha,
      })

      await this.cache.putNote(nextPayload)

      return {
        noteId: updatedNote.id,
        title: updatedNote.title,
        previousHash: currentHash,
        newHash,
        backupPath: backup.snapshot.relativePath,
        indexRevision: nextIndex.revision,
        commitSha: commitRes.commitSha,
      }
    })
  }

  async updateNote(options: {
    noteId: string
    expectedHash: string
    title?: string
    content?: string
    contentFormat?: ContentFormat
    folderId?: string | null
    isPinned?: boolean
    confirmDestructive?: boolean
  }): Promise<{
    noteId: string
    title: string
    previousHash: string
    newHash: string
    backupPath: string
    indexRevision: number
    commitSha?: string
  }> {
    this.assertPermission('safe-write', 'update_note')

    if (!options.expectedHash || options.expectedHash.trim().length === 0) {
      throw new GuardrailError(
        'VALIDATION_ERROR',
        'expectedHash is required for update_note. Call read_note first and pass its hash to prevent overwriting concurrent edits.'
      )
    }

    return this.withWriteLock(async () => {
      const { index, headRefSha } = await this.fetchRemoteIndex()
      const currentPayload = await this.loadNotePayload(options.noteId, index)
      if (!currentPayload) {
        throw new GuardrailError('NOT_FOUND', `Note "${options.noteId}" not found.`)
      }

      const currentNote = currentPayload.note
      const currentHash = computeNoteHash(currentNote)

      // Layer 4: Optimistic concurrency check
      if (options.expectedHash !== currentHash) {
        throw new GuardrailError(
          'CONFLICT',
          `Conflict detected for note "${options.noteId}": expectedHash (${options.expectedHash}) does not match current remote hash (${currentHash}). The note was likely edited on your phone. Call read_note to inspect the latest version before retrying.`,
          {
            noteId: options.noteId,
            expectedHash: options.expectedHash,
            currentHash,
            remoteUpdatedAt: currentNote.updatedAt,
          }
        )
      }

      if (currentNote.noteType === 'Drawing' && options.content !== undefined) {
        throw new GuardrailError(
          'DRAWING_PROTECTED',
          'Cannot overwrite content of a Drawing note. You may still update title, folderId, or isPinned.'
        )
      }

      let nextFolderId = currentNote.folderId
      if (options.folderId !== undefined) {
        const cleaned = options.folderId?.trim() || null
        if (cleaned !== null && !index.folders[cleaned]) {
          throw new GuardrailError(
            'VALIDATION_ERROR',
            `Target folder "${cleaned}" does not exist.`
          )
        }
        nextFolderId = cleaned
      }

      let nextContent = currentNote.content
      if (options.content !== undefined) {
        const format: ContentFormat = options.contentFormat ?? 'markdown'
        const existingMedia =
          currentNote.noteType === 'RICH_TEXT'
            ? extractProtectedMediaFromHtml(currentNote.content).mediaItems
            : []

        // Check for unknown/invented placeholders if markdown format
        if (currentNote.noteType === 'RICH_TEXT' && format === 'markdown') {
          const validPlaceholderSet = new Set(existingMedia.map((m) => m.placeholder))
          const usedPlaceholders = findPlaceholdersInText(options.content)
          const unknown = usedPlaceholders.filter((p) => !validPlaceholderSet.has(p))
          if (unknown.length > 0) {
            throw new GuardrailError(
              'VALIDATION_ERROR',
              `Unknown media placeholder(s): ${unknown.join(', ')}. Only preserve placeholders returned by read_note.`
            )
          }
        }

        nextContent = this.convertInputContentForNote(
          options.content,
          currentNote.noteType,
          format,
          existingMedia
        )

        // Layer 3: Destructive-edit guard (shrink >30% OR dropped media references)
        const reasons: string[] = []
        const details: Record<string, unknown> = {}

        // 3a. Media preservation check (both HTML placeholders and extracted relative paths)
        const missingPlaceholders: string[] = []
        if (currentNote.noteType === 'RICH_TEXT' && format === 'markdown') {
          const present = new Set(findPlaceholdersInText(options.content))
          for (const item of existingMedia) {
            if (!present.has(item.placeholder)) {
              missingPlaceholders.push(item.placeholder)
            }
          }
        }

        const oldMediaPaths = extractBackupMediaRelativePaths(currentNote)
        const newMediaPaths = new Set(
          extractBackupMediaRelativePaths({ ...currentNote, content: nextContent })
        )
        const droppedMediaPaths = oldMediaPaths.filter((p) => !newMediaPaths.has(p))

        if (missingPlaceholders.length > 0 || droppedMediaPaths.length > 0) {
          reasons.push(
            `Update drops existing media reference(s): ${[...missingPlaceholders, ...droppedMediaPaths].join(', ')}`
          )
          details.missingPlaceholders = missingPlaceholders
          details.droppedMediaPaths = droppedMediaPaths
        }

        // 3b. Plain-text shrink ratio check
        const oldPlainLen = extractPlainText(currentNote.content, currentNote.noteType).length
        const newPlainLen = extractPlainText(nextContent, currentNote.noteType).length
        if (
          oldPlainLen >= this.config.minShrinkCheckChars &&
          newPlainLen < oldPlainLen
        ) {
          const shrinkRatio = (oldPlainLen - newPlainLen) / oldPlainLen
          if (shrinkRatio > this.config.maxShrinkRatio) {
            const pct = Math.round(shrinkRatio * 100)
            const maxPct = Math.round(this.config.maxShrinkRatio * 100)
            reasons.push(
              `Text length shrank by ${pct}% (${oldPlainLen} -> ${newPlainLen} chars), exceeding safety threshold of ${maxPct}%`
            )
            details.oldPlainTextLength = oldPlainLen
            details.newPlainTextLength = newPlainLen
            details.shrinkPercent = pct
            details.maxAllowedShrinkPercent = maxPct
          }
        }

        if (reasons.length > 0) {
          if (!options.confirmDestructive) {
            throw new GuardrailError(
              'DESTRUCTIVE_EDIT_BLOCKED',
              `Destructive edit blocked by safety guardrail: ${reasons.join('; ')}. Keep all existing media placeholders ([[kori-image:N]] / [[kori-attachment:N]]) and verify no unintended deletion occurred. If intentional, re-call with confirmDestructive: true (requires permission level "full").`,
              details
            )
          }
          // Even with confirmDestructive=true, require permissionLevel === 'full'
          this.assertPermission('full', 'update_note (confirmDestructive=true)')
        }
      }

      const nowIso = new Date().toISOString()
      const updatedNote: NoteEntity = {
        ...currentNote,
        title: options.title !== undefined ? options.title : currentNote.title,
        content: nextContent,
        folderId: nextFolderId,
        isPinned: options.isPinned !== undefined ? options.isPinned : currentNote.isPinned,
        updatedAt: nowIso,
      }

      const newHash = computeNoteHash(updatedNote)
      const mediaPaths = extractBackupMediaRelativePaths(updatedNote)
      const nextPayload: SyncNotePayload = {
        note: updatedNote,
        hash: newHash,
        mediaPaths,
      }

      // Layer 2: Automatic pre-edit snapshot in .mcp_backups/
      const backup = this.buildNoteBackupWrite(
        currentNote,
        currentHash,
        currentPayload.mediaPaths,
        index.revision,
        options.confirmDestructive ? 'pre-destructive-update' : 'pre-update'
      )

      const nextIndex = this.buildNextIndex(index, nowIso)
      nextIndex.notes[updatedNote.id] = {
        hash: newHash,
        updatedAt: nowIso,
        isDeleted: updatedNote.isDeleted,
        mediaPaths,
      }

      const commitRes = await this.transport.commitBatch({
        writes: [
          backup.write,
          {
            relativePath: `${NOTES_DIR}/${updatedNote.id}.json`,
            bytes: encodeJsonBytes(nextPayload),
            contentType: 'application/json; charset=utf-8',
          },
          {
            relativePath: INDEX_FILE,
            bytes: encodeJsonBytes(nextIndex),
            contentType: 'application/json; charset=utf-8',
          },
        ],
        commitMessage: `KoriNote MCP #${nextIndex.revision}: update note "${updatedNote.title.slice(0, 40)}"`,
        expectedBaseRefSha: headRefSha,
      })

      await this.cache.putNote(nextPayload)

      return {
        noteId: updatedNote.id,
        title: updatedNote.title,
        previousHash: currentHash,
        newHash,
        backupPath: backup.snapshot.relativePath,
        indexRevision: nextIndex.revision,
        commitSha: commitRes.commitSha,
      }
    })
  }

  async batchOrganizeNotes(options: {
    operations: BatchOrganizeOperation[]
    dryRun?: boolean
  }): Promise<{
    dryRun: boolean
    affectedCount: number
    changes: Array<{
      noteId: string
      title: string
      before: { folderId: string | null; folderPath: string; isPinned: boolean; isDeleted: boolean }
      after: { folderId: string | null; folderPath: string; isPinned: boolean; isDeleted: boolean }
      changedFields: string[]
    }>
    indexRevision: number
    backupPaths?: string[]
    commitSha?: string
    message: string
  }> {
    if (!options.operations || options.operations.length === 0) {
      throw new GuardrailError('VALIDATION_ERROR', 'operations array cannot be empty.')
    }
    if (options.operations.length > 100) {
      throw new GuardrailError(
        'VALIDATION_ERROR',
        'batch_organize_notes supports at most 100 operations per call.'
      )
    }

    const dryRun = options.dryRun ?? true
    const hasTrashOp = options.operations.some((op) => op.trash === true)

    if (!dryRun) {
      this.assertPermission(
        hasTrashOp ? 'full' : 'safe-write',
        hasTrashOp ? 'batch_organize_notes (trash)' : 'batch_organize_notes'
      )
    }

    const execute = async () => {
      const { index, headRefSha } = await this.fetchRemoteIndex()
      const folders = this.getAllFolders(index)
      const uniqueIds = Array.from(new Set(options.operations.map((op) => op.noteId)))
      if (uniqueIds.length !== options.operations.length) {
        throw new GuardrailError(
          'VALIDATION_ERROR',
          'Duplicate noteId found in batch_organize_notes operations.'
        )
      }

      const payloads = await this.loadNotePayloadsBatch(uniqueIds, index)
      const nowIso = new Date().toISOString()

      const changes: Array<{
        noteId: string
        title: string
        before: { folderId: string | null; folderPath: string; isPinned: boolean; isDeleted: boolean }
        after: { folderId: string | null; folderPath: string; isPinned: boolean; isDeleted: boolean }
        changedFields: string[]
      }> = []

      const writes: StagedWrite[] = []
      const backupPaths: string[] = []
      const updatedPayloads: SyncNotePayload[] = []
      const nextIndex = this.buildNextIndex(index, nowIso)

      for (const op of options.operations) {
        const currentPayload = payloads.get(op.noteId)
        if (!currentPayload) {
          throw new GuardrailError('NOT_FOUND', `Note "${op.noteId}" not found.`)
        }
        const currentNote = currentPayload.note
        const currentHash = computeNoteHash(currentNote)

        if (op.expectedHash && op.expectedHash !== currentHash) {
          throw new GuardrailError(
            'CONFLICT',
            `Hash mismatch for note "${op.noteId}": expected ${op.expectedHash}, remote is ${currentHash}.`,
            { noteId: op.noteId, expectedHash: op.expectedHash, currentHash }
          )
        }

        let targetFolderId = currentNote.folderId
        if (op.folderId !== undefined) {
          const cleaned = op.folderId?.trim() || null
          if (cleaned !== null && !index.folders[cleaned]) {
            throw new GuardrailError(
              'VALIDATION_ERROR',
              `Target folder "${cleaned}" does not exist.`
            )
          }
          targetFolderId = cleaned
        }

        const targetPinned = op.isPinned !== undefined ? op.isPinned : currentNote.isPinned
        const targetDeleted = op.trash !== undefined ? op.trash : currentNote.isDeleted

        const changedFields: string[] = []
        if (targetFolderId !== currentNote.folderId) changedFields.push('folderId')
        if (targetPinned !== currentNote.isPinned) changedFields.push('isPinned')
        if (targetDeleted !== currentNote.isDeleted) changedFields.push('isDeleted')

        if (changedFields.length === 0) continue

        changes.push({
          noteId: currentNote.id,
          title: currentNote.title,
          before: {
            folderId: currentNote.folderId,
            folderPath: formatFolderPath(currentNote.folderId, folders),
            isPinned: currentNote.isPinned,
            isDeleted: currentNote.isDeleted,
          },
          after: {
            folderId: targetFolderId,
            folderPath: formatFolderPath(targetFolderId, folders),
            isPinned: targetPinned,
            isDeleted: targetDeleted,
          },
          changedFields,
        })

        if (!dryRun) {
          const updatedNote: NoteEntity = {
            ...currentNote,
            folderId: targetFolderId,
            isPinned: targetPinned,
            isDeleted: targetDeleted,
            updatedAt: nowIso,
          }
          const newHash = computeNoteHash(updatedNote)
          const mediaPaths = extractBackupMediaRelativePaths(updatedNote)
          const nextPayload: SyncNotePayload = {
            note: updatedNote,
            hash: newHash,
            mediaPaths,
          }

          const backup = this.buildNoteBackupWrite(
            currentNote,
            currentHash,
            currentPayload.mediaPaths,
            index.revision,
            'pre-batch-organize'
          )
          writes.push(backup.write)
          backupPaths.push(backup.snapshot.relativePath)

          writes.push({
            relativePath: `${NOTES_DIR}/${updatedNote.id}.json`,
            bytes: encodeJsonBytes(nextPayload),
            contentType: 'application/json; charset=utf-8',
          })

          nextIndex.notes[updatedNote.id] = {
            hash: newHash,
            updatedAt: nowIso,
            isDeleted: updatedNote.isDeleted,
            mediaPaths,
          }
          updatedPayloads.push(nextPayload)
        }
      }

      if (dryRun) {
        return {
          dryRun: true,
          affectedCount: changes.length,
          changes,
          indexRevision: index.revision,
          message:
            changes.length === 0
              ? 'Dry-run complete: no changes needed.'
              : `Dry-run preview: ${changes.length} note(s) will be updated. Re-call with dryRun: false after confirming with the user.`,
        }
      }

      if (changes.length === 0) {
        return {
          dryRun: false,
          affectedCount: 0,
          changes: [],
          indexRevision: index.revision,
          backupPaths: [],
          message: 'No notes required changes.',
        }
      }

      writes.push({
        relativePath: INDEX_FILE,
        bytes: encodeJsonBytes(nextIndex),
        contentType: 'application/json; charset=utf-8',
      })

      const commitRes = await this.transport.commitBatch({
        writes,
        commitMessage: `KoriNote MCP #${nextIndex.revision}: batch organize ${changes.length} note(s)`,
        expectedBaseRefSha: headRefSha,
      })

      for (const p of updatedPayloads) {
        await this.cache.putNote(p)
      }

      return {
        dryRun: false,
        affectedCount: changes.length,
        changes,
        indexRevision: nextIndex.revision,
        backupPaths,
        commitSha: commitRes.commitSha,
        message: `Successfully organized ${changes.length} note(s) in a single atomic commit.`,
      }
    }

    return dryRun ? execute() : this.withWriteLock(execute)
  }

  async trashNote(options: {
    noteId: string
    expectedHash?: string
  }): Promise<{
    noteId: string
    title: string
    isDeleted: true
    backupPath: string
    indexRevision: number
    commitSha?: string
  }> {
    // Layer 5: trashing notes requires 'full' permission; Layer 1: NEVER hard-deletes
    this.assertPermission('full', 'trash_note')

    return this.withWriteLock(async () => {
      const { index, headRefSha } = await this.fetchRemoteIndex()
      const currentPayload = await this.loadNotePayload(options.noteId, index)
      if (!currentPayload) {
        throw new GuardrailError('NOT_FOUND', `Note "${options.noteId}" not found.`)
      }

      const currentNote = currentPayload.note
      const currentHash = computeNoteHash(currentNote)

      if (options.expectedHash && options.expectedHash !== currentHash) {
        throw new GuardrailError(
          'CONFLICT',
          `Conflict detected for note "${options.noteId}": expected hash ${options.expectedHash}, remote is ${currentHash}.`,
          { expectedHash: options.expectedHash, currentHash }
        )
      }

      if (currentNote.isDeleted) {
        return {
          noteId: currentNote.id,
          title: currentNote.title,
          isDeleted: true,
          backupPath: '',
          indexRevision: index.revision,
        }
      }

      const nowIso = new Date().toISOString()
      const trashedNote: NoteEntity = {
        ...currentNote,
        isDeleted: true,
        updatedAt: nowIso,
      }
      const newHash = computeNoteHash(trashedNote)
      const mediaPaths = extractBackupMediaRelativePaths(trashedNote)
      const nextPayload: SyncNotePayload = {
        note: trashedNote,
        hash: newHash,
        mediaPaths,
      }

      const backup = this.buildNoteBackupWrite(
        currentNote,
        currentHash,
        currentPayload.mediaPaths,
        index.revision,
        'pre-trash'
      )

      const nextIndex = this.buildNextIndex(index, nowIso)
      nextIndex.notes[trashedNote.id] = {
        hash: newHash,
        updatedAt: nowIso,
        isDeleted: true,
        mediaPaths,
      }

      const commitRes = await this.transport.commitBatch({
        writes: [
          backup.write,
          {
            relativePath: `${NOTES_DIR}/${trashedNote.id}.json`,
            bytes: encodeJsonBytes(nextPayload),
            contentType: 'application/json; charset=utf-8',
          },
          {
            relativePath: INDEX_FILE,
            bytes: encodeJsonBytes(nextIndex),
            contentType: 'application/json; charset=utf-8',
          },
        ],
        commitMessage: `KoriNote MCP #${nextIndex.revision}: move note to trash "${trashedNote.title.slice(0, 40)}"`,
        expectedBaseRefSha: headRefSha,
      })

      await this.cache.putNote(nextPayload)

      return {
        noteId: trashedNote.id,
        title: trashedNote.title,
        isDeleted: true,
        backupPath: backup.snapshot.relativePath,
        indexRevision: nextIndex.revision,
        commitSha: commitRes.commitSha,
      }
    })
  }

  async restoreNote(options: {
    noteId: string
    folderId?: string | null
  }): Promise<{
    noteId: string
    title: string
    folderId: string | null
    isDeleted: false
    newHash: string
    indexRevision: number
    commitSha?: string
  }> {
    this.assertPermission('safe-write', 'restore_note')

    return this.withWriteLock(async () => {
      const { index, headRefSha } = await this.fetchRemoteIndex()
      const currentPayload = await this.loadNotePayload(options.noteId, index)
      if (!currentPayload) {
        throw new GuardrailError('NOT_FOUND', `Note "${options.noteId}" not found.`)
      }

      const currentNote = currentPayload.note
      let targetFolderId = currentNote.folderId
      if (options.folderId !== undefined) {
        const cleaned = options.folderId?.trim() || null
        if (cleaned !== null && !index.folders[cleaned]) {
          throw new GuardrailError(
            'VALIDATION_ERROR',
            `Target folder "${cleaned}" does not exist.`
          )
        }
        targetFolderId = cleaned
      } else if (targetFolderId && !index.folders[targetFolderId]) {
        targetFolderId = null
      }

      const nowIso = new Date().toISOString()
      const restoredNote: NoteEntity = {
        ...currentNote,
        isDeleted: false,
        folderId: targetFolderId,
        updatedAt: nowIso,
      }
      const newHash = computeNoteHash(restoredNote)
      const mediaPaths = extractBackupMediaRelativePaths(restoredNote)
      const nextPayload: SyncNotePayload = {
        note: restoredNote,
        hash: newHash,
        mediaPaths,
      }

      const nextIndex = this.buildNextIndex(index, nowIso)
      nextIndex.notes[restoredNote.id] = {
        hash: newHash,
        updatedAt: nowIso,
        isDeleted: false,
        mediaPaths,
      }

      const commitRes = await this.transport.commitBatch({
        writes: [
          {
            relativePath: `${NOTES_DIR}/${restoredNote.id}.json`,
            bytes: encodeJsonBytes(nextPayload),
            contentType: 'application/json; charset=utf-8',
          },
          {
            relativePath: INDEX_FILE,
            bytes: encodeJsonBytes(nextIndex),
            contentType: 'application/json; charset=utf-8',
          },
        ],
        commitMessage: `KoriNote MCP #${nextIndex.revision}: restore note "${restoredNote.title.slice(0, 40)}"`,
        expectedBaseRefSha: headRefSha,
      })

      await this.cache.putNote(nextPayload)

      return {
        noteId: restoredNote.id,
        title: restoredNote.title,
        folderId: restoredNote.folderId,
        isDeleted: false,
        newHash,
        indexRevision: nextIndex.revision,
        commitSha: commitRes.commitSha,
      }
    })
  }

  // ===========================================================================
  // 2. FOLDERS TOOLS (strict 2-level hierarchy)
  // ===========================================================================

  async listFolders(): Promise<{
    indexRevision: number
    totalFolders: number
    uncategorizedNoteCount: number
    trashedNoteCount: number
    tree: FolderTreeItem[]
  }> {
    const { index } = await this.fetchRemoteIndex()
    const folders = this.getAllFolders(index)

    const activeIds = Object.entries(index.notes)
      .filter(([, entry]) => !entry.isDeleted)
      .map(([id]) => id)
    const trashedNoteCount = Object.values(index.notes).filter((e) => e.isDeleted).length
    const payloads = await this.loadNotePayloadsBatch(activeIds, index)

    const directCounts = new Map<string, number>()
    let uncategorizedNoteCount = 0

    for (const payload of payloads.values()) {
      const note = payload.note
      if (note.isDeleted || note.isTemplate) continue
      if (note.folderId && index.folders[note.folderId]) {
        directCounts.set(note.folderId, (directCounts.get(note.folderId) ?? 0) + 1)
      } else {
        uncategorizedNoteCount++
      }
    }

    const tree = buildFolderTree(folders, directCounts)
    return {
      indexRevision: index.revision,
      totalFolders: folders.length,
      uncategorizedNoteCount,
      trashedNoteCount,
      tree,
    }
  }

  async createFolder(options: {
    name: string
    parentId?: string | null
    color?: string | number
    isStarred?: boolean
    excludeFromAll?: boolean
    sortOrder?: number
  }): Promise<{
    folder: FolderEntity
    path: string
    hash: string
    indexRevision: number
    commitSha?: string
  }> {
    this.assertPermission('safe-write', 'create_folder')

    const trimmedName = options.name.trim()
    if (!trimmedName) {
      throw new GuardrailError('VALIDATION_ERROR', 'Folder name cannot be empty.')
    }

    return this.withWriteLock(async () => {
      const { index, headRefSha } = await this.fetchRemoteIndex()
      const allFolders = this.getAllFolders(index)
      const parentId = options.parentId?.trim() || null

      if (!canAssignParentFolder('', parentId, allFolders)) {
        throw new GuardrailError(
          'VALIDATION_ERROR',
          `Cannot create subfolder under parentId="${parentId}". KoriNote supports at most 2 folder levels (parent must exist and be a top-level folder).`
        )
      }

      const colorValue = resolveFolderColorValue(options.color)
      const nowIso = new Date().toISOString()
      const folderId = randomUUID()
      const nextSortOrder =
        options.sortOrder !== undefined
          ? Math.trunc(options.sortOrder)
          : allFolders.reduce((max, f) => Math.max(max, f.sortOrder), -1) + 1

      const folder: FolderEntity = {
        id: folderId,
        name: trimmedName,
        createdAt: nowIso,
        colorValue,
        isStarred: Boolean(options.isStarred),
        sortOrder: nextSortOrder,
        parentId,
        excludeFromAll: Boolean(options.excludeFromAll),
      }
      const hash = computeFolderHash(folder)

      const nextIndex = this.buildNextIndex(index, nowIso)
      nextIndex.folders[folderId] = {
        folder,
        hash,
        updatedAt: nowIso,
      }
      delete nextIndex.folderTombstones[folderId]

      const commitRes = await this.transport.commitBatch({
        writes: [
          {
            relativePath: INDEX_FILE,
            bytes: encodeJsonBytes(nextIndex),
            contentType: 'application/json; charset=utf-8',
          },
        ],
        commitMessage: `KoriNote MCP #${nextIndex.revision}: create folder "${trimmedName}"`,
        expectedBaseRefSha: headRefSha,
      })

      const nextFolders = [...allFolders, folder]
      return {
        folder,
        path: formatFolderPath(folderId, nextFolders),
        hash,
        indexRevision: nextIndex.revision,
        commitSha: commitRes.commitSha,
      }
    })
  }

  async renameFolder(options: {
    folderId: string
    name?: string
    parentId?: string | null
    color?: string | number
    isStarred?: boolean
    excludeFromAll?: boolean
    sortOrder?: number
  }): Promise<{
    folder: FolderEntity
    path: string
    hash: string
    indexRevision: number
    commitSha?: string
  }> {
    this.assertPermission('safe-write', 'rename_folder')

    return this.withWriteLock(async () => {
      const { index, headRefSha } = await this.fetchRemoteIndex()
      const existingPayload = index.folders[options.folderId]
      if (!existingPayload) {
        throw new GuardrailError('NOT_FOUND', `Folder "${options.folderId}" not found.`)
      }

      const existing = existingPayload.folder
      const allFolders = this.getAllFolders(index)

      const nextName =
        options.name !== undefined ? options.name.trim() : existing.name
      if (!nextName) {
        throw new GuardrailError('VALIDATION_ERROR', 'Folder name cannot be empty.')
      }

      const nextParentId =
        options.parentId !== undefined
          ? options.parentId?.trim() || null
          : existing.parentId

      if (
        options.parentId !== undefined &&
        !canAssignParentFolder(existing.id, nextParentId, allFolders)
      ) {
        throw new GuardrailError(
          'VALIDATION_ERROR',
          `Cannot assign parentId="${nextParentId}" to folder "${existing.id}". KoriNote supports at most 2 folder levels (a folder with subfolders cannot be demoted, and a subfolder cannot be a parent).`
        )
      }

      const nextColor =
        options.color !== undefined
          ? resolveFolderColorValue(options.color)
          : existing.colorValue

      const nowIso = new Date().toISOString()
      const updated: FolderEntity = {
        ...existing,
        name: nextName,
        parentId: nextParentId,
        colorValue: nextColor,
        isStarred: options.isStarred !== undefined ? options.isStarred : existing.isStarred,
        excludeFromAll:
          options.excludeFromAll !== undefined
            ? Boolean(options.excludeFromAll)
            : Boolean(existing.excludeFromAll),
        sortOrder:
          options.sortOrder !== undefined ? Math.trunc(options.sortOrder) : existing.sortOrder,
      }
      const hash = computeFolderHash(updated)

      const nextIndex = this.buildNextIndex(index, nowIso)
      nextIndex.folders[updated.id] = {
        folder: updated,
        hash,
        updatedAt: nowIso,
      }

      const commitRes = await this.transport.commitBatch({
        writes: [
          {
            relativePath: INDEX_FILE,
            bytes: encodeJsonBytes(nextIndex),
            contentType: 'application/json; charset=utf-8',
          },
        ],
        commitMessage: `KoriNote MCP #${nextIndex.revision}: update folder "${updated.name}"`,
        expectedBaseRefSha: headRefSha,
      })

      const nextFolders = Object.values(nextIndex.folders).map((p) => p.folder)
      return {
        folder: updated,
        path: formatFolderPath(updated.id, nextFolders),
        hash,
        indexRevision: nextIndex.revision,
        commitSha: commitRes.commitSha,
      }
    })
  }

  // ===========================================================================
  // 3. NATIVE TO-DO TOOLS
  // ===========================================================================

  private formatTodoItem(todo: TodoEntity, hash: string, todayStr: string): TodoListItem {
    const subtasks = decodeTodoSubTasks(todo.subtasksJson)
    return {
      id: todo.id,
      title: todo.title,
      note: todo.note,
      isCompleted: todo.isCompleted,
      isPinned: todo.isPinned,
      dueDate: todo.dueDate,
      urgency: classifyTodoUrgency(todo.dueDate, todo.isCompleted, todayStr),
      subtasks,
      completedSubtasks: subtasks.filter((s) => s.isCompleted).length,
      totalSubtasks: subtasks.length,
      sortOrder: todo.sortOrder,
      createdAt: todo.createdAt,
      updatedAt: todo.updatedAt,
      completedAt: todo.completedAt,
      hash,
    }
  }

  async listTodos(options?: {
    status?: 'all' | 'active' | 'completed'
    dueFilter?: 'all' | 'overdue' | 'today' | 'upcoming' | 'no_due_date'
    onlyPinned?: boolean
  }): Promise<{
    indexRevision: number
    total: number
    activeCount: number
    completedCount: number
    todos: TodoListItem[]
  }> {
    const { index } = await this.fetchRemoteIndex()
    const todayStr = getTodayDateString()
    const allItems = Object.values(index.todos).map((p) =>
      this.formatTodoItem(p.todo, p.hash, todayStr)
    )

    const activeCount = allItems.filter((t) => !t.isCompleted).length
    const completedCount = allItems.length - activeCount

    const status = options?.status ?? 'all'
    const dueFilter = options?.dueFilter ?? 'all'

    const filtered = allItems.filter((item) => {
      if (status === 'active' && item.isCompleted) return false
      if (status === 'completed' && !item.isCompleted) return false
      if (options?.onlyPinned && !item.isPinned) return false
      if (dueFilter === 'overdue' && item.urgency !== 'overdue') return false
      if (dueFilter === 'today' && item.urgency !== 'today') return false
      if (dueFilter === 'upcoming' && item.urgency !== 'upcoming') return false
      if (dueFilter === 'no_due_date' && item.dueDate !== null) return false
      return true
    })

    filtered.sort((a, b) => {
      if (a.isCompleted !== b.isCompleted) return a.isCompleted ? 1 : -1
      if (a.isPinned !== b.isPinned) return a.isPinned ? -1 : 1
      if (a.sortOrder !== b.sortOrder) return a.sortOrder - b.sortOrder
      return b.updatedAt.localeCompare(a.updatedAt)
    })

    return {
      indexRevision: index.revision,
      total: filtered.length,
      activeCount,
      completedCount,
      todos: filtered,
    }
  }

  async createTodo(options: {
    title: string
    note?: string
    dueDate?: string | null
    isPinned?: boolean
    subtasks?: Array<string | { id?: string; title: string; isCompleted?: boolean }>
  }): Promise<{
    todo: TodoListItem
    indexRevision: number
    commitSha?: string
  }> {
    this.assertPermission('safe-write', 'create_todo')

    const title = options.title.trim()
    if (!title) {
      throw new GuardrailError('VALIDATION_ERROR', 'Todo title cannot be empty.')
    }
    const dueDate = validateDueDate(options.dueDate)

    return this.withWriteLock(async () => {
      const { index, headRefSha } = await this.fetchRemoteIndex()
      const nowIso = new Date().toISOString()
      const todoId = randomUUID()

      const subTasks: TodoSubTask[] = (options.subtasks ?? [])
        .map((item) => {
          if (typeof item === 'string') {
            return { id: randomUUID(), title: item.trim(), isCompleted: false }
          }
          return {
            id: item.id?.trim() || randomUUID(),
            title: item.title.trim(),
            isCompleted: Boolean(item.isCompleted),
          }
        })
        .filter((s) => s.title.length > 0)

      const minSortOrder = Object.values(index.todos).reduce(
        (min, p) => Math.min(min, p.todo.sortOrder),
        0
      )

      const todo: TodoEntity = {
        id: todoId,
        title,
        note: options.note ?? '',
        isCompleted: false,
        isPinned: Boolean(options.isPinned),
        dueDate,
        subtasksJson: encodeTodoSubTasks(subTasks),
        sortOrder: minSortOrder - 1,
        createdAt: nowIso,
        updatedAt: nowIso,
        completedAt: null,
      }
      const hash = computeTodoHash(todo)

      const nextIndex = this.buildNextIndex(index, nowIso)
      nextIndex.todos[todoId] = {
        todo,
        hash,
        updatedAt: nowIso,
      }
      delete nextIndex.todoTombstones[todoId]

      const commitRes = await this.transport.commitBatch({
        writes: [
          {
            relativePath: INDEX_FILE,
            bytes: encodeJsonBytes(nextIndex),
            contentType: 'application/json; charset=utf-8',
          },
        ],
        commitMessage: `KoriNote MCP #${nextIndex.revision}: create todo "${title.slice(0, 40)}"`,
        expectedBaseRefSha: headRefSha,
      })

      return {
        todo: this.formatTodoItem(todo, hash, getTodayDateString()),
        indexRevision: nextIndex.revision,
        commitSha: commitRes.commitSha,
      }
    })
  }

  async updateTodo(options: {
    todoId: string
    expectedHash?: string
    title?: string
    note?: string
    dueDate?: string | null
    isPinned?: boolean
    isCompleted?: boolean
    subtasks?: Array<string | { id?: string; title: string; isCompleted?: boolean }>
  }): Promise<{
    todo: TodoListItem
    indexRevision: number
    commitSha?: string
  }> {
    this.assertPermission('safe-write', 'update_todo')

    return this.withWriteLock(async () => {
      const { index, headRefSha } = await this.fetchRemoteIndex()
      const existingPayload = index.todos[options.todoId]
      if (!existingPayload) {
        throw new GuardrailError('NOT_FOUND', `Todo "${options.todoId}" not found.`)
      }

      const existing = existingPayload.todo
      const currentHash = computeTodoHash(existing)
      if (options.expectedHash && options.expectedHash !== currentHash) {
        throw new GuardrailError(
          'CONFLICT',
          `Conflict detected for todo "${options.todoId}": expected hash ${options.expectedHash}, remote is ${currentHash}.`,
          { expectedHash: options.expectedHash, currentHash }
        )
      }

      const nextTitle = options.title !== undefined ? options.title.trim() : existing.title
      if (!nextTitle) {
        throw new GuardrailError('VALIDATION_ERROR', 'Todo title cannot be empty.')
      }

      const nextDueDate =
        options.dueDate !== undefined ? validateDueDate(options.dueDate) : existing.dueDate

      let nextSubtasksJson = existing.subtasksJson
      if (options.subtasks !== undefined) {
        const mapped: TodoSubTask[] = options.subtasks
          .map((item) => {
            if (typeof item === 'string') {
              return { id: randomUUID(), title: item.trim(), isCompleted: false }
            }
            return {
              id: item.id?.trim() || randomUUID(),
              title: item.title.trim(),
              isCompleted: Boolean(item.isCompleted),
            }
          })
          .filter((s) => s.title.length > 0)
        nextSubtasksJson = encodeTodoSubTasks(mapped)
      }

      const nowIso = new Date().toISOString()
      const nextCompleted =
        options.isCompleted !== undefined ? options.isCompleted : existing.isCompleted
      const nextCompletedAt =
        nextCompleted === existing.isCompleted
          ? existing.completedAt
          : nextCompleted
            ? nowIso
            : null

      const updated: TodoEntity = {
        ...existing,
        title: nextTitle,
        note: options.note !== undefined ? options.note : existing.note,
        dueDate: nextDueDate,
        isPinned: options.isPinned !== undefined ? options.isPinned : existing.isPinned,
        isCompleted: nextCompleted,
        completedAt: nextCompletedAt,
        subtasksJson: nextSubtasksJson,
        updatedAt: nowIso,
      }
      const hash = computeTodoHash(updated)

      const nextIndex = this.buildNextIndex(index, nowIso)
      nextIndex.todos[updated.id] = {
        todo: updated,
        hash,
        updatedAt: nowIso,
      }

      const commitRes = await this.transport.commitBatch({
        writes: [
          {
            relativePath: INDEX_FILE,
            bytes: encodeJsonBytes(nextIndex),
            contentType: 'application/json; charset=utf-8',
          },
        ],
        commitMessage: `KoriNote MCP #${nextIndex.revision}: update todo "${updated.title.slice(0, 40)}"`,
        expectedBaseRefSha: headRefSha,
      })

      return {
        todo: this.formatTodoItem(updated, hash, getTodayDateString()),
        indexRevision: nextIndex.revision,
        commitSha: commitRes.commitSha,
      }
    })
  }

  async toggleTodo(options: {
    todoId: string
    subtaskId?: string
    subtaskIndex?: number
    isCompleted?: boolean
    expectedHash?: string
  }): Promise<{
    todo: TodoListItem
    indexRevision: number
    commitSha?: string
  }> {
    this.assertPermission('safe-write', 'toggle_todo')

    return this.withWriteLock(async () => {
      const { index, headRefSha } = await this.fetchRemoteIndex()
      const existingPayload = index.todos[options.todoId]
      if (!existingPayload) {
        throw new GuardrailError('NOT_FOUND', `Todo "${options.todoId}" not found.`)
      }

      const existing = existingPayload.todo
      const currentHash = computeTodoHash(existing)
      if (options.expectedHash && options.expectedHash !== currentHash) {
        throw new GuardrailError(
          'CONFLICT',
          `Conflict detected for todo "${options.todoId}": expected hash ${options.expectedHash}, remote is ${currentHash}.`,
          { expectedHash: options.expectedHash, currentHash }
        )
      }

      const nowIso = new Date().toISOString()
      let updated: TodoEntity

      if (options.subtaskId !== undefined || options.subtaskIndex !== undefined) {
        const subTasks = decodeTodoSubTasks(existing.subtasksJson)
        let targetIdx = -1
        if (options.subtaskId !== undefined) {
          targetIdx = subTasks.findIndex((s) => s.id === options.subtaskId)
        } else if (
          options.subtaskIndex !== undefined &&
          options.subtaskIndex >= 0 &&
          options.subtaskIndex < subTasks.length
        ) {
          targetIdx = options.subtaskIndex
        }
        if (targetIdx === -1) {
          throw new GuardrailError(
            'NOT_FOUND',
            `Subtask not found in todo "${options.todoId}".`
          )
        }
        subTasks[targetIdx] = {
          ...subTasks[targetIdx],
          isCompleted:
            options.isCompleted !== undefined
              ? options.isCompleted
              : !subTasks[targetIdx].isCompleted,
        }
        updated = {
          ...existing,
          subtasksJson: encodeTodoSubTasks(subTasks),
          updatedAt: nowIso,
        }
      } else {
        const nextCompleted =
          options.isCompleted !== undefined ? options.isCompleted : !existing.isCompleted
        updated = {
          ...existing,
          isCompleted: nextCompleted,
          completedAt: nextCompleted ? nowIso : null,
          updatedAt: nowIso,
        }
      }

      const hash = computeTodoHash(updated)
      const nextIndex = this.buildNextIndex(index, nowIso)
      nextIndex.todos[updated.id] = {
        todo: updated,
        hash,
        updatedAt: nowIso,
      }

      const commitRes = await this.transport.commitBatch({
        writes: [
          {
            relativePath: INDEX_FILE,
            bytes: encodeJsonBytes(nextIndex),
            contentType: 'application/json; charset=utf-8',
          },
        ],
        commitMessage: `KoriNote MCP #${nextIndex.revision}: toggle todo "${updated.title.slice(0, 40)}"`,
        expectedBaseRefSha: headRefSha,
      })

      return {
        todo: this.formatTodoItem(updated, hash, getTodayDateString()),
        indexRevision: nextIndex.revision,
        commitSha: commitRes.commitSha,
      }
    })
  }

  async deleteTodo(options: {
    todoId: string
    expectedHash?: string
  }): Promise<{
    todoId: string
    title: string
    backupPath: string
    indexRevision: number
    commitSha?: string
  }> {
    this.assertPermission('full', 'delete_todo')

    return this.withWriteLock(async () => {
      const { index, headRefSha } = await this.fetchRemoteIndex()
      const existingPayload = index.todos[options.todoId]
      if (!existingPayload) {
        throw new GuardrailError('NOT_FOUND', `Todo "${options.todoId}" not found.`)
      }

      const existing = existingPayload.todo
      const currentHash = computeTodoHash(existing)
      if (options.expectedHash && options.expectedHash !== currentHash) {
        throw new GuardrailError(
          'CONFLICT',
          `Conflict detected for todo "${options.todoId}": expected hash ${options.expectedHash}, remote is ${currentHash}.`,
          { expectedHash: options.expectedHash, currentHash }
        )
      }

      const nowIso = new Date().toISOString()
      const backup = this.buildTodoBackupWrite(
        existing,
        currentHash,
        index.revision,
        'pre-delete-todo'
      )

      const nextIndex = this.buildNextIndex(index, nowIso)
      delete nextIndex.todos[existing.id]
      nextIndex.todoTombstones[existing.id] = nowIso

      const commitRes = await this.transport.commitBatch({
        writes: [
          backup.write,
          {
            relativePath: INDEX_FILE,
            bytes: encodeJsonBytes(nextIndex),
            contentType: 'application/json; charset=utf-8',
          },
        ],
        commitMessage: `KoriNote MCP #${nextIndex.revision}: delete todo "${existing.title.slice(0, 40)}"`,
        expectedBaseRefSha: headRefSha,
      })

      return {
        todoId: existing.id,
        title: existing.title,
        backupPath: backup.snapshot.relativePath,
        indexRevision: nextIndex.revision,
        commitSha: commitRes.commitSha,
      }
    })
  }

  // ===========================================================================
  // 4. BACKUPS & SYNC STATUS TOOLS
  // ===========================================================================

  async listNoteBackups(options?: {
    noteId?: string
    includeRecentCommits?: boolean
    limit?: number
  }): Promise<{
    total: number
    backups: BackupListItem[]
    recentCommits?: RemoteCommitSummary[]
  }> {
    const prefix = options?.noteId
      ? `${BACKUPS_DIR}/${options.noteId.trim()}`
      : BACKUPS_DIR
    const files = (await this.transport.listFiles(prefix))
      .filter((f) => f.endsWith('.json'))
      .filter((f) => (options?.noteId ? true : !f.startsWith(`${TODO_BACKUPS_DIR}/`)))

    // Sort newest first by filename timestamp (descending)
    files.sort((a, b) => {
      const aName = a.split('/').pop() ?? a
      const bName = b.split('/').pop() ?? b
      return bName.localeCompare(aName)
    })

    const limit = Math.max(1, Math.min(100, options?.limit ?? 20))
    const selected = files.slice(0, limit)
    const backups: BackupListItem[] = []

    for (const relPath of selected) {
      try {
        const raw = await this.transport.getBytes(relPath)
        if (!raw) continue
        const snap = decodeJsonBytes<BackupSnapshot>(raw)
        if (snap.kind === 'note' && snap.note) {
          backups.push({
            backupId: snap.backupId,
            kind: 'note',
            relativePath: relPath,
            entityId: snap.note.id,
            title: snap.note.title,
            reason: snap.reason,
            createdAt: snap.createdAt,
            entityHash: snap.noteHash ?? computeNoteHash(snap.note),
            indexRevision: snap.indexRevision,
          })
        }
      } catch {
        // skip unreadable backup file
      }
    }

    let recentCommits: RemoteCommitSummary[] | undefined
    if (options?.includeRecentCommits !== false && this.transport.listRecentCommits) {
      try {
        recentCommits = await this.transport.listRecentCommits(10)
      } catch {
        // non-fatal
      }
    }

    return {
      total: files.length,
      backups,
      recentCommits,
    }
  }

  async restoreNoteBackup(options: {
    backupPath: string
    expectedCurrentHash?: string
  }): Promise<{
    noteId: string
    title: string
    restoredFrom: string
    previousStateBackupPath?: string
    newHash: string
    indexRevision: number
    commitSha?: string
  }> {
    this.assertPermission('safe-write', 'restore_note_backup')

    const cleanPath = options.backupPath.replace(/\\/g, '/').replace(/^\/+/, '')
    if (!cleanPath.startsWith(`${BACKUPS_DIR}/`) || cleanPath.includes('..')) {
      throw new GuardrailError(
        'VALIDATION_ERROR',
        `Invalid backupPath "${options.backupPath}". Must be a path returned by list_note_backups under "${BACKUPS_DIR}/".`
      )
    }

    return this.withWriteLock(async () => {
      const rawSnap = await this.transport.getBytes(cleanPath)
      if (!rawSnap) {
        throw new GuardrailError('NOT_FOUND', `Backup snapshot "${cleanPath}" not found.`)
      }
      const snap = decodeJsonBytes<BackupSnapshot>(rawSnap)
      if (snap.kind !== 'note' || !snap.note) {
        throw new GuardrailError(
          'VALIDATION_ERROR',
          `Snapshot "${cleanPath}" is not a valid note backup.`
        )
      }

      const { index, headRefSha } = await this.fetchRemoteIndex()
      const currentPayload = await this.loadNotePayload(snap.note.id, index)
      const writes: StagedWrite[] = []
      let previousStateBackupPath: string | undefined

      if (currentPayload) {
        const currentHash = computeNoteHash(currentPayload.note)
        if (options.expectedCurrentHash && options.expectedCurrentHash !== currentHash) {
          throw new GuardrailError(
            'CONFLICT',
            `Current note hash (${currentHash}) differs from expectedCurrentHash (${options.expectedCurrentHash}).`,
            { expectedCurrentHash: options.expectedCurrentHash, currentHash }
          )
        }
        // Snapshot current state before restoring so restore itself is 100% reversible
        const preRestore = this.buildNoteBackupWrite(
          currentPayload.note,
          currentHash,
          currentPayload.mediaPaths,
          index.revision,
          'pre-backup-restore'
        )
        writes.push(preRestore.write)
        previousStateBackupPath = preRestore.snapshot.relativePath
      }

      const nowIso = new Date().toISOString()
      const validFolderId =
        snap.note.folderId && index.folders[snap.note.folderId] ? snap.note.folderId : null

      const restoredNote: NoteEntity = {
        ...snap.note,
        folderId: validFolderId,
        updatedAt: nowIso,
      }
      const newHash = computeNoteHash(restoredNote)
      const mediaPaths = extractBackupMediaRelativePaths(restoredNote)
      const nextPayload: SyncNotePayload = {
        note: restoredNote,
        hash: newHash,
        mediaPaths,
      }

      const nextIndex = this.buildNextIndex(index, nowIso)
      nextIndex.notes[restoredNote.id] = {
        hash: newHash,
        updatedAt: nowIso,
        isDeleted: restoredNote.isDeleted,
        mediaPaths,
      }
      delete nextIndex.noteTombstones[restoredNote.id]

      writes.push(
        {
          relativePath: `${NOTES_DIR}/${restoredNote.id}.json`,
          bytes: encodeJsonBytes(nextPayload),
          contentType: 'application/json; charset=utf-8',
        },
        {
          relativePath: INDEX_FILE,
          bytes: encodeJsonBytes(nextIndex),
          contentType: 'application/json; charset=utf-8',
        }
      )

      const commitRes = await this.transport.commitBatch({
        writes,
        commitMessage: `KoriNote MCP #${nextIndex.revision}: restore backup for "${restoredNote.title.slice(0, 40)}"`,
        expectedBaseRefSha: headRefSha,
      })

      await this.cache.putNote(nextPayload)

      return {
        noteId: restoredNote.id,
        title: restoredNote.title,
        restoredFrom: cleanPath,
        previousStateBackupPath,
        newHash,
        indexRevision: nextIndex.revision,
        commitSha: commitRes.commitSha,
      }
    })
  }

  async getSyncStatus(options?: { checkConnection?: boolean }): Promise<{
    provider: string
    target: string
    permissionLevel: PermissionLevel
    guardrails: {
      permanentDeleteDisabled: true
      autoBackupsDir: string
      maxShrinkPercent: number
      minShrinkCheckChars: number
      optimisticConcurrencyEnabled: true
    }
    connectionStatus?: string
    syncIndex: {
      exists: boolean
      schemaVersion: number
      revision: number
      updatedAt: string
      lastDeviceId: string
    }
    counts: {
      activeNotes: number
      trashedNotes: number
      folders: number
      activeTodos: number
      completedTodos: number
      mediaFiles: number
    }
    cache: CacheStats
    recentCommits?: RemoteCommitSummary[]
  }> {
    let connectionStatus: string | undefined
    if (options?.checkConnection !== false) {
      connectionStatus = await this.transport.testConnection()
    }

    const { index, exists } = await this.fetchRemoteIndex()
    const noteEntries = Object.values(index.notes)
    const trashedNotes = noteEntries.filter((n) => n.isDeleted).length
    const activeNotes = noteEntries.length - trashedNotes
    const todoEntries = Object.values(index.todos)
    const completedTodos = todoEntries.filter((t) => t.todo.isCompleted).length
    const activeTodos = todoEntries.length - completedTodos

    let recentCommits: RemoteCommitSummary[] | undefined
    if (this.transport.listRecentCommits) {
      try {
        recentCommits = await this.transport.listRecentCommits(5)
      } catch {
        // ignore
      }
    }

    return {
      provider: this.transport.provider,
      target: this.transport.displayTarget,
      permissionLevel: this.config.permissionLevel,
      guardrails: {
        permanentDeleteDisabled: true,
        autoBackupsDir: BACKUPS_DIR,
        maxShrinkPercent: Math.round(this.config.maxShrinkRatio * 100),
        minShrinkCheckChars: this.config.minShrinkCheckChars,
        optimisticConcurrencyEnabled: true,
      },
      connectionStatus,
      syncIndex: {
        exists,
        schemaVersion: index.schemaVersion,
        revision: index.revision,
        updatedAt: index.updatedAt,
        lastDeviceId: index.deviceId,
      },
      counts: {
        activeNotes,
        trashedNotes,
        folders: Object.keys(index.folders).length,
        activeTodos,
        completedTodos,
        mediaFiles: Object.keys(index.mediaManifest).length,
      },
      cache: this.cache.getStats(),
      recentCommits,
    }
  }
}

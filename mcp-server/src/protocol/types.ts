export type CloudSyncProvider = 'github' | 'webdav'

export type PermissionLevel = 'read-only' | 'safe-write' | 'full'

export type NoteType = 'PLAIN_TEXT' | 'MARKDOWN' | 'TODO' | 'Drawing' | 'RICH_TEXT'

export const DEFAULT_FOLDER_COLOR = 16 // 0x10L (Color.Unspecified marker in FolderEntity.kt)

export interface NoteEntity {
  id: string
  title: string
  content: string
  createdAt: string
  updatedAt: string
  isPinned: boolean
  isDeleted: boolean
  folderId: string | null
  noteType: NoteType
  isTemplate: boolean
}

export interface FolderEntity {
  id: string
  name: string
  createdAt: string
  colorValue: number
  isStarred: boolean
  sortOrder: number
  parentId: string | null
  excludeFromAll?: boolean
}

export interface TodoSubTask {
  id: string
  title: string
  isCompleted: boolean
}

export interface TodoEntity {
  id: string
  title: string
  note: string
  isCompleted: boolean
  isPinned: boolean
  dueDate: string | null
  subtasksJson: string
  sortOrder: number
  createdAt: string
  updatedAt: string
  completedAt: string | null
}

export interface SyncFolderPayload {
  folder: FolderEntity
  hash: string
  updatedAt: string
}

export interface SyncNoteIndexEntry {
  hash: string
  updatedAt: string
  isDeleted: boolean
  mediaPaths: string[]
}

export interface SyncNotePayload {
  note: NoteEntity
  hash: string
  mediaPaths: string[]
}

export interface SyncTodoPayload {
  todo: TodoEntity
  hash: string
  updatedAt: string
}

export interface SyncIndexPayload {
  schemaVersion: number
  revision: number
  updatedAt: string
  deviceId: string
  folders: Record<string, SyncFolderPayload>
  folderTombstones: Record<string, string>
  notes: Record<string, SyncNoteIndexEntry>
  noteTombstones: Record<string, string>
  mediaManifest: Record<string, number>
  todos: Record<string, SyncTodoPayload>
  todoTombstones: Record<string, string>
}

export interface BackupSnapshot {
  version: 1
  kind: 'note' | 'todo'
  backupId: string
  relativePath: string
  createdAt: string
  reason: string
  actor: string
  indexRevision: number
  note?: NoteEntity
  noteHash?: string
  mediaPaths?: string[]
  todo?: TodoEntity
  todoHash?: string
}

export function createEmptySyncIndex(deviceId = ''): SyncIndexPayload {
  return {
    schemaVersion: 1,
    revision: 0,
    updatedAt: '',
    deviceId,
    folders: {},
    folderTombstones: {},
    notes: {},
    noteTombstones: {},
    mediaManifest: {},
    todos: {},
    todoTombstones: {},
  }
}

export function normalizeSyncIndex(raw: Partial<SyncIndexPayload> | null | undefined): SyncIndexPayload {
  return {
    schemaVersion: typeof raw?.schemaVersion === 'number' ? raw.schemaVersion : 1,
    revision: typeof raw?.revision === 'number' ? raw.revision : 0,
    updatedAt: typeof raw?.updatedAt === 'string' ? raw.updatedAt : '',
    deviceId: typeof raw?.deviceId === 'string' ? raw.deviceId : '',
    folders: raw?.folders && typeof raw.folders === 'object' ? { ...raw.folders } : {},
    folderTombstones:
      raw?.folderTombstones && typeof raw.folderTombstones === 'object' ? { ...raw.folderTombstones } : {},
    notes: raw?.notes && typeof raw.notes === 'object' ? { ...raw.notes } : {},
    noteTombstones:
      raw?.noteTombstones && typeof raw.noteTombstones === 'object' ? { ...raw.noteTombstones } : {},
    mediaManifest:
      raw?.mediaManifest && typeof raw.mediaManifest === 'object' ? { ...raw.mediaManifest } : {},
    todos: raw?.todos && typeof raw.todos === 'object' ? { ...raw.todos } : {},
    todoTombstones:
      raw?.todoTombstones && typeof raw.todoTombstones === 'object' ? { ...raw.todoTombstones } : {},
  }
}

export function decodeTodoSubTasks(subtasksJson: string | undefined | null): TodoSubTask[] {
  if (!subtasksJson || subtasksJson.trim() === '' || subtasksJson.trim() === '[]') {
    return []
  }
  try {
    const parsed = JSON.parse(subtasksJson)
    if (!Array.isArray(parsed)) return []
    return parsed
      .filter((item): item is Record<string, unknown> => Boolean(item && typeof item === 'object'))
      .map((item) => ({
        id: typeof item.id === 'string' ? item.id : '',
        title: typeof item.title === 'string' ? item.title : '',
        isCompleted: Boolean(item.isCompleted),
      }))
  } catch {
    return []
  }
}

export function encodeTodoSubTasks(subTasks: TodoSubTask[]): string {
  if (subTasks.length === 0) return '[]'
  return JSON.stringify(
    subTasks.map((st) => ({
      id: st.id,
      title: st.title,
      isCompleted: Boolean(st.isCompleted),
    }))
  )
}

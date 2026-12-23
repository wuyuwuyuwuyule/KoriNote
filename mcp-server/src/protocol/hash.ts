import { createHash } from 'node:crypto'
import type { FolderEntity, NoteEntity, TodoEntity } from './types.js'

export function sha256Hex(input: string | Uint8Array): string {
  return createHash('sha256').update(input).digest('hex')
}

/**
 * Exact match to CloudSyncEngine.computeNoteHash() in Kotlin.
 */
export function computeNoteHash(note: NoteEntity): string {
  const canonical =
    `${note.id}\u0000` +
    `${note.title}\u0000` +
    `${note.content}\u0000` +
    `${note.createdAt}\u0000` +
    `${note.isPinned}\u0000` +
    `${note.isDeleted}\u0000` +
    `${note.folderId ?? ''}\u0000` +
    `${note.noteType}\u0000` +
    `${note.isTemplate}`
  return sha256Hex(Buffer.from(canonical, 'utf8'))
}

/**
 * Exact match to CloudSyncEngine.computeFolderHash() in Kotlin.
 * Only appends parentId when non-empty and excludeFromAll marker when true
 * to keep hash 100% backward-compatible for existing folders.
 */
export function computeFolderHash(folder: FolderEntity): string {
  let canonical =
    `${folder.id}\u0000` +
    `${folder.name}\u0000` +
    `${folder.createdAt}\u0000` +
    `${folder.colorValue}\u0000` +
    `${folder.isStarred}\u0000` +
    `${folder.sortOrder}`
  if (folder.parentId && folder.parentId.length > 0) {
    canonical += `\u0000${folder.parentId}`
  }
  if (folder.excludeFromAll) {
    canonical += `\u0000excludeFromAll:true`
  }
  return sha256Hex(Buffer.from(canonical, 'utf8'))
}

/**
 * Exact match to CloudSyncEngine.computeTodoHash() in Kotlin.
 */
export function computeTodoHash(todo: TodoEntity): string {
  const canonical =
    `${todo.id}\u0000` +
    `${todo.title}\u0000` +
    `${todo.note}\u0000` +
    `${todo.isCompleted}\u0000` +
    `${todo.isPinned}\u0000` +
    `${todo.dueDate ?? ''}\u0000` +
    `${todo.subtasksJson}\u0000` +
    `${todo.sortOrder}\u0000` +
    `${todo.createdAt}\u0000` +
    `${todo.completedAt ?? ''}`
  return sha256Hex(Buffer.from(canonical, 'utf8'))
}

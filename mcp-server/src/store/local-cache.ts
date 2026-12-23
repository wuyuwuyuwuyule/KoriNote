import fs from 'node:fs/promises'
import path from 'node:path'
import type { SyncNotePayload } from '../protocol/types.js'

export interface CacheStats {
  memoryEntries: number
  diskDir: string | null
  hits: number
  misses: number
}

/**
 * Local hash-verified incremental cache for downloaded KoriNote note payloads.
 * Cached notes are ONLY returned if their SHA-256 hash matches the latest
 * remote sync_index.json entry hash, guaranteeing zero stale reads.
 */
export class LocalIncrementalCache {
  private readonly memory = new Map<string, SyncNotePayload>()
  private readonly notesDir: string | null
  private hits = 0
  private misses = 0
  private dirReady = false

  constructor(cacheDir: string | null, scopeKey: string) {
    this.notesDir =
      cacheDir && cacheDir.trim().length > 0
        ? path.join(cacheDir, scopeKey, 'notes')
        : null
  }

  private safeFileName(noteId: string): string {
    return `${noteId.replace(/[^a-zA-Z0-9._-]/g, '_')}.json`
  }

  private async ensureDir(): Promise<void> {
    if (!this.notesDir || this.dirReady) return
    await fs.mkdir(this.notesDir, { recursive: true })
    this.dirReady = true
  }

  async getNote(noteId: string, expectedHash: string): Promise<SyncNotePayload | null> {
    const inMem = this.memory.get(noteId)
    if (inMem && inMem.hash === expectedHash) {
      this.hits++
      return inMem
    }

    if (this.notesDir) {
      try {
        const filePath = path.join(this.notesDir, this.safeFileName(noteId))
        const raw = await fs.readFile(filePath, 'utf8')
        const parsed = JSON.parse(raw) as SyncNotePayload
        if (parsed && parsed.note && parsed.hash === expectedHash) {
          this.memory.set(noteId, parsed)
          this.hits++
          return parsed
        }
      } catch {
        // cache miss or corrupt file -> refetch from remote
      }
    }

    this.misses++
    return null
  }

  async putNote(payload: SyncNotePayload): Promise<void> {
    this.memory.set(payload.note.id, payload)
    if (!this.notesDir) return
    try {
      await this.ensureDir()
      const filePath = path.join(this.notesDir, this.safeFileName(payload.note.id))
      const tempPath = `${filePath}.tmp`
      await fs.writeFile(tempPath, JSON.stringify(payload), 'utf8')
      await fs.rename(tempPath, filePath)
    } catch {
      // Cache write errors should never fail primary note operations
    }
  }

  async invalidateNote(noteId: string): Promise<void> {
    this.memory.delete(noteId)
    if (!this.notesDir) return
    try {
      await fs.unlink(path.join(this.notesDir, this.safeFileName(noteId)))
    } catch {
      // ignore if missing
    }
  }

  getStats(): CacheStats {
    return {
      memoryEntries: this.memory.size,
      diskDir: this.notesDir,
      hits: this.hits,
      misses: this.misses,
    }
  }
}

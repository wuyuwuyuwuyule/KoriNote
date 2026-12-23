import type { NoteEntity } from './types.js'

const APP_ASSETS_FILE_REGEX =
  /https?:\/\/appassets\.androidplatform\.net\/files\/([^"'\s<>)\]#?]+)/gi

const HTML_LOCAL_FILES_ATTR_REGEX =
  /\b(?:src|data-src|href)\s*=\s*["']\/files\/([^"'#?]+)["']/gi

const MARKDOWN_LOCAL_FILES_REGEX = /\]\(\/files\/([^)\s#?]+)/g

function percentDecodeUtf8(input: string): string {
  if (!input.includes('%')) return input
  const bytes: number[] = []
  let i = 0
  while (i < input.length) {
    const ch = input[i]
    if (ch === '%' && i + 2 < input.length) {
      const hex = input.slice(i + 1, i + 3)
      if (/^[0-9a-fA-F]{2}$/.test(hex)) {
        bytes.push(parseInt(hex, 16))
        i += 3
        continue
      }
    }
    const encoded = Buffer.from(ch, 'utf8')
    for (const b of encoded) {
      bytes.push(b)
    }
    i++
  }
  return Buffer.from(bytes).toString('utf8')
}

export function sanitizeBackupRelativePath(raw: string): string | null {
  const cleaned = percentDecodeUtf8(raw.replace(/&amp;/g, '&').trim())
    .replace(/\\/g, '/')
    .replace(/^\/+/, '')
  if (cleaned.length === 0) return null
  const segments = cleaned.split('/')
  if (segments.some((s) => s.length === 0 || s === '.' || s === '..')) return null
  return segments.join('/')
}

/**
 * Exact match to extractBackupMediaRelativePaths() in BackupData.kt.
 */
export function extractBackupMediaRelativePaths(
  notes: NoteEntity | NoteEntity[]
): string[] {
  const list = Array.isArray(notes) ? notes : [notes]
  const paths = new Set<string>()

  for (const note of list) {
    if (note.noteType === 'Drawing' && note.id.trim().length > 0) {
      const p = sanitizeBackupRelativePath(`${note.id}/ink.png`)
      if (p) paths.add(p)
    }
    const content = note.content
    if (!content || content.trim().length === 0) continue

    for (const regex of [
      APP_ASSETS_FILE_REGEX,
      HTML_LOCAL_FILES_ATTR_REGEX,
      MARKDOWN_LOCAL_FILES_REGEX,
    ]) {
      regex.lastIndex = 0
      let match: RegExpExecArray | null
      while ((match = regex.exec(content)) !== null) {
        const sanitized = sanitizeBackupRelativePath(match[1])
        if (sanitized) paths.add(sanitized)
      }
    }
  }

  return Array.from(paths)
}

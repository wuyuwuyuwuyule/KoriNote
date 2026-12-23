import { Marked, type Tokens } from 'marked'
import { parse as parseHtml, type HTMLElement as ParsedElement } from 'node-html-parser'
import TurndownService from 'turndown'
import { gfm } from 'turndown-plugin-gfm'
import { sanitizeBackupRelativePath } from '../protocol/media.js'
import type { NoteType } from '../protocol/types.js'

export interface ProtectedMediaItem {
  index: number
  placeholder: string
  type: 'image' | 'attachment'
  originalHtml: string
  src: string
  mediaPath: string | null
  alt?: string
  scale?: number
  name?: string
  size?: number
  mime?: string
}

export interface RichTextReadResult {
  markdown: string
  mediaItems: ProtectedMediaItem[]
}

function extractSingleMediaPathFromSrc(src: string): string | null {
  if (!src) return null
  const appAssetMatch = /^https?:\/\/appassets\.androidplatform\.net\/files\/([^#?]+)/i.exec(src)
  if (appAssetMatch) {
    return sanitizeBackupRelativePath(appAssetMatch[1])
  }
  const localFilesMatch = /^\/files\/([^#?]+)/i.exec(src)
  if (localFilesMatch) {
    return sanitizeBackupRelativePath(localFilesMatch[1])
  }
  return null
}

function escapeHtmlAttr(value: string): string {
  return value
    .replace(/&/g, '&amp;')
    .replace(/"/g, '&quot;')
    .replace(/</g, '&lt;')
    .replace(/>/g, '&gt;')
}

/**
 * Extracts all TipTap CustomImage (<img>) and FileAttachment (<div data-file-attachment>)
 * elements in deterministic document order and replaces them with protected placeholders.
 */
export function extractProtectedMediaFromHtml(html: string): {
  replacedHtml: string
  mediaItems: ProtectedMediaItem[]
} {
  if (!html || html.trim().length === 0) {
    return { replacedHtml: '', mediaItems: [] }
  }

  const root = parseHtml(html, {
    lowerCaseTagName: false,
    comment: false,
  })

  const mediaItems: ProtectedMediaItem[] = []
  let imageCounter = 0
  let attachmentCounter = 0

  const walk = (node: ParsedElement) => {
    const children = [...node.childNodes]
    for (const child of children) {
      if (child.nodeType !== 1) continue
      const el = child as ParsedElement
      const tag = el.tagName?.toLowerCase()

      if (tag === 'div' && el.hasAttribute('data-file-attachment')) {
        const idx = attachmentCounter++
        const placeholder = `[[kori-attachment:${idx}]]`
        const src = el.getAttribute('data-src') ?? ''
        const name = el.getAttribute('data-name') ?? '未命名文件'
        const size = Number(el.getAttribute('data-size')) || 0
        const mime = el.getAttribute('data-mime') ?? ''
        mediaItems.push({
          index: mediaItems.length,
          placeholder,
          type: 'attachment',
          originalHtml: el.outerHTML,
          src,
          mediaPath: extractSingleMediaPathFromSrc(src),
          name,
          size,
          mime,
        })
        el.replaceWith(`<p data-kori-placeholder="${placeholder}">${placeholder}</p>`)
        continue
      }

      if (tag === 'img') {
        const idx = imageCounter++
        const placeholder = `[[kori-image:${idx}]]`
        const src = el.getAttribute('src') ?? ''
        const alt = el.getAttribute('alt') ?? ''
        const scale = Number(el.getAttribute('data-scale')) || 100
        mediaItems.push({
          index: mediaItems.length,
          placeholder,
          type: 'image',
          originalHtml: el.outerHTML,
          src,
          mediaPath: extractSingleMediaPathFromSrc(src),
          alt,
          scale,
        })
        el.replaceWith(`<p data-kori-placeholder="${placeholder}">${placeholder}</p>`)
        continue
      }

      walk(el)
    }
  }

  walk(root)
  return {
    replacedHtml: root.toString(),
    mediaItems,
  }
}

function createTurndown(): TurndownService {
  const td = new TurndownService({
    headingStyle: 'atx',
    hr: '---',
    bulletListMarker: '-',
    codeBlockStyle: 'fenced',
    emDelimiter: '*',
    strongDelimiter: '**',
  })

  td.use(gfm)

  // Preserve protected placeholders verbatim without escaping brackets
  td.addRule('koriPlaceholder', {
    filter: (node) =>
      node.nodeName === 'P' &&
      Boolean((node as { getAttribute?: (k: string) => string | null }).getAttribute?.('data-kori-placeholder')),
    replacement: (_content, node) => {
      const placeholder =
        (node as { getAttribute?: (k: string) => string | null }).getAttribute?.('data-kori-placeholder') ?? ''
      return `\n\n${placeholder}\n\n`
    },
  })

  // Handle TipTap tables cleanly (TipTap uses <table><tbody><tr><th><p>...</p></th></tr>... without <thead>)
  td.addRule('tiptapTable', {
    filter: 'table',
    replacement: (_content, node) => {
      const htmlStr = (node as { innerHTML?: string }).innerHTML ?? ''
      const parsed = parseHtml(`<table>${htmlStr}</table>`)
      const rows = parsed.querySelectorAll('tr')
      if (rows.length === 0) return ''

      const matrix: string[][] = []
      for (const row of rows) {
        const cells = row.querySelectorAll('th, td')
        if (cells.length === 0) continue
        matrix.push(
          cells.map((cell) =>
            cell.text
              .replace(/\u00a0/g, ' ')
              .replace(/\s+/g, ' ')
              .trim()
              .replace(/\|/g, '\\|')
          )
        )
      }
      if (matrix.length === 0) return ''
      const colCount = Math.max(...matrix.map((r) => r.length))
      const padRow = (r: string[]) => {
        const padded = [...r]
        while (padded.length < colCount) padded.push('')
        return `| ${padded.join(' | ')} |`
      }
      const header = padRow(matrix[0])
      const sep = `| ${Array.from({ length: colCount }, () => '---').join(' | ')} |`
      const body = matrix.slice(1).map(padRow)
      return `\n\n${[header, sep, ...body].join('\n')}\n\n`
    },
  })

  // TipTap TaskList (<ul data-type="taskList">) & TaskItem (<li data-type="taskItem" data-checked="true|false">)
  td.addRule('tiptapTaskItem', {
    filter: (node) =>
      node.nodeName === 'LI' &&
      (node as { getAttribute?: (k: string) => string | null }).getAttribute?.('data-type') === 'taskItem',
    replacement: (content, node) => {
      const checkedAttr = (node as { getAttribute?: (k: string) => string | null }).getAttribute?.('data-checked')
      const checked = checkedAttr === 'true'
      const cleaned = content
        .replace(/^\n+/, '')
        .replace(/\n+$/, '')
        .replace(/\n/gm, '\n    ')
      return `- [${checked ? 'x' : ' '}] ${cleaned}\n`
    },
  })

  // Preserve underline as inline HTML <u>...</u> since Markdown has no native underline
  td.addRule('underline', {
    filter: ['u'],
    replacement: (content) => (content ? `<u>${content}</u>` : ''),
  })

  // Preserve highlight <mark> tags
  td.addRule('highlight', {
    filter: ['mark'],
    replacement: (content, node) => {
      if (!content) return ''
      const color = (node as { getAttribute?: (k: string) => string | null }).getAttribute?.('data-color')
      return color
        ? `<mark data-color="${escapeHtmlAttr(color)}">${content}</mark>`
        : `<mark>${content}</mark>`
    },
  })

  return td
}

export function richHtmlToMarkdown(html: string): RichTextReadResult {
  if (!html || html.trim().length === 0) {
    return { markdown: '', mediaItems: [] }
  }
  const { replacedHtml, mediaItems } = extractProtectedMediaFromHtml(html)
  const td = createTurndown()
  const markdown = td
    .turndown(replacedHtml)
    .replace(/\n{3,}/g, '\n\n')
    .trim()
  return { markdown, mediaItems }
}

/**
 * Sanitizes raw inline HTML tags allowed inside TipTap while stripping dangerous tags/attributes.
 */
function sanitizeInlineHtml(raw: string): string {
  // Strip <script> and <iframe> blocks as well as standalone opening/closing dangerous tags
  return raw
    .replace(/<script\b[^>]*>[\s\S]*?<\/script>/gi, '')
    .replace(/<\/?script\b[^>]*>/gi, '')
    .replace(/<iframe\b[^>]*>[\s\S]*?<\/iframe>/gi, '')
    .replace(/<\/?iframe\b[^>]*>/gi, '')
    .replace(/\son[a-z]+\s*=\s*(?:"[^"]*"|'[^']*'|[^\s>]+)/gi, '')
    .replace(/javascript:/gi, '')
}

function createTipTapMarked(): Marked {
  const marked = new Marked({
    gfm: true,
    breaks: false,
  })

  marked.use({
    renderer: {
      heading({ tokens, depth }: Tokens.Heading): string {
        // KoriNote TipTap StarterKit configures heading levels: [1, 2, 3]
        const clampedDepth = Math.min(3, Math.max(1, depth))
        const body = this.parser.parseInline(tokens)
        return `<h${clampedDepth}>${body}</h${clampedDepth}>\n`
      },

      list(token: Tokens.List): string {
        const isTaskList =
          !token.ordered &&
          token.items.length > 0 &&
          token.items.every((item) => item.task)

        if (isTaskList) {
          const itemsHtml = token.items
            .map((item) => {
              const checked = item.checked ? 'true' : 'false'
              const inner = renderListItemInner(this.parser, item)
              return `<li data-type="taskItem" data-checked="${checked}">${inner}</li>`
            })
            .join('')
          return `<ul data-type="taskList">${itemsHtml}</ul>\n`
        }

        const tag = token.ordered ? 'ol' : 'ul'
        const startAttr =
          token.ordered && token.start !== 1 && token.start !== ''
            ? ` start="${token.start}"`
            : ''
        const itemsHtml = token.items
          .map((item) => {
            if (item.task) {
              const checked = item.checked ? 'true' : 'false'
              const inner = renderListItemInner(this.parser, item)
              return `<li data-type="taskItem" data-checked="${checked}">${inner}</li>`
            }
            const inner = renderListItemInner(this.parser, item)
            return `<li>${inner}</li>`
          })
          .join('')
        return `<${tag}${startAttr}>${itemsHtml}</${tag}>\n`
      },

      table(token: Tokens.Table): string {
        const headerCells = token.header
          .map((cell) => {
            const alignAttr = cell.align ? ` style="text-align: ${cell.align}"` : ''
            const content = this.parser.parseInline(cell.tokens)
            return `<th${alignAttr}><p>${content}</p></th>`
          })
          .join('')
        const headerRow = `<tr>${headerCells}</tr>`

        const bodyRows = token.rows
          .map((row) => {
            const cells = row
              .map((cell) => {
                const alignAttr = cell.align ? ` style="text-align: ${cell.align}"` : ''
                const content = this.parser.parseInline(cell.tokens)
                return `<td${alignAttr}><p>${content}</p></td>`
              })
              .join('')
            return `<tr>${cells}</tr>`
          })
          .join('')

        return `<table><tbody>${headerRow}${bodyRows}</tbody></table>\n`
      },

      link({ href, title, tokens }: Tokens.Link): string {
        const safeHref = /^\s*javascript:/i.test(href) ? '#' : href
        const text = this.parser.parseInline(tokens)
        const titleAttr = title ? ` title="${escapeHtmlAttr(title)}"` : ''
        return `<a target="_blank" rel="noopener noreferrer nofollow" href="${escapeHtmlAttr(safeHref)}"${titleAttr}>${text}</a>`
      },

      image({ href, title, text }: Tokens.Image): string {
        const safeHref = /^\s*javascript:/i.test(href) ? '' : href
        const altAttr = escapeHtmlAttr(text || title || '')
        return `<img src="${escapeHtmlAttr(safeHref)}" alt="${altAttr}" data-scale="100">`
      },

      del({ tokens }: Tokens.Del): string {
        return `<s>${this.parser.parseInline(tokens)}</s>`
      },

      html({ text }: Tokens.HTML | Tokens.Tag): string {
        return sanitizeInlineHtml(text)
      },
    },
  })

  return marked
}

function renderListItemInner(
  parser: { parse: (tokens: Tokens.Generic[]) => string; parseInline: (tokens: Tokens.Generic[]) => string },
  item: Tokens.ListItem
): string {
  // Strip leading checkbox token if marked inserted one
  const filteredTokens = item.tokens.filter((t) => t.type !== 'checkbox')
  if (filteredTokens.length === 0) return '<p></p>'

  // If all tokens are inline / text without block wrappers, wrap in <p>
  const rendered = parser.parse(filteredTokens as Tokens.Generic[]).trim()
  if (
    rendered.startsWith('<p>') ||
    rendered.startsWith('<ul') ||
    rendered.startsWith('<ol') ||
    rendered.startsWith('<blockquote') ||
    rendered.startsWith('<pre')
  ) {
    return rendered
  }
  return `<p>${rendered}</p>`
}

const PLACEHOLDER_REGEX = /\[\[kori-(?:image|attachment):\d+\]\]/g

export function findPlaceholdersInText(text: string): string[] {
  const found: string[] = []
  PLACEHOLDER_REGEX.lastIndex = 0
  let match: RegExpExecArray | null
  while ((match = PLACEHOLDER_REGEX.exec(text)) !== null) {
    found.push(match[0])
  }
  return found
}

/**
 * Converts Markdown to KoriNote TipTap-compatible HTML, restoring any protected
 * `[[kori-image:N]]` / `[[kori-attachment:N]]` placeholders back to their exact original HTML.
 */
export function markdownToTipTapHtml(
  markdown: string,
  existingMediaItems: ProtectedMediaItem[] = []
): string {
  if (!markdown || markdown.trim().length === 0) {
    return '<p></p>'
  }

  const mediaByPlaceholder = new Map(
    existingMediaItems.map((item) => [item.placeholder, item])
  )

  const sentinelToHtml = new Map<string, string>()
  let sentinelCounter = 0

  const preProcessed = markdown.replace(PLACEHOLDER_REGEX, (placeholder) => {
    const item = mediaByPlaceholder.get(placeholder)
    if (!item) {
      return placeholder
    }
    const sentinel = `KORIMEDIASENTINEL${sentinelCounter++}END`
    sentinelToHtml.set(sentinel, item.originalHtml)
    return `\n\n${sentinel}\n\n`
  })

  const marked = createTipTapMarked()
  let html = sanitizeInlineHtml(String(marked.parse(preProcessed))).trim()

  for (const [sentinel, originalHtml] of sentinelToHtml.entries()) {
    // Unwrap <p>SENTINEL</p> so block nodes (<img>, <div data-file-attachment>) remain block-level
    const wrappedRegex = new RegExp(`<p>\\s*${sentinel}\\s*</p>`, 'g')
    html = html.replace(wrappedRegex, originalHtml)
    html = html.replaceAll(sentinel, originalHtml)
  }

  return html.replace(/\n{2,}/g, '\n').trim()
}

/**
 * Converts plain text lines into TipTap paragraph HTML.
 */
export function plainTextToTipTapHtml(text: string): string {
  if (!text || text.trim().length === 0) return '<p></p>'
  return text
    .replace(/\r\n/g, '\n')
    .split('\n')
    .map((line) => {
      const escaped = line
        .replace(/&/g, '&amp;')
        .replace(/</g, '&lt;')
        .replace(/>/g, '&gt;')
      return `<p>${escaped}</p>`
    })
    .join('')
}

/**
 * Extracts normalized plain text from a note's content for shrink-ratio checks,
 * search matching, and preview snippets.
 */
export function extractPlainText(content: string, noteType: NoteType): string {
  if (!content || content.trim().length === 0) return ''

  if (noteType === 'RICH_TEXT') {
    const root = parseHtml(content)
    // Remove file attachment badge/size boilerplate so plain text reflects real user text
    for (const att of root.querySelectorAll('div[data-file-attachment]')) {
      att.remove()
    }
    return root.text
      .replace(/\u00a0/g, ' ')
      .replace(/[ \t]+/g, ' ')
      .replace(/\n{3,}/g, '\n\n')
      .trim()
  }

  // Strip basic markdown markers for MARKDOWN / PLAIN_TEXT / TODO
  return content
    .replace(/\[\[kori-(?:image|attachment):\d+\]\]/g, '')
    .replace(/!\[[^\]]*\]\([^)]*\)/g, '')
    .replace(/\[([^\]]+)\]\([^)]*\)/g, '$1')
    .replace(/^#{1,6}\s+/gm, '')
    .replace(/[*_~`>]/g, '')
    .replace(/[ \t]+/g, ' ')
    .replace(/\n{3,}/g, '\n\n')
    .trim()
}

export function buildPreviewSnippet(
  content: string,
  noteType: NoteType,
  maxLength = 160
): string {
  if (noteType === 'Drawing') return '[手绘笔记]'
  const plain = extractPlainText(content, noteType).replace(/\s+/g, ' ').trim()
  if (plain.length <= maxLength) return plain
  return `${plain.slice(0, maxLength - 1)}…`
}

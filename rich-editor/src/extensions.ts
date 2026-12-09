import { Extension, Node, mergeAttributes } from '@tiptap/core'
import Image from '@tiptap/extension-image'
import HorizontalRule from '@tiptap/extension-horizontal-rule'
import { NodeSelection, Plugin, PluginKey } from '@tiptap/pm/state'

export type ImageScale = 50 | 75 | 100 | 125
export const IMAGE_SCALES: ImageScale[] = [50, 75, 100, 125]

export interface AttachmentItem {
  src: string
  name: string
  size: number
  mime?: string
}

export function formatFileSize(bytes: number): string {
  if (!Number.isFinite(bytes) || bytes <= 0) return '未知大小'
  if (bytes < 1024) return `${Math.round(bytes)} B`
  if (bytes < 1024 * 1024) return `${(bytes / 1024).toFixed(1)} KB`
  if (bytes < 1024 * 1024 * 1024) return `${(bytes / (1024 * 1024)).toFixed(2)} MB`
  return `${(bytes / (1024 * 1024 * 1024)).toFixed(2)} GB`
}

interface FileVisualMeta {
  badge: string
  bg: string
  fg: string
}

export function getFileVisualMeta(name: string, mime = ''): FileVisualMeta {
  const ext = (name.includes('.') ? name.split('.').pop() || '' : '').toLowerCase()
  const lowerMime = mime.toLowerCase()
  if (ext === 'pdf' || lowerMime.includes('pdf')) {
    return { badge: 'PDF', bg: '#fee2e2', fg: '#dc2626' }
  }
  if (['doc', 'docx', 'rtf', 'odt', 'wps'].includes(ext) || lowerMime.includes('word')) {
    return { badge: 'DOC', bg: '#dbeafe', fg: '#2563eb' }
  }
  if (['xls', 'xlsx', 'csv', 'ods', 'et'].includes(ext) || lowerMime.includes('spreadsheet') || lowerMime.includes('excel')) {
    return { badge: 'XLS', bg: '#dcfce7', fg: '#16a34a' }
  }
  if (['ppt', 'pptx', 'odp', 'dps'].includes(ext) || lowerMime.includes('presentation') || lowerMime.includes('powerpoint')) {
    return { badge: 'PPT', bg: '#ffedd5', fg: '#ea580c' }
  }
  if (['zip', 'rar', '7z', 'tar', 'gz', 'bz2'].includes(ext) || lowerMime.includes('zip') || lowerMime.includes('archive')) {
    return { badge: 'ZIP', bg: '#fef3c7', fg: '#d97706' }
  }
  if (['mp3', 'wav', 'flac', 'aac', 'm4a', 'ogg'].includes(ext) || lowerMime.startsWith('audio/')) {
    return { badge: 'AUD', bg: '#f3e8ff', fg: '#9333ea' }
  }
  if (['mp4', 'mov', 'mkv', 'avi', 'webm'].includes(ext) || lowerMime.startsWith('video/')) {
    return { badge: 'VID', bg: '#fae8ff', fg: '#c026d3' }
  }
  if (['png', 'jpg', 'jpeg', 'gif', 'webp', 'svg', 'bmp'].includes(ext) || lowerMime.startsWith('image/')) {
    return { badge: 'IMG', bg: '#e0f2fe', fg: '#0284c7' }
  }
  if (['txt', 'md', 'markdown', 'json', 'xml', 'html', 'css', 'js', 'ts', 'kt', 'py', 'java', 'log'].includes(ext) || lowerMime.startsWith('text/')) {
    return { badge: (ext || 'TXT').slice(0, 3).toUpperCase(), bg: '#ccfbf1', fg: '#0d9488' }
  }
  if (['apk'].includes(ext)) {
    return { badge: 'APK', bg: '#ecfccb', fg: '#65a30d' }
  }
  return {
    badge: (ext ? ext.slice(0, 3) : 'FILE').toUpperCase(),
    bg: '#e5e7eb',
    fg: '#4b5563',
  }
}

function parseScale(raw: unknown): ImageScale {
  const n = Number(raw)
  if (n === 50 || n === 75 || n === 100 || n === 125) return n
  return 100
}

/**
 * Ensures there is always an editable empty paragraph at the bottom of the document
 * whenever the last block is a divider, table, image, code block, etc.
 */
export const TrailingNode = Extension.create({
  name: 'trailingNode',

  addProseMirrorPlugins() {
    const key = new PluginKey('trailingNode')
    return [
      new Plugin({
        key,
        appendTransaction(transactions, _oldState, newState) {
          const docChanged = transactions.some((tr) => tr.docChanged)
          const lastNode = newState.doc.lastChild
          if (!lastNode) return null
          const needsTrailing = lastNode.type.name !== 'paragraph'
          if (!needsTrailing) return null
          // Also run on initial state if needed
          if (!docChanged && newState.doc.childCount === 0) return null

          const paragraphType = newState.schema.nodes.paragraph
          if (!paragraphType) return null
          const tr = newState.tr.insert(newState.doc.content.size, paragraphType.create())
          tr.setMeta('addToHistory', false)
          return tr
        },
      }),
    ]
  },
})

/**
 * HorizontalRule with a generous invisible touch hit-area on mobile,
 * visible selection outline, and instant tap-to-select (so keyboard Backspace deletes it).
 */
export const CustomHorizontalRule = HorizontalRule.extend({
  draggable: false,

  addNodeView() {
    return ({ editor, getPos }) => {
      const wrapper = document.createElement('div')
      wrapper.className = 'hr-node'
      wrapper.contentEditable = 'false'
      wrapper.setAttribute('draggable', 'false')

      const line = document.createElement('hr')
      wrapper.appendChild(line)

      wrapper.addEventListener('click', (e) => {
        if (!editor.isEditable) return
        e.preventDefault()
        e.stopPropagation()
        const pos = typeof getPos === 'function' ? getPos() : null
        if (typeof pos !== 'number') return
        const tr = editor.state.tr.setSelection(NodeSelection.create(editor.state.doc, pos))
        editor.view.dispatch(tr)
        ;(editor.view.dom as HTMLElement).focus({ preventScroll: true })
      })

      return {
        dom: wrapper,
        selectNode() {
          wrapper.classList.add('ProseMirror-selectednode')
        },
        deselectNode() {
          wrapper.classList.remove('ProseMirror-selectednode')
        },
        stopEvent(event) {
          return event.type === 'mousedown' || event.type === 'dragstart'
        },
      }
    }
  },
})

/**
 * Image node with:
 * - 4 aspect-ratio-preserving scale presets (50%, 75%, 100% original, 125% max)
 * - No accidental browser drag / horizontal swipe magnifier
 * - Tap-to-select cleanly synced with ProseMirror NodeSelection
 */
export const CustomImage = Image.extend({
  draggable: false,

  addAttributes() {
    return {
      ...this.parent?.(),
      scale: {
        default: 100,
        parseHTML: (element) => parseScale(element.getAttribute('data-scale')),
        renderHTML: (attributes) => ({
          'data-scale': String(parseScale(attributes.scale)),
        }),
      },
    }
  },

  addNodeView() {
    return ({ node, editor, getPos }) => {
      let currentNode = node
      let lastAppliedScale: ImageScale = parseScale(node.attrs.scale)
      let animateTimer: number | null = null

      const figure = document.createElement('figure')
      figure.className = 'img-node'
      figure.contentEditable = 'false'
      figure.setAttribute('draggable', 'false')

      const img = document.createElement('img')
      img.setAttribute('draggable', 'false')
      img.decoding = 'async'
      figure.appendChild(img)

      const applySize = (animate = false) => {
        const scale = parseScale(currentNode.attrs.scale)
        figure.setAttribute('data-scale', String(scale))
        img.setAttribute('data-scale', String(scale))

        if (animate) {
          img.classList.add('img-scale-animating')
          if (animateTimer !== null) window.clearTimeout(animateTimer)
          animateTimer = window.setTimeout(() => {
            img.classList.remove('img-scale-animating')
            animateTimer = null
          }, 200)
        } else {
          img.classList.remove('img-scale-animating')
        }

        const containerWidth = editor.view.dom.clientWidth || window.innerWidth - 36
        const maxStandardWidth = containerWidth * 0.8

        if (img.naturalWidth > 0 && img.naturalWidth < maxStandardWidth) {
          const targetPx = Math.min(
            containerWidth,
            Math.round(img.naturalWidth * (scale / 100))
          )
          img.style.width = `${targetPx}px`
        } else {
          // Let CSS [data-scale="50"|"75"|"100"|"125"] govern exact width from frame 0 without jump
          img.style.removeProperty('width')
        }
      }

      const syncAttrs = (allowAnimate = false) => {
        const nextScale = parseScale(currentNode.attrs.scale)
        const scaleChanged = nextScale !== lastAppliedScale
        lastAppliedScale = nextScale

        // Apply data-scale BEFORE setting src so frame 0 renders at target percentage width
        applySize(allowAnimate && scaleChanged)

        const src = currentNode.attrs.src || ''
        if (img.getAttribute('src') !== src) {
          img.setAttribute('src', src)
        }
        img.setAttribute('alt', currentNode.attrs.alt || '')
      }

      img.addEventListener('load', () => applySize(false))
      img.addEventListener('dragstart', (e) => e.preventDefault())

      // Distinguish a clean tap from a vertical/horizontal swipe so swiping on an image
      // scrolls normally without triggering Android's text magnifier or unwanted selection.
      let startX = 0
      let startY = 0
      let moved = false

      figure.addEventListener(
        'touchstart',
        (e) => {
          const t = e.touches[0]
          if (!t) return
          startX = t.clientX
          startY = t.clientY
          moved = false
        },
        { passive: true }
      )

      figure.addEventListener(
        'touchmove',
        (e) => {
          const t = e.touches[0]
          if (!t) return
          if (Math.abs(t.clientX - startX) > 8 || Math.abs(t.clientY - startY) > 8) {
            moved = true
          }
        },
        { passive: true }
      )

      figure.addEventListener('click', (e) => {
        if (moved) return
        e.preventDefault()
        e.stopPropagation()

        if (!editor.isEditable) {
          const src = currentNode.attrs.src || ''
          if (src) {
            window.dispatchEvent(new CustomEvent('kori:image-preview', { detail: { src } }))
          }
          return
        }

        const pos = typeof getPos === 'function' ? getPos() : null
        if (typeof pos !== 'number') return
        const tr = editor.state.tr.setSelection(NodeSelection.create(editor.state.doc, pos))
        editor.view.dispatch(tr)
      })

      syncAttrs(false)

      return {
        dom: figure,
        update(updatedNode) {
          if (updatedNode.type.name !== currentNode.type.name) return false
          currentNode = updatedNode
          syncAttrs(true)
          return true
        },
        selectNode() {
          figure.classList.add('ProseMirror-selectednode')
        },
        deselectNode() {
          figure.classList.remove('ProseMirror-selectednode')
        },
        stopEvent(event) {
          // Stop drag and mouse/touch-selection events inside the image wrapper so mobile
          // browsers never spawn the text cursor magnifier over the image.
          return (
            event.type === 'dragstart' ||
            event.type === 'mousedown' ||
            event.type === 'selectstart'
          )
        },
      }
    }
  },
})

/**
 * Custom TipTap block node for file attachments (PDF, Office docs, archives, etc.),
 * rendered as a Xiaomi-style rounded card with file-type colored icon, bold name, and size.
 */
export const FileAttachment = Node.create({
  name: 'fileAttachment',
  group: 'block',
  atom: true,
  draggable: false,
  selectable: true,

  addAttributes() {
    return {
      src: {
        default: '',
        parseHTML: (el) => el.getAttribute('data-src') || '',
        renderHTML: (attrs) => ({ 'data-src': attrs.src || '' }),
      },
      name: {
        default: '未命名文件',
        parseHTML: (el) => el.getAttribute('data-name') || '未命名文件',
        renderHTML: (attrs) => ({ 'data-name': attrs.name || '未命名文件' }),
      },
      size: {
        default: 0,
        parseHTML: (el) => Number(el.getAttribute('data-size')) || 0,
        renderHTML: (attrs) => ({ 'data-size': String(Number(attrs.size) || 0) }),
      },
      mime: {
        default: '',
        parseHTML: (el) => el.getAttribute('data-mime') || '',
        renderHTML: (attrs) => ({ 'data-mime': attrs.mime || '' }),
      },
    }
  },

  parseHTML() {
    return [{ tag: 'div[data-file-attachment]' }]
  },

  renderHTML({ HTMLAttributes }) {
    const name = String(HTMLAttributes['data-name'] || '未命名文件')
    const size = Number(HTMLAttributes['data-size']) || 0
    const mime = String(HTMLAttributes['data-mime'] || '')
    const visual = getFileVisualMeta(name, mime)
    return [
      'div',
      mergeAttributes(HTMLAttributes, {
        'data-file-attachment': 'true',
        class: 'file-attachment-card',
      }),
      [
        'div',
        {
          class: 'file-attachment-badge',
          style: `background:${visual.bg};color:${visual.fg};`,
        },
        visual.badge,
      ],
      [
        'div',
        { class: 'file-attachment-meta' },
        ['div', { class: 'file-attachment-name' }, name],
        ['div', { class: 'file-attachment-size' }, formatFileSize(size)],
      ],
    ]
  },

  addNodeView() {
    return ({ node, editor, getPos }) => {
      let currentNode = node

      const card = document.createElement('div')
      card.className = 'file-attachment-card'
      card.contentEditable = 'false'
      card.setAttribute('draggable', 'false')
      card.setAttribute('data-file-attachment', 'true')

      const badge = document.createElement('div')
      badge.className = 'file-attachment-badge'

      const meta = document.createElement('div')
      meta.className = 'file-attachment-meta'

      const nameEl = document.createElement('div')
      nameEl.className = 'file-attachment-name'

      const sizeEl = document.createElement('div')
      sizeEl.className = 'file-attachment-size'

      meta.appendChild(nameEl)
      meta.appendChild(sizeEl)
      card.appendChild(badge)
      card.appendChild(meta)

      const sync = () => {
        const src = String(currentNode.attrs.src || '')
        const name = String(currentNode.attrs.name || '未命名文件')
        const size = Number(currentNode.attrs.size) || 0
        const mime = String(currentNode.attrs.mime || '')
        const visual = getFileVisualMeta(name, mime)

        card.setAttribute('data-src', src)
        card.setAttribute('data-name', name)
        card.setAttribute('data-size', String(size))
        card.setAttribute('data-mime', mime)

        badge.style.background = visual.bg
        badge.style.color = visual.fg
        badge.innerHTML = `<svg class="file-attachment-svg" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"><path d="M14 2H6a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V8z"/><polyline points="14 2 14 8 20 8"/></svg><span class="file-attachment-ext">${visual.badge}</span>`

        nameEl.textContent = name
        sizeEl.textContent = formatFileSize(size)
      }

      let startX = 0
      let startY = 0
      let moved = false
      let longPressed = false
      let longPressTimer: number | null = null
      let isSelected = false

      const selectThisNode = () => {
        if (!editor.isEditable) return
        const pos = typeof getPos === 'function' ? getPos() : null
        if (typeof pos !== 'number') return
        const tr = editor.state.tr.setSelection(NodeSelection.create(editor.state.doc, pos))
        editor.view.dispatch(tr)
        window.dispatchEvent(new CustomEvent('kori:attachment-selected'))
      }

      card.addEventListener(
        'touchstart',
        (e) => {
          const t = e.touches[0]
          if (!t) return
          startX = t.clientX
          startY = t.clientY
          moved = false
          longPressed = false
          if (longPressTimer !== null) window.clearTimeout(longPressTimer)
          if (editor.isEditable) {
            longPressTimer = window.setTimeout(() => {
              longPressTimer = null
              if (!moved) {
                longPressed = true
                selectThisNode()
              }
            }, 420)
          }
        },
        { passive: true }
      )

      card.addEventListener(
        'touchmove',
        (e) => {
          const t = e.touches[0]
          if (!t) return
          if (Math.abs(t.clientX - startX) > 8 || Math.abs(t.clientY - startY) > 8) {
            moved = true
            if (longPressTimer !== null) {
              window.clearTimeout(longPressTimer)
              longPressTimer = null
            }
          }
        },
        { passive: true }
      )

      card.addEventListener(
        'touchend',
        () => {
          if (longPressTimer !== null) {
            window.clearTimeout(longPressTimer)
            longPressTimer = null
          }
        },
        { passive: true }
      )

      card.addEventListener('click', (e) => {
        if (moved || longPressed) {
          longPressed = false
          return
        }
        e.preventDefault()
        e.stopPropagation()

        const detail = {
          src: String(currentNode.attrs.src || ''),
          name: String(currentNode.attrs.name || '未命名文件'),
          size: Number(currentNode.attrs.size) || 0,
          mime: String(currentNode.attrs.mime || ''),
        }

        // Open directly when browsing/read-only, or when tapping an already-selected card
        if (!editor.isEditable || !editor.isFocused || isSelected) {
          window.dispatchEvent(new CustomEvent('kori:attachment-open', { detail }))
          return
        }

        selectThisNode()
      })

      sync()

      return {
        dom: card,
        update(updatedNode) {
          if (updatedNode.type.name !== currentNode.type.name) return false
          currentNode = updatedNode
          sync()
          return true
        },
        selectNode() {
          isSelected = true
          card.classList.add('ProseMirror-selectednode')
        },
        deselectNode() {
          isSelected = false
          card.classList.remove('ProseMirror-selectednode')
        },
        stopEvent(event) {
          return (
            event.type === 'dragstart' ||
            event.type === 'mousedown' ||
            event.type === 'selectstart'
          )
        },
      }
    }
  },
})

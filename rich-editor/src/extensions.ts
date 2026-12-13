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
 * - Clean tap-to-select in edit mode WITHOUT opening the soft keyboard
 * - Long-press drag-and-reorder across document blocks with floating ghost, drop line & edge auto-scroll
 * - No accidental browser drag / horizontal swipe magnifier / long-press context menu
 */
const IMAGE_PRELOCK_MS = 220
const IMAGE_LONG_PRESS_MS = 340
const IMAGE_LONG_PRESS_SLOP_PX = 12
const IMAGE_TAP_SLOP_PX = 24
const IMAGE_EDGE_SCROLL_ZONE_PX = 68
const IMAGE_EDGE_SCROLL_MAX_PX = 13

let imageEditableLockCount = 0
let imageEditableReleaseTimers = new Set<number>()

function applyImageEditableLock(editor: { isEditable: boolean; view: { dom: Element } }) {
  imageEditableLockCount += 1
  const dom = editor.view.dom as HTMLElement
  if (dom && dom.contentEditable !== 'false') {
    dom.contentEditable = 'false'
  }
}

function releaseImageEditableLockNow(editor: { isEditable: boolean; view: { dom: Element } }) {
  imageEditableLockCount = Math.max(0, imageEditableLockCount - 1)
  if (imageEditableLockCount === 0) {
    const dom = editor.view.dom as HTMLElement
    if (dom) {
      dom.contentEditable = editor.isEditable ? 'true' : 'false'
    }
  }
}

function scheduleReleaseImageEditableLock(
  editor: { isEditable: boolean; view: { dom: Element } },
  delayMs = 120
) {
  const timerId = window.setTimeout(() => {
    imageEditableReleaseTimers.delete(timerId)
    releaseImageEditableLockNow(editor)
  }, delayMs)
  imageEditableReleaseTimers.add(timerId)
}

export function resetImageEditableLocks(editor?: { isEditable: boolean; view: { dom: Element } } | null) {
  imageEditableReleaseTimers.forEach((id) => window.clearTimeout(id))
  imageEditableReleaseTimers.clear()
  imageEditableLockCount = 0
  if (editor?.view?.dom) {
    ;(editor.view.dom as HTMLElement).contentEditable = editor.isEditable ? 'true' : 'false'
  }
}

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

      const isPointOnImage = (clientX: number, clientY: number, margin = 8): boolean => {
        const r = img.getBoundingClientRect()
        return (
          clientX >= r.left - margin &&
          clientX <= r.right + margin &&
          clientY >= r.top &&
          clientY <= r.bottom
        )
      }

      const selectImageWithoutKeyboard = () => {
        const pos = typeof getPos === 'function' ? getPos() : null
        if (typeof pos !== 'number') return
        const tr = editor.state.tr.setSelection(NodeSelection.create(editor.state.doc, pos))
        editor.view.dispatch(tr)
        const dom = editor.view.dom as HTMLElement
        if (document.activeElement === dom || editor.view.hasFocus()) {
          dom.blur()
        }
        window.dispatchEvent(new CustomEvent('kori:image-selected-no-kb'))
      }

      // --- Touch tap + long-press drag-reorder state ---
      let startX = 0
      let startY = 0
      let lastTouchX = 0
      let lastTouchY = 0
      let longPressCancelled = false
      let dragGestureMoved = false
      let hasMovedDuringDrag = false
      let touchResetTimer: number | null = null
      let preLockTimer: number | null = null
      let longPressTimer: number | null = null
      let holdsEditableLock = false
      let isDragging = false
      let suppressClickUntil = 0
      let dragSrcPos: number | null = null
      let dragSrcNodeSize = 1
      let dragTargetPos: number | null = null
      let ghostEl: HTMLDivElement | null = null
      let ghostW = 140
      let ghostH = 100
      let indicatorEl: HTMLDivElement | null = null
      let autoScrollRaf: number | null = null

      const clearPreLockTimer = () => {
        if (preLockTimer !== null) {
          window.clearTimeout(preLockTimer)
          preLockTimer = null
        }
      }

      const clearLongPressTimer = () => {
        clearPreLockTimer()
        if (longPressTimer !== null) {
          window.clearTimeout(longPressTimer)
          longPressTimer = null
        }
      }

      const acquireLocalEditableLock = () => {
        if (holdsEditableLock) return
        holdsEditableLock = true
        applyImageEditableLock(editor)
      }

      const releaseLocalEditableLock = (delayMs = 0) => {
        if (!holdsEditableLock) return
        holdsEditableLock = false
        if (delayMs > 0) {
          scheduleReleaseImageEditableLock(editor, delayMs)
        } else {
          releaseImageEditableLockNow(editor)
        }
      }

      const stopAutoScroll = () => {
        if (autoScrollRaf !== null) {
          window.cancelAnimationFrame(autoScrollRaf)
          autoScrollRaf = null
        }
      }

      const getScrollContainer = (): HTMLElement | null => {
        return (editor.view.dom.closest('.editor-scroll') as HTMLElement | null) || null
      }

      const getVisibleBottom = (scrollRect: { bottom: number }): number => {
        const bottomInsetRaw = parseFloat(
          getComputedStyle(document.documentElement).getPropertyValue('--bottom-inset') || '0'
        )
        const safeInset = Number.isFinite(bottomInsetRaw) ? Math.max(0, bottomInsetRaw) : 0
        return Math.min(scrollRect.bottom, window.innerHeight - safeInset)
      }

      const computeDropTarget = (clientY: number): { insertPos: number; indicatorY: number } => {
        const doc = editor.state.doc
        const blocks: Array<{ pos: number; endPos: number; rect: DOMRect }> = []
        let offset = 0
        for (let i = 0; i < doc.childCount; i++) {
          const child = doc.child(i)
          const dom = editor.view.nodeDOM(offset) as HTMLElement | null
          if (dom && typeof dom.getBoundingClientRect === 'function') {
            blocks.push({
              pos: offset,
              endPos: offset + child.nodeSize,
              rect: dom.getBoundingClientRect(),
            })
          }
          offset += child.nodeSize
        }

        const scrollEl = getScrollContainer()
        const scrollRect = scrollEl
          ? scrollEl.getBoundingClientRect()
          : { top: 0, bottom: window.innerHeight }
        const visibleBottom = getVisibleBottom(scrollRect)

        if (blocks.length === 0) {
          return { insertPos: 0, indicatorY: scrollRect.top + 12 }
        }

        let insertPos = blocks[blocks.length - 1].endPos
        let indicatorY = blocks[blocks.length - 1].rect.bottom + 6

        for (let i = 0; i < blocks.length; i++) {
          const b = blocks[i]
          const midY = (b.rect.top + b.rect.bottom) / 2
          if (clientY < midY) {
            insertPos = b.pos
            indicatorY = i === 0 ? b.rect.top - 6 : (blocks[i - 1].rect.bottom + b.rect.top) / 2
            break
          }
        }

        const clampedY = Math.max(scrollRect.top + 4, Math.min(visibleBottom - 4, indicatorY))
        return { insertPos, indicatorY: clampedY }
      }

      const updateGhostPosition = (clientX: number, clientY: number) => {
        if (!ghostEl) return
        const x = Math.max(10, Math.min(window.innerWidth - ghostW - 10, clientX - ghostW / 2))
        const y = Math.max(8, Math.min(window.innerHeight - ghostH - 8, clientY - ghostH * 0.72))
        ghostEl.style.transform = `translate3d(${Math.round(x)}px, ${Math.round(y)}px, 0)`
      }

      const updateDropIndicator = (clientY: number) => {
        if (!indicatorEl) return
        const { insertPos, indicatorY } = computeDropTarget(clientY)
        dragTargetPos = insertPos

        const editorRect = editor.view.dom.getBoundingClientRect()
        indicatorEl.style.left = `${Math.round(editorRect.left)}px`
        indicatorEl.style.width = `${Math.round(editorRect.width)}px`
        indicatorEl.style.top = `${Math.round(indicatorY)}px`

        const isNoOp =
          dragSrcPos !== null &&
          (insertPos === dragSrcPos || insertPos === dragSrcPos + dragSrcNodeSize)
        indicatorEl.classList.toggle('is-origin', isNoOp)
      }

      const runAutoScrollTick = () => {
        if (!isDragging) {
          autoScrollRaf = null
          return
        }
        const scrollEl = getScrollContainer()
        if (scrollEl && hasMovedDuringDrag) {
          const rect = scrollEl.getBoundingClientRect()
          const visibleBottom = getVisibleBottom(rect)
          let delta = 0
          if (lastTouchY < rect.top + IMAGE_EDGE_SCROLL_ZONE_PX) {
            const ratio = Math.min(
              1,
              (rect.top + IMAGE_EDGE_SCROLL_ZONE_PX - lastTouchY) / IMAGE_EDGE_SCROLL_ZONE_PX
            )
            delta = -Math.ceil(ratio * IMAGE_EDGE_SCROLL_MAX_PX)
          } else if (lastTouchY > visibleBottom - IMAGE_EDGE_SCROLL_ZONE_PX) {
            const ratio = Math.min(
              1,
              (lastTouchY - (visibleBottom - IMAGE_EDGE_SCROLL_ZONE_PX)) /
                IMAGE_EDGE_SCROLL_ZONE_PX
            )
            delta = Math.ceil(ratio * IMAGE_EDGE_SCROLL_MAX_PX)
          }
          if (delta !== 0) {
            const prevTop = scrollEl.scrollTop
            scrollEl.scrollTop += delta
            if (scrollEl.scrollTop !== prevTop) {
              updateDropIndicator(lastTouchY)
            }
          }
        }
        autoScrollRaf = window.requestAnimationFrame(runAutoScrollTick)
      }

      const cleanupDragVisuals = () => {
        stopAutoScroll()
        figure.classList.remove('img-dragging-source')
        document.documentElement.classList.remove('kori-img-dragging')
        if (ghostEl) {
          ghostEl.remove()
          ghostEl = null
        }
        if (indicatorEl) {
          indicatorEl.remove()
          indicatorEl = null
        }
        isDragging = false
        hasMovedDuringDrag = false
        dragSrcPos = null
        dragTargetPos = null
      }

      const startImageDrag = () => {
        if (!editor.isEditable) return
        const pos = typeof getPos === 'function' ? getPos() : null
        if (typeof pos !== 'number') return
        const liveNode = editor.state.doc.nodeAt(pos)
        if (!liveNode || liveNode.type.name !== 'image') return

        const scrollEl = getScrollContainer()
        const savedScrollTop = scrollEl ? scrollEl.scrollTop : 0

        isDragging = true
        hasMovedDuringDrag = false
        suppressClickUntil = Date.now() + 650
        dragSrcPos = pos
        dragSrcNodeSize = liveNode.nodeSize
        dragTargetPos = pos

        // Lock contentEditable="false" BEFORE blurring so Android Chromium's native
        // GestureLongPress (~400ms) can never focus .ProseMirror, jump scrollTop to 0,
        // or pop up the soft keyboard during image drag-reordering.
        acquireLocalEditableLock()
        const dom = editor.view.dom as HTMLElement
        if (document.activeElement === dom || editor.view.hasFocus()) {
          dom.blur()
        }
        window.dispatchEvent(new CustomEvent('kori:hide-keyboard'))
        window.dispatchEvent(new CustomEvent('kori:haptic'))

        document.documentElement.classList.add('kori-img-dragging')
        figure.classList.add('img-dragging-source')

        if (scrollEl && scrollEl.scrollTop !== savedScrollTop) {
          scrollEl.scrollTop = savedScrollTop
        }

        // Build compact GPU-composited floating thumbnail ghost
        const rect = img.getBoundingClientRect()
        const aspect = rect.height > 0 && rect.width > 0 ? rect.width / rect.height : 1.33
        const maxW = 168
        const maxH = 136
        if (aspect >= maxW / maxH) {
          ghostW = maxW
          ghostH = Math.max(58, Math.round(maxW / aspect))
        } else {
          ghostH = maxH
          ghostW = Math.max(76, Math.round(maxH * aspect))
        }

        const ghost = document.createElement('div')
        ghost.className = 'img-drag-ghost'
        ghost.style.width = `${ghostW}px`
        ghost.style.height = `${ghostH}px`

        const ghostImg = document.createElement('img')
        ghostImg.src = currentNode.attrs.src || ''
        ghostImg.alt = ''
        ghost.appendChild(ghostImg)

        const badge = document.createElement('div')
        badge.className = 'img-drag-ghost-badge'
        badge.textContent = '拖动排序'
        ghost.appendChild(badge)

        document.body.appendChild(ghost)
        ghostEl = ghost
        updateGhostPosition(lastTouchX, lastTouchY)

        const indicator = document.createElement('div')
        indicator.className = 'img-drop-indicator'
        document.body.appendChild(indicator)
        indicatorEl = indicator
        updateDropIndicator(lastTouchY)

        autoScrollRaf = window.requestAnimationFrame(runAutoScrollTick)
        requestAnimationFrame(() => {
          if (isDragging && !hasMovedDuringDrag && scrollEl && scrollEl.scrollTop !== savedScrollTop) {
            scrollEl.scrollTop = savedScrollTop
            updateDropIndicator(lastTouchY)
          }
        })
      }

      const finishImageDrag = (commit: boolean) => {
        if (!isDragging) return
        const scrollEl = getScrollContainer()
        const savedScrollTop = scrollEl ? scrollEl.scrollTop : 0
        const srcPos = dragSrcPos
        const targetPos = dragTargetPos
        suppressClickUntil = Date.now() + 450
        cleanupDragVisuals()

        if (!commit || srcPos === null || targetPos === null) {
          releaseLocalEditableLock(120)
          return
        }

        const liveNode = editor.state.doc.nodeAt(srcPos)
        if (!liveNode || liveNode.type.name !== 'image') {
          releaseLocalEditableLock(120)
          return
        }

        const isSameSlot = targetPos === srcPos || targetPos === srcPos + liveNode.nodeSize
        if (isSameSlot) {
          selectImageWithoutKeyboard()
          releaseLocalEditableLock(120)
          return
        }

        const tr = editor.state.tr
        const nodeCopy = liveNode.type.create(liveNode.attrs, liveNode.content, liveNode.marks)
        tr.delete(srcPos, srcPos + liveNode.nodeSize)
        const mappedPos = tr.mapping.map(targetPos, targetPos > srcPos ? -1 : 1)
        const clampedPos = Math.max(0, Math.min(tr.doc.content.size, mappedPos))
        tr.insert(clampedPos, nodeCopy)
        try {
          tr.setSelection(NodeSelection.create(tr.doc, clampedPos))
        } catch {
          // ignore if selection cannot be placed on mappedPos
        }
        editor.view.dispatch(tr)

        const dom = editor.view.dom as HTMLElement
        if (document.activeElement === dom || editor.view.hasFocus()) {
          dom.blur()
        }
        if (scrollEl) {
          scrollEl.scrollTop = savedScrollTop
          requestAnimationFrame(() => {
            scrollEl.scrollTop = savedScrollTop
          })
        }
        window.dispatchEvent(new CustomEvent('kori:image-selected-no-kb'))
        releaseLocalEditableLock(120)
      }

      // Suppress native browser long-press context menu on images in edit mode
      figure.addEventListener('contextmenu', (e) => {
        if (editor.isEditable) {
          e.preventDefault()
          e.stopPropagation()
        }
      })

      // Prevent Chromium from moving focus / popping up soft keyboard when tapping the image
      figure.addEventListener('mousedown', (e) => {
        if (!editor.isEditable) return
        if (e.target === img || isPointOnImage(e.clientX, e.clientY)) {
          e.preventDefault()
          e.stopPropagation()
        }
      })

      figure.addEventListener(
        'touchstart',
        (e) => {
          if (touchResetTimer !== null) {
            window.clearTimeout(touchResetTimer)
            touchResetTimer = null
          }
          if (e.touches.length !== 1) {
            clearLongPressTimer()
            if (isDragging) {
              finishImageDrag(false)
            } else {
              releaseLocalEditableLock(0)
            }
            return
          }
          const t = e.touches[0]
          startX = t.clientX
          startY = t.clientY
          lastTouchX = t.clientX
          lastTouchY = t.clientY
          longPressCancelled = false
          dragGestureMoved = false

          clearLongPressTimer()
          const hitImage = e.target === img || isPointOnImage(t.clientX, t.clientY)
          if (!hitImage || !editor.isEditable) {
            return
          }

          // When the editor is already unfocused (keyboard closed), lock contentEditable="false"
          // right away so neither a quick tap nor a long-press at any OS timeout can focus
          // .ProseMirror, scroll to top, or pop up the soft keyboard.
          // When the editor IS focused (keyboard open), defer locking until IMAGE_PRELOCK_MS
          // so normal vertical scrolling starting on an image never dismisses the keyboard.
          if (!editor.view.hasFocus()) {
            acquireLocalEditableLock()
          } else {
            preLockTimer = window.setTimeout(() => {
              preLockTimer = null
              if (!longPressCancelled) {
                acquireLocalEditableLock()
              }
            }, IMAGE_PRELOCK_MS)
          }

          longPressTimer = window.setTimeout(() => {
            longPressTimer = null
            if (!longPressCancelled) {
              startImageDrag()
            }
          }, IMAGE_LONG_PRESS_MS)
        },
        { passive: true }
      )

      figure.addEventListener(
        'touchmove',
        (e) => {
          const t = e.touches[0]
          if (!t) return
          lastTouchX = t.clientX
          lastTouchY = t.clientY

          if (isDragging) {
            e.preventDefault()
            e.stopPropagation()
            if (!hasMovedDuringDrag && Math.hypot(t.clientX - startX, t.clientY - startY) > 10) {
              hasMovedDuringDrag = true
            }
            updateGhostPosition(t.clientX, t.clientY)
            updateDropIndicator(t.clientY)
            return
          }

          const dist = Math.hypot(t.clientX - startX, t.clientY - startY)
          if (dist > IMAGE_LONG_PRESS_SLOP_PX) {
            longPressCancelled = true
            clearLongPressTimer()
          }
          if (dist > IMAGE_TAP_SLOP_PX) {
            dragGestureMoved = true
          }
        },
        { passive: false }
      )

      const scheduleResetTouchGesture = () => {
        if (touchResetTimer !== null) {
          window.clearTimeout(touchResetTimer)
        }
        touchResetTimer = window.setTimeout(() => {
          touchResetTimer = null
          dragGestureMoved = false
          longPressCancelled = false
        }, 80)
      }

      figure.addEventListener(
        'touchend',
        (e) => {
          clearLongPressTimer()
          if (isDragging) {
            e.preventDefault()
            e.stopPropagation()
            finishImageDrag(true)
          } else {
            releaseLocalEditableLock(120)
          }
          scheduleResetTouchGesture()
        },
        { passive: false }
      )

      figure.addEventListener(
        'touchcancel',
        () => {
          clearLongPressTimer()
          if (isDragging) {
            finishImageDrag(false)
          } else {
            releaseLocalEditableLock(60)
          }
          scheduleResetTouchGesture()
        },
        { passive: true }
      )

      figure.addEventListener('click', (e) => {
        if (isDragging || dragGestureMoved || Date.now() < suppressClickUntil) {
          e.preventDefault()
          e.stopPropagation()
          return
        }

        const hitImage = e.target === img || isPointOnImage(e.clientX, e.clientY)
        if (!hitImage) {
          // Let blank whitespace taps to the right of a narrower image bubble up to gap-insert handler
          return
        }

        e.preventDefault()
        e.stopPropagation()

        if (!editor.isEditable) {
          const src = currentNode.attrs.src || ''
          if (src) {
            window.dispatchEvent(new CustomEvent('kori:image-preview', { detail: { src } }))
          }
          return
        }

        selectImageWithoutKeyboard()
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
        destroy() {
          clearLongPressTimer()
          if (touchResetTimer !== null) {
            window.clearTimeout(touchResetTimer)
            touchResetTimer = null
          }
          if (animateTimer !== null) {
            window.clearTimeout(animateTimer)
            animateTimer = null
          }
          if (isDragging) {
            cleanupDragVisuals()
          }
          releaseLocalEditableLock(0)
        },
        stopEvent(event) {
          // Stop drag and mouse/touch-selection events inside the image wrapper so mobile
          // browsers never spawn the text cursor magnifier over the image.
          if (
            event.type === 'dragstart' ||
            event.type === 'selectstart' ||
            event.type === 'contextmenu'
          ) {
            return true
          }
          if (event.type === 'mousedown') {
            const me = event as MouseEvent
            return event.target === img || isPointOnImage(me.clientX, me.clientY)
          }
          return false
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

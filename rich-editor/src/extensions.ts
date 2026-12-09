import { Extension } from '@tiptap/core'
import Image from '@tiptap/extension-image'
import HorizontalRule from '@tiptap/extension-horizontal-rule'
import { NodeSelection, Plugin, PluginKey } from '@tiptap/pm/state'

export type ImageScale = 50 | 75 | 100 | 125
export const IMAGE_SCALES: ImageScale[] = [50, 75, 100, 125]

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

      const figure = document.createElement('figure')
      figure.className = 'img-node'
      figure.contentEditable = 'false'
      figure.setAttribute('draggable', 'false')

      const img = document.createElement('img')
      img.setAttribute('draggable', 'false')
      img.decoding = 'async'
      figure.appendChild(img)

      const applySize = () => {
        const scale = parseScale(currentNode.attrs.scale)
        figure.setAttribute('data-scale', String(scale))
        img.setAttribute('data-scale', String(scale))

        const containerWidth = editor.view.dom.clientWidth || window.innerWidth - 36
        const maxStandardWidth = containerWidth * 0.8

        if (img.naturalWidth > 0 && img.naturalWidth < maxStandardWidth) {
          const targetPx = Math.min(
            containerWidth,
            Math.round(img.naturalWidth * (scale / 100))
          )
          img.style.width = `${targetPx}px`
        } else {
          // Exact 50% : 75% : 100% : 125% ratio mapped cleanly to 40% : 60% : 80% : 100% of editor width
          const pct = (scale / 125) * 100
          img.style.width = `${pct}%`
        }
      }

      const syncAttrs = () => {
        const src = currentNode.attrs.src || ''
        if (img.getAttribute('src') !== src) {
          img.setAttribute('src', src)
        }
        img.setAttribute('alt', currentNode.attrs.alt || '')
        applySize()
      }

      img.addEventListener('load', applySize)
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

      syncAttrs()

      return {
        dom: figure,
        update(updatedNode) {
          if (updatedNode.type.name !== currentNode.type.name) return false
          currentNode = updatedNode
          syncAttrs()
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

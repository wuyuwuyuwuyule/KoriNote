import { Editor } from '@tiptap/core'
import StarterKit from '@tiptap/starter-kit'
import Underline from '@tiptap/extension-underline'
import TextStyle from '@tiptap/extension-text-style'
import Color from '@tiptap/extension-color'
import Highlight from '@tiptap/extension-highlight'
import TextAlign from '@tiptap/extension-text-align'
import TaskList from '@tiptap/extension-task-list'
import TaskItem from '@tiptap/extension-task-item'
import Link from '@tiptap/extension-link'
import Table from '@tiptap/extension-table'
import TableRow from '@tiptap/extension-table-row'
import TableHeader from '@tiptap/extension-table-header'
import TableCell from '@tiptap/extension-table-cell'
import Placeholder from '@tiptap/extension-placeholder'
import { EditorState, NodeSelection, TextSelection } from '@tiptap/pm/state'

import {
  CustomHorizontalRule,
  CustomImage,
  FileAttachment,
  IMAGE_SCALES,
  TrailingNode,
  resetImageEditableLocks,
  type AttachmentItem,
  type ImageScale,
} from './extensions'
import { ICONS } from './icons'
import {
  DEFAULT_TOOLBAR_CONFIG,
  HIGHLIGHT_COLORS,
  TEXT_COLORS,
  TOOL_MAP,
  type ToolId,
  type ToolbarConfig,
  loadLocalToolbarConfig,
  normalizeToolbarConfig,
  saveLocalToolbarConfig,
} from './tools'

declare const __PREVIEW_MODE__: boolean

interface AndroidBridge {
  getInitialBootstrapJson?: () => string
  onReady?: (bootstrapId?: string) => void
  onFirstPaintReady?: () => void
  onContentChanged?: (html: string) => void
  onToolbarConfigChanged?: (configJson: string) => void
  onEditorStateChanged?: (stateJson: string) => void
  onEditorContentTapped?: () => void
  onPickImage?: () => void
  onPickAttachment?: () => void
  onImageClick?: (url: string) => void
  onLinkClick?: (url: string) => void
  onAttachmentOpen?: (src: string, name: string, mime: string) => void
  onAttachmentSaveAs?: (src: string, name: string, mime: string) => void
  onEditingStateChanged?: (editing: boolean) => void
  onOutlineChanged?: (outlineJson: string) => void
  onScrollMetricsChanged?: (metricsJson: string) => void
  onHideKeyboard?: () => void
  onRequestKeyboard?: () => void
  onHapticFeedback?: () => void
}

interface EditorTheme {
  darkMode?: boolean
  backgroundColor?: string
  surfaceColor?: string
  surfaceElevatedColor?: string
  cardColor?: string
  textColor?: string
  secondaryTextColor?: string
  primaryColor?: string
  primaryForegroundColor?: string
  fontScale?: number
  fontFamily?: string
  customFontUrl?: string
}

interface EditorBootstrapPayload {
  bootstrapId?: string
  theme?: EditorTheme
  initialHtml?: string
  readOnly?: boolean
  toolbarConfigJson?: string
  loading?: boolean
}

interface RichEditorCommandPayload {
  type:
    | 'tool'
    | 'heading'
    | 'textColor'
    | 'highlight'
    | 'align'
    | 'link'
    | 'imageScale'
    | 'deleteSelection'
    | 'table'
  tool?: ToolId
  level?: number
  color?: string | null
  align?: 'left' | 'center' | 'right'
  action?: string
  url?: string
  text?: string
  scale?: ImageScale
}

declare global {
  interface Window {
    __KORI_BOOTSTRAP__?: EditorBootstrapPayload
    AndroidBridge?: AndroidBridge
    KoriEditor?: {
      prepareForNote: (bootstrap: EditorBootstrapPayload | string) => void
      resetForPool: () => void
      setContent: (html: string) => void
      getContent: () => string
      getPlainText: () => string
      setReadOnly: (readOnly: boolean) => void
      setTheme: (theme: EditorTheme) => void
      setToolbarConfig: (configJson: string) => void
      execCommand: (command: RichEditorCommandPayload | string) => void
      insertImage: (url: string, alt?: string) => void
      insertImages: (urls: string[]) => void
      insertAttachments: (files: AttachmentItem[]) => void
      focusEditor: () => void
      blurEditor: () => void
      scrollToTop: () => void
      scrollToHeading: (index: number) => void
      scrollToFraction: (fraction: number) => void
      flush: () => void
      openToolbarCustomizer: () => void
      setBottomInset: (bottomInsetPx: number, navInsetPx?: number) => void
    }
  }
}

type ActivePanel =
  | null
  | 'secondary'
  | 'heading'
  | 'textColor'
  | 'highlight'
  | 'align'
  | 'link'

const PREVIEW_SAMPLE_HTML = `
<h1>欢迎试用「澄记」富文本编辑器</h1>
<p>这里全程<strong>所见即所得</strong>，编辑时不会出现任何 Markdown 代码符号。你可以直接用底部工具栏进行 <u>下划线</u>、<span style="color: #f97316">彩色字体</span> 和 <mark data-color="rgba(250, 204, 21, 0.34)">重点高亮</mark> 排版。</p>
<blockquote><p>提示：点击右下角 <strong>···</strong> 可以展开二级菜单，在右上角点「自定义工具栏」就能自由挑选常驻按钮并调整先后顺序。</p></blockquote>
<h2>今日待办示例</h2>
<ul data-type="taskList">
  <li data-type="taskItem" data-checked="true"><p>确认纯所见即所得排版手感</p></li>
  <li data-type="taskItem" data-checked="false"><p>点开「···」试试二级菜单和自定义工具栏排序</p></li>
  <li data-type="taskItem" data-checked="false"><p>点击下方表格任意单元格，体验自动浮出的表格快捷栏</p></li>
</ul>
<table>
  <tbody>
    <tr>
      <th>项目</th>
      <th>说明</th>
      <th>状态</th>
    </tr>
    <tr>
      <td>富文本引擎</td>
      <td>离线 TipTap（MIT）</td>
      <td>已完成</td>
    </tr>
    <tr>
      <td>自定义工具栏</td>
      <td>常驻 + 排序 + 二级菜单</td>
      <td>可体验</td>
    </tr>
  </tbody>
</table>
`

let editor: Editor
let toolbarConfig: ToolbarConfig = loadLocalToolbarConfig()
let activePanel: ActivePanel = null
let isReadOnly = false
let isEditingActive = __PREVIEW_MODE__ ? true : false
let isCustomizerOpen = false
let isDarkMode = __PREVIEW_MODE__ ? true : false
let isApplyingExternalContent = false
let selectedImageInfo: { url: string; scale: ImageScale } | null = null
let selectedAttachmentInfo: AttachmentItem | null = null
let isHrSelected = false
let toastTimer: number | null = null
let contentChangeTimer: number | null = null
let blurHideTimer: number | null = null
let appliedCustomFontUrl = ''
const isAndroidHost = Boolean(window.AndroidBridge)
let currentBottomInset = 0
let currentNavInset = 0
let insetSettleTimer: number | null = null
let paintSeq = 0
let lastEmittedToolbarStateJson = ''
let lastEmittedOutlineJson = ''
let lastEmittedScrollMetricsKey = ''
let scrollMetricsRafId: number | null = null
let outlineSyncTimer: number | null = null
let headingFlashTimer: number | null = null
let stateEmitTimer: number | null = null
let inNativeSelectionChange = false
let lastTrDocChanged = false
let isProgrammaticFocus = false
let scrollTouchStartX = 0
let scrollTouchStartY = 0
let scrollTouchMoved = false
let scrollTouchResetTimer: number | null = null
let prevSelectionTrack = { nonEmpty: false, from: 0, to: 0 }
let lastNativeScrollAt = 0
let lastSelectionAutoScrollAt = 0
let isAssistScrolling = false

// DOM refs
const appEl = document.getElementById('app')!
let previewBarEl: HTMLDivElement | null = null
let editorScrollEl!: HTMLDivElement
let editorMountEl!: HTMLDivElement
let toolbarDockEl: HTMLDivElement | null = null
let contextBarSlotEl: HTMLDivElement | null = null
let subPanelSlotEl: HTMLDivElement | null = null
let toolbarScrollEl: HTMLDivElement | null = null
let moreBtnEl: HTMLButtonElement | null = null
let modalSlotEl: HTMLDivElement | null = null
let fileInputEl: HTMLInputElement | null = null
let attachmentInputEl: HTMLInputElement | null = null
let toastEl: HTMLDivElement | null = null

function showToast(msg: string) {
  if (toastTimer !== null) {
    window.clearTimeout(toastTimer)
  }
  if (!toastEl) {
    toastEl = document.createElement('div')
    toastEl.className = 'toast'
    document.body.appendChild(toastEl)
  }
  toastEl.textContent = msg
  toastEl.style.display = 'block'
  toastTimer = window.setTimeout(() => {
    if (toastEl) toastEl.style.display = 'none'
  }, 1800)
}

function escapeHtml(text: string): string {
  return text
    .replace(/&/g, '&amp;')
    .replace(/</g, '&lt;')
    .replace(/>/g, '&gt;')
    .replace(/"/g, '&quot;')
}

function applyDarkModeClass(dark: boolean) {
  isDarkMode = dark
  document.documentElement.classList.toggle('dark', dark)
}

function hexToRgba(hex: string, alpha: number): string | null {
  const clean = hex.replace('#', '').trim()
  if (clean.length === 6) {
    const r = parseInt(clean.slice(0, 2), 16)
    const g = parseInt(clean.slice(2, 4), 16)
    const b = parseInt(clean.slice(4, 6), 16)
    if (!Number.isNaN(r) && !Number.isNaN(g) && !Number.isNaN(b)) {
      return `rgba(${r}, ${g}, ${b}, ${alpha})`
    }
  }
  return null
}

function applyTheme(theme: EditorTheme) {
  if (typeof theme.darkMode === 'boolean') {
    applyDarkModeClass(theme.darkMode)
  }
  const rootStyle = document.documentElement.style
  if (theme.backgroundColor) rootStyle.setProperty('--bg', theme.backgroundColor)
  if (theme.surfaceColor) rootStyle.setProperty('--surface', theme.surfaceColor)
  if (theme.surfaceElevatedColor) {
    rootStyle.setProperty('--surface-elevated', theme.surfaceElevatedColor)
  }
  if (theme.cardColor) rootStyle.setProperty('--surface-card', theme.cardColor)
  if (theme.textColor) rootStyle.setProperty('--text', theme.textColor)
  if (theme.secondaryTextColor) {
    rootStyle.setProperty('--text-secondary', theme.secondaryTextColor)
  }
  if (theme.primaryColor) {
    rootStyle.setProperty('--primary', theme.primaryColor)
    const soft = hexToRgba(theme.primaryColor, 0.18)
    if (soft) rootStyle.setProperty('--primary-soft', soft)
    const quoteBg = hexToRgba(theme.primaryColor, 0.09)
    if (quoteBg) rootStyle.setProperty('--quote-bg', quoteBg)
  }
  if (theme.primaryForegroundColor) {
    rootStyle.setProperty('--primary-fg', theme.primaryForegroundColor)
  }
  if (typeof theme.fontScale === 'number' && theme.fontScale > 0.5 && theme.fontScale < 2.5) {
    rootStyle.setProperty('--font-scale', String(theme.fontScale))
  }
  applyFontPreference(theme.fontFamily, theme.customFontUrl)
  document.documentElement.setAttribute('data-theme-ready', 'true')
}

function applyFontPreference(fontFamily?: string, customFontUrl?: string) {
  const rootStyle = document.documentElement.style
  const fallbackSans =
    '-apple-system, BlinkMacSystemFont, "PingFang SC", "Noto Sans SC", "HarmonyOS Sans SC", "Microsoft YaHei", system-ui, sans-serif'

  const nextCustomUrl = (customFontUrl || '').trim()
  if (nextCustomUrl !== appliedCustomFontUrl) {
    appliedCustomFontUrl = nextCustomUrl
    let styleEl = document.getElementById('kori-custom-font-style') as HTMLStyleElement | null
    if (nextCustomUrl) {
      if (!styleEl) {
        styleEl = document.createElement('style')
        styleEl.id = 'kori-custom-font-style'
        document.head.appendChild(styleEl)
      }
      const safeUrl = nextCustomUrl.replace(/"/g, '\\"')
      styleEl.textContent = `@font-face { font-family: "KoriCustomFont"; src: url("${safeUrl}"); font-display: swap; }`
    } else if (styleEl) {
      styleEl.remove()
    }
  }

  switch (fontFamily) {
    case 'custom':
      rootStyle.setProperty(
        '--editor-font-family',
        nextCustomUrl ? `"KoriCustomFont", ${fallbackSans}` : fallbackSans
      )
      break
    case 'serif':
      rootStyle.setProperty(
        '--editor-font-family',
        '"Noto Serif SC", "Songti SC", "STSong", Georgia, "Times New Roman", serif'
      )
      break
    case 'monospace':
      rootStyle.setProperty(
        '--editor-font-family',
        'ui-monospace, SFMono-Regular, Menlo, Consolas, "Noto Sans Mono CJK SC", monospace'
      )
      break
    default:
      rootStyle.setProperty('--editor-font-family', fallbackSans)
      break
  }
}

function setEditingActive(next: boolean) {
  const resolved = __PREVIEW_MODE__ ? !isReadOnly : !isReadOnly && next
  if (isEditingActive === resolved) return
  isEditingActive = resolved
  window.AndroidBridge?.onEditingStateChanged?.(resolved)
  renderAllToolbarUI()
}

function persistToolbarConfig(next: ToolbarConfig) {
  toolbarConfig = normalizeToolbarConfig(next)
  const json = saveLocalToolbarConfig(toolbarConfig)
  window.AndroidBridge?.onToolbarConfigChanged?.(json)
}

function buildLayout() {
  appEl.innerHTML = ''

  if (__PREVIEW_MODE__) {
    previewBarEl = document.createElement('div')
    previewBarEl.className = 'preview-bar'
    appEl.appendChild(previewBarEl)
    renderPreviewBar()
  }

  editorScrollEl = document.createElement('div')
  editorScrollEl.className = 'editor-scroll'
  editorMountEl = document.createElement('div')
  editorScrollEl.appendChild(editorMountEl)

  editorScrollEl.addEventListener(
    'touchstart',
    (e) => {
      if (scrollTouchResetTimer !== null) {
        window.clearTimeout(scrollTouchResetTimer)
        scrollTouchResetTimer = null
      }
      const t = e.touches[0]
      if (!t) return
      scrollTouchStartX = t.clientX
      scrollTouchStartY = t.clientY
      scrollTouchMoved = false
    },
    { passive: true }
  )

  editorScrollEl.addEventListener(
    'touchmove',
    (e) => {
      const t = e.touches[0]
      if (!t) return
      if (Math.hypot(t.clientX - scrollTouchStartX, t.clientY - scrollTouchStartY) > 20) {
        scrollTouchMoved = true
      }
    },
    { passive: true }
  )

  const scheduleResetScrollTouch = () => {
    if (scrollTouchResetTimer !== null) {
      window.clearTimeout(scrollTouchResetTimer)
    }
    scrollTouchResetTimer = window.setTimeout(() => {
      scrollTouchResetTimer = null
      scrollTouchMoved = false
    }, 80)
  }

  editorScrollEl.addEventListener('touchend', scheduleResetScrollTouch, { passive: true })
  editorScrollEl.addEventListener('touchcancel', scheduleResetScrollTouch, { passive: true })

  // Prevent ProseMirror's mousedown handler from hijacking gap taps between/above images
  // (which previously created a root-level selection across <figure> nodes or shifted layout before click)
  editorScrollEl.addEventListener(
    'mousedown',
    (e) => {
      if (isReadOnly || !editor || !editor.isEditable || scrollTouchMoved) return
      if (document.documentElement.classList.contains('kori-img-dragging')) return
      const target = e.target as HTMLElement | null
      if (!target) return
      if (findGapInsertAction(e.clientX, e.clientY, target)) {
        e.preventDefault()
        e.stopPropagation()
      }
    },
    true
  )

  // Handle tapping blank gaps above/between images (insert empty paragraph + open keyboard)
  // and tapping blank space below the last block (focus trailing paragraph without scroll flicker)
  editorScrollEl.addEventListener('click', (e) => {
    if (isReadOnly || !editor || !editor.isEditable || scrollTouchMoved) return
    const target = e.target as HTMLElement | null
    if (!target) return
    if (document.documentElement.classList.contains('kori-img-dragging')) return

    const gapAction = findGapInsertAction(e.clientX, e.clientY, target)
    if (gapAction) {
      e.preventDefault()
      e.stopPropagation()
      executeGapInsertAction(gapAction)
      return
    }

    const clickedBlankArea =
      target === editorScrollEl ||
      target === editorMountEl ||
      (target === editor?.view?.dom &&
        editor.view.dom.lastElementChild &&
        e.clientY > editor.view.dom.lastElementChild.getBoundingClientRect().bottom)
    if (clickedBlankArea) {
      focusEndWithoutFlicker()
    }
  })
  appEl.appendChild(editorScrollEl)

  // On Android, the entire toolbar, context bars, sub-panels, and customizer are rendered
  // natively in Jetpack Compose (EditorScaffold.bottomBar) for 60/120fps IME-locked smoothness.
  if (isAndroidHost) {
    toolbarDockEl = null
    contextBarSlotEl = null
    subPanelSlotEl = null
    toolbarScrollEl = null
    moreBtnEl = null
    modalSlotEl = null
    fileInputEl = null
    attachmentInputEl = null
    return
  }

  toolbarDockEl = document.createElement('div')
  toolbarDockEl.className = 'toolbar-dock'

  contextBarSlotEl = document.createElement('div')
  subPanelSlotEl = document.createElement('div')

  const mainRow = document.createElement('div')
  mainRow.className = 'toolbar-main'

  toolbarScrollEl = document.createElement('div')
  toolbarScrollEl.className = 'toolbar-scroll'

  const divider = document.createElement('div')
  divider.className = 'toolbar-divider'

  moreBtnEl = document.createElement('button')
  moreBtnEl.type = 'button'
  moreBtnEl.className = 'tool-btn more-btn'
  moreBtnEl.title = '更多功能与工具栏设置'
  moreBtnEl.innerHTML = ICONS.more
  bindToolbarTap(moreBtnEl, () => {
    activePanel = activePanel === 'secondary' ? null : 'secondary'
    renderAllToolbarUI()
  })

  mainRow.appendChild(toolbarScrollEl)
  mainRow.appendChild(divider)
  mainRow.appendChild(moreBtnEl)

  toolbarDockEl.appendChild(contextBarSlotEl)
  toolbarDockEl.appendChild(subPanelSlotEl)
  toolbarDockEl.appendChild(mainRow)
  appEl.appendChild(toolbarDockEl)

  modalSlotEl = document.createElement('div')
  appEl.appendChild(modalSlotEl)

  const imgInput = document.createElement('input')
  imgInput.type = 'file'
  imgInput.accept = 'image/*'
  imgInput.className = 'hidden-file-input'
  imgInput.addEventListener('change', () => {
    const file = imgInput.files?.[0]
    if (!file) return
    const reader = new FileReader()
    reader.onload = () => {
      if (typeof reader.result === 'string') {
        insertImageUrl(reader.result, file.name)
      }
    }
    reader.readAsDataURL(file)
    imgInput.value = ''
  })
  fileInputEl = imgInput
  appEl.appendChild(imgInput)

  const attInput = document.createElement('input')
  attInput.type = 'file'
  attInput.multiple = true
  attInput.className = 'hidden-file-input'
  attInput.addEventListener('change', () => {
    const files = Array.from(attInput.files || [])
    if (files.length > 0) {
      insertAttachments(
        files.map((f) => ({
          src: URL.createObjectURL(f),
          name: f.name,
          size: f.size,
          mime: f.type || '',
        }))
      )
    }
    attInput.value = ''
  })
  attachmentInputEl = attInput
  appEl.appendChild(attInput)
}

function renderPreviewBar() {
  if (!previewBarEl) return
  previewBarEl.innerHTML = `
    <div class="preview-bar-title">
      <span>澄记编辑器</span>
      <span class="preview-badge">实时体验</span>
    </div>
    <div class="preview-actions">
      <button type="button" class="preview-pill-btn" data-action="toggle-mode">
        ${isReadOnly ? '切回编辑' : '阅读模式'}
      </button>
      <button type="button" class="preview-pill-btn" data-action="toggle-theme">
        ${isDarkMode ? ICONS.sun : ICONS.moon}
        <span>${isDarkMode ? '浅色' : '深色'}</span>
      </button>
    </div>
  `
  previewBarEl.querySelector('[data-action="toggle-theme"]')?.addEventListener('click', () => {
    applyDarkModeClass(!isDarkMode)
    renderPreviewBar()
  })
  previewBarEl.querySelector('[data-action="toggle-mode"]')?.addEventListener('click', () => {
    setReadOnlyMode(!isReadOnly)
    renderPreviewBar()
  })
}

/**
 * Prevent default on mousedown so Android soft keyboard & editor selection stay alive.
 */
function bindToolbarTap(el: HTMLElement, handler: () => void, preserveFocus = true) {
  if (preserveFocus) {
    el.addEventListener('mousedown', (e) => e.preventDefault())
  }
  el.addEventListener('click', (e) => {
    e.preventDefault()
    e.stopPropagation()
    handler()
  })
}

function isToolActive(id: ToolId): boolean {
  if (!editor) return false
  switch (id) {
    case 'heading':
      return editor.isActive('heading') || activePanel === 'heading'
    case 'bold':
      return editor.isActive('bold')
    case 'italic':
      return editor.isActive('italic')
    case 'underline':
      return editor.isActive('underline')
    case 'strike':
      return editor.isActive('strike')
    case 'textColor':
      return Boolean(editor.getAttributes('textStyle').color) || activePanel === 'textColor'
    case 'highlight':
      return editor.isActive('highlight') || activePanel === 'highlight'
    case 'align':
      return (
        editor.isActive({ textAlign: 'center' }) ||
        editor.isActive({ textAlign: 'right' }) ||
        activePanel === 'align'
      )
    case 'blockquote':
      return editor.isActive('blockquote')
    case 'taskList':
      return editor.isActive('taskList')
    case 'bulletList':
      return editor.isActive('bulletList')
    case 'orderedList':
      return editor.isActive('orderedList')
    case 'codeBlock':
      return editor.isActive('codeBlock')
    case 'table':
      return editor.isActive('table')
    case 'link':
      return editor.isActive('link') || activePanel === 'link'
    default:
      return false
  }
}

function isToolDisabled(id: ToolId): boolean {
  if (!editor || isReadOnly) return true
  if (id === 'undo') return !editor.can().undo()
  if (id === 'redo') return !editor.can().redo()
  return false
}

function executeTool(id: ToolId, fromSecondary = false) {
  if (isReadOnly) return

  switch (id) {
    case 'undo':
      editor.chain().focus().undo().run()
      break
    case 'redo':
      editor.chain().focus().redo().run()
      break
    case 'heading':
      activePanel = activePanel === 'heading' ? null : 'heading'
      renderAllToolbarUI()
      return
    case 'bold':
      editor.chain().focus().toggleBold().run()
      break
    case 'italic':
      editor.chain().focus().toggleItalic().run()
      break
    case 'underline':
      editor.chain().focus().toggleUnderline().run()
      break
    case 'strike':
      editor.chain().focus().toggleStrike().run()
      break
    case 'textColor':
      activePanel = activePanel === 'textColor' ? null : 'textColor'
      renderAllToolbarUI()
      return
    case 'highlight':
      activePanel = activePanel === 'highlight' ? null : 'highlight'
      renderAllToolbarUI()
      return
    case 'align':
      activePanel = activePanel === 'align' ? null : 'align'
      renderAllToolbarUI()
      return
    case 'blockquote':
      editor.chain().focus().toggleBlockquote().run()
      break
    case 'horizontalRule':
      editor.chain().focus().setHorizontalRule().run()
      break
    case 'taskList':
      editor.chain().focus().toggleTaskList().run()
      break
    case 'bulletList':
      editor.chain().focus().toggleBulletList().run()
      break
    case 'orderedList':
      editor.chain().focus().toggleOrderedList().run()
      break
    case 'codeBlock':
      editor.chain().focus().toggleCodeBlock().run()
      break
    case 'image':
      activePanel = null
      if (window.AndroidBridge?.onPickImage) {
        window.AndroidBridge.onPickImage()
      } else {
        fileInputEl?.click()
      }
      renderAllToolbarUI()
      return
    case 'attachment':
      activePanel = null
      if (window.AndroidBridge?.onPickAttachment) {
        window.AndroidBridge.onPickAttachment()
      } else {
        attachmentInputEl?.click()
      }
      renderAllToolbarUI()
      return
    case 'table':
      if (editor.isActive('table')) {
        showToast('已在表格内，可使用上方快捷条增删行列')
      } else {
        editor
          .chain()
          .focus()
          .insertTable({ rows: 3, cols: 3, withHeaderRow: true })
          .run()
      }
      break
    case 'link':
      activePanel = activePanel === 'link' ? null : 'link'
      renderAllToolbarUI()
      return
  }

  if (fromSecondary) {
    activePanel = null
  }
  renderAllToolbarUI()
}

function getHeadingBadge(): string | null {
  if (!editor) return null
  if (editor.isActive('heading', { level: 1 })) return 'H1'
  if (editor.isActive('heading', { level: 2 })) return 'H2'
  if (editor.isActive('heading', { level: 3 })) return 'H3'
  return null
}

function renderToolIconHtml(id: ToolId): string {
  const meta = TOOL_MAP[id]
  if (id === 'heading') {
    const badge = getHeadingBadge()
    if (badge) return `<span>${badge}</span>`
  }
  let svg: string = ICONS[meta.icon]
  if (id === 'textColor') {
    const c = editor?.getAttributes('textStyle').color || 'currentColor'
    svg = svg.replace('class="color-bar"', `class="color-bar" stroke="${escapeHtml(c)}"`)
  }
  if (id === 'highlight') {
    const c = editor?.getAttributes('highlight').color || 'var(--primary)'
    svg = svg.replace('class="highlight-bar"', `class="highlight-bar" stroke="${escapeHtml(c)}"`)
  }
  return svg
}

let lastRenderedPinnedKey = ''

function renderMainToolbar(forceRebuild = false) {
  if (isAndroidHost || !toolbarScrollEl || !moreBtnEl) {
    emitEditorState(false)
    return
  }
  const pinnedKey = toolbarConfig.pinned.join(',')
  const prevScroll = toolbarScrollEl.scrollLeft

  if (forceRebuild || pinnedKey !== lastRenderedPinnedKey) {
    lastRenderedPinnedKey = pinnedKey
    toolbarScrollEl.innerHTML = ''
    for (const id of toolbarConfig.pinned) {
      const meta = TOOL_MAP[id]
      if (!meta) continue
      const btn = document.createElement('button')
      btn.type = 'button'
      btn.className = 'tool-btn'
      btn.dataset.toolId = id
      btn.title = meta.label
      btn.setAttribute('aria-label', meta.label)
      bindToolbarTap(btn, () => {
        if (!isToolDisabled(id)) executeTool(id, false)
      })
      toolbarScrollEl.appendChild(btn)
    }
    toolbarScrollEl.scrollLeft = prevScroll
  }

  const buttons = toolbarScrollEl.querySelectorAll<HTMLButtonElement>('.tool-btn')
  buttons.forEach((btn) => {
    const id = btn.dataset.toolId as ToolId | undefined
    if (!id) return
    btn.classList.toggle('active', isToolActive(id))
    btn.classList.toggle('disabled', isToolDisabled(id))
    const nextHtml = renderToolIconHtml(id)
    if (btn.innerHTML !== nextHtml) {
      btn.innerHTML = nextHtml
    }
  })

  moreBtnEl.classList.toggle('active', activePanel === 'secondary')
}

function requestSoftKeyboard() {
  window.AndroidBridge?.onRequestKeyboard?.()
}

function forceSyncCollapsedCaretToDom() {
  if (!editor) return
  const viewAny = editor.view as unknown as {
    domSel?: { sync?: (force?: boolean) => void }
  }
  viewAny.domSel?.sync?.(true)
}

function focusEndWithoutFlicker() {
  if (!editor || isReadOnly) return
  resetImageEditableLocks(editor)
  const savedScrollTop = editorScrollEl.scrollTop

  isProgrammaticFocus = true
  try {
    window.getSelection()?.removeAllRanges()
    ;(editor.view.dom as HTMLElement).focus({ preventScroll: true })
    const { state, view } = editor
    let tr = state.tr
    const lastNode = state.doc.lastChild
    if (!lastNode || lastNode.type.name !== 'paragraph') {
      const pType = state.schema.nodes.paragraph
      if (pType) {
        tr = tr.insert(state.doc.content.size, pType.create())
      }
    }
    const endPos = tr.doc.content.size
    tr = tr.setSelection(TextSelection.near(tr.doc.resolve(endPos), -1))
    view.dispatch(tr)
    forceSyncCollapsedCaretToDom()
  } finally {
    isProgrammaticFocus = false
  }

  setEditingActive(true)
  requestSoftKeyboard()
  editorScrollEl.scrollTop = savedScrollTop
  requestAnimationFrame(() => {
    editorScrollEl.scrollTop = savedScrollTop
  })
}

function focusTextPosWithoutFlicker(textPos: number) {
  if (!editor || isReadOnly) return
  resetImageEditableLocks(editor)
  const savedScrollTop = editorScrollEl.scrollTop

  isProgrammaticFocus = true
  try {
    window.getSelection()?.removeAllRanges()
    ;(editor.view.dom as HTMLElement).focus({ preventScroll: true })
    const { state, view } = editor
    const clamped = Math.max(0, Math.min(state.doc.content.size, textPos))
    const tr = state.tr.setSelection(TextSelection.near(state.doc.resolve(clamped), 1))
    view.dispatch(tr)
    forceSyncCollapsedCaretToDom()
  } finally {
    isProgrammaticFocus = false
  }

  setEditingActive(true)
  requestSoftKeyboard()
  editorScrollEl.scrollTop = savedScrollTop
  requestAnimationFrame(() => {
    editorScrollEl.scrollTop = savedScrollTop
  })
}

function insertEmptyParagraphAndFocus(insertPos: number) {
  if (!editor || isReadOnly) return
  const pType = editor.state.schema.nodes.paragraph
  if (!pType) return
  resetImageEditableLocks(editor)
  const savedScrollTop = editorScrollEl.scrollTop

  isProgrammaticFocus = true
  try {
    // Clear any stale browser selection and focus BEFORE dispatch so ProseMirror owns the
    // DOM selection during dispatch and writes a clean collapsed caret inside the new <p>,
    // never adopting a root-level selection across adjacent <figure> images.
    window.getSelection()?.removeAllRanges()
    ;(editor.view.dom as HTMLElement).focus({ preventScroll: true })
    const clampedPos = Math.max(0, Math.min(editor.state.doc.content.size, insertPos))
    let tr = editor.state.tr.insert(clampedPos, pType.create())
    tr = tr.setSelection(TextSelection.create(tr.doc, clampedPos + 1))
    editor.view.dispatch(tr)
    forceSyncCollapsedCaretToDom()
  } finally {
    isProgrammaticFocus = false
  }

  setEditingActive(true)
  requestSoftKeyboard()
  editorScrollEl.scrollTop = savedScrollTop
  requestAnimationFrame(() => {
    editorScrollEl.scrollTop = savedScrollTop
  })
}

function isAtomicMediaBlock(typeName: string): boolean {
  return typeName === 'image' || typeName === 'horizontalRule' || typeName === 'fileAttachment'
}

type GapInsertAction = { kind: 'insert'; pos: number } | { kind: 'focus'; pos: number }

function executeGapInsertAction(action: GapInsertAction) {
  if (action.kind === 'focus') {
    focusTextPosWithoutFlicker(action.pos)
  } else {
    insertEmptyParagraphAndFocus(action.pos)
  }
}

/**
 * Detect tapping a blank vertical gap above the first image, between consecutive images
 * (or adjacent to an image), or in the empty whitespace to the right of a narrower image.
 */
function findGapInsertAction(
  clientX: number,
  clientY: number,
  target: HTMLElement
): GapInsertAction | null {
  if (!editor || isReadOnly || !editor.isEditable) return null
  if (
    target.closest('img, .hr-node, .file-attachment-card, a, input, label, table, pre, button')
  ) {
    return null
  }

  const isContainerTarget =
    target === editorScrollEl ||
    target === editorMountEl ||
    target === editor.view.dom ||
    target.classList.contains('img-node')

  if (!isContainerTarget) return null

  const doc = editor.state.doc
  const blocks: Array<{
    pos: number
    endPos: number
    typeName: string
    isEmptyParagraph: boolean
    dom: HTMLElement
    rect: DOMRect
  }> = []

  let offset = 0
  for (let i = 0; i < doc.childCount; i++) {
    const child = doc.child(i)
    const dom = editor.view.nodeDOM(offset) as HTMLElement | null
    if (dom && typeof dom.getBoundingClientRect === 'function') {
      blocks.push({
        pos: offset,
        endPos: offset + child.nodeSize,
        typeName: child.type.name,
        isEmptyParagraph: child.type.name === 'paragraph' && child.content.size === 0,
        dom,
        rect: dom.getBoundingClientRect(),
      })
    }
    offset += child.nodeSize
  }

  if (blocks.length === 0) return null
  const y = clientY
  const x = clientX

  // Case 1: Tapped blank whitespace to the right of a narrower <img> inside its <figure>
  if (target.classList.contains('img-node')) {
    const imgEl = target.querySelector('img')
    const idx = blocks.findIndex((b) => b.dom === target)
    if (imgEl && idx >= 0) {
      const imgRect = imgEl.getBoundingClientRect()
      const block = blocks[idx]
      if (y < imgRect.top) {
        if (idx === 0) {
          return { kind: 'insert', pos: 0 }
        }
        const prev = blocks[idx - 1]
        return prev.isEmptyParagraph
          ? { kind: 'focus', pos: prev.pos + 1 }
          : { kind: 'insert', pos: block.pos }
      }
      if (x > imgRect.right + 16 || y > imgRect.bottom) {
        const next = blocks[idx + 1]
        return next && next.isEmptyParagraph
          ? { kind: 'focus', pos: next.pos + 1 }
          : { kind: 'insert', pos: block.endPos }
      }
    }
    return null
  }

  // Case 2: Tapped above the very first block when the note starts with an image / atomic block
  if (isAtomicMediaBlock(blocks[0].typeName) && y <= blocks[0].rect.top + 4) {
    return { kind: 'insert', pos: 0 }
  }

  // Case 3: Tapped the vertical gap between two adjacent top-level blocks where either is an image/atomic block
  for (let i = 0; i < blocks.length - 1; i++) {
    const prev = blocks[i]
    const next = blocks[i + 1]
    if (y >= prev.rect.bottom - 5 && y <= next.rect.top + 5) {
      if (isAtomicMediaBlock(prev.typeName) || isAtomicMediaBlock(next.typeName)) {
        if (prev.isEmptyParagraph) {
          return { kind: 'focus', pos: prev.pos + 1 }
        }
        if (next.isEmptyParagraph) {
          return { kind: 'focus', pos: next.pos + 1 }
        }
        return { kind: 'insert', pos: next.pos }
      }
      break
    }
  }

  return null
}

function syncNodeSelectionState() {
  if (!editor) {
    selectedImageInfo = null
    selectedAttachmentInfo = null
    isHrSelected = false
    return
  }
  const sel = editor.state.selection
  if (sel instanceof NodeSelection) {
    if (sel.node.type.name === 'image') {
      const rawScale = Number(sel.node.attrs?.scale)
      const scale: ImageScale =
        rawScale === 50 || rawScale === 75 || rawScale === 100 || rawScale === 125
          ? rawScale
          : 100
      selectedImageInfo = {
        url: sel.node.attrs?.src || '',
        scale,
      }
      selectedAttachmentInfo = null
      isHrSelected = false
      return
    }
    if (sel.node.type.name === 'fileAttachment') {
      selectedImageInfo = null
      selectedAttachmentInfo = {
        src: String(sel.node.attrs?.src || ''),
        name: String(sel.node.attrs?.name || '未命名文件'),
        size: Number(sel.node.attrs?.size) || 0,
        mime: String(sel.node.attrs?.mime || ''),
      }
      isHrSelected = false
      return
    }
    if (sel.node.type.name === 'horizontalRule') {
      selectedImageInfo = null
      selectedAttachmentInfo = null
      isHrSelected = true
      return
    }
  }
  selectedImageInfo = null
  selectedAttachmentInfo = null
  isHrSelected = false
}

function renderContextBar() {
  if (!contextBarSlotEl) return
  contextBarSlotEl.innerHTML = ''
  if (isReadOnly || !editor) return

  // 1. Selected image actions (4-tier scale + preview + delete)
  if (selectedImageInfo) {
    const { url, scale: currentScale } = selectedImageInfo
    const bar = document.createElement('div')
    bar.className = 'context-bar'

    const label = document.createElement('span')
    label.className = 'context-label'
    label.textContent = '缩放'
    bar.appendChild(label)

    const scaleLabels: Record<ImageScale, string> = {
      50: '50%',
      75: '75%',
      100: '原图',
      125: '125%',
    }

    for (const s of IMAGE_SCALES) {
      const btn = document.createElement('button')
      btn.type = 'button'
      btn.className = s === currentScale ? 'context-chip active' : 'context-chip'
      btn.textContent = scaleLabels[s]
      bindToolbarTap(btn, () => {
        const sel = editor.state.selection
        if (sel instanceof NodeSelection && sel.node.type.name === 'image') {
          const tr = editor.state.tr.setNodeMarkup(sel.from, undefined, {
            ...sel.node.attrs,
            scale: s,
          })
          tr.setSelection(NodeSelection.create(tr.doc, sel.from))
          editor.view.dispatch(tr)
        } else {
          editor.chain().updateAttributes('image', { scale: s }).run()
        }
        syncNodeSelectionState()
        renderAllToolbarUI()
      })
      bar.appendChild(btn)
    }

    const viewBtn = document.createElement('button')
    viewBtn.type = 'button'
    viewBtn.className = 'context-chip'
    viewBtn.textContent = '查看大图'
    bindToolbarTap(viewBtn, () => {
      if (!url) return
      if (window.AndroidBridge?.onImageClick) {
        window.AndroidBridge.onImageClick(url)
      } else {
        openImageLightbox(url)
      }
    })
    bar.appendChild(viewBtn)

    const delBtn = document.createElement('button')
    delBtn.type = 'button'
    delBtn.className = 'context-chip danger'
    delBtn.textContent = '删除'
    bindToolbarTap(delBtn, () => {
      editor.chain().focus().deleteSelection().run()
      syncNodeSelectionState()
      renderAllToolbarUI()
    })
    bar.appendChild(delBtn)

    contextBarSlotEl.appendChild(bar)
    return
  }

  // 1.25. Selected file attachment actions (open / save as / delete)
  if (selectedAttachmentInfo) {
    const { src, name, mime = '' } = selectedAttachmentInfo
    const bar = document.createElement('div')
    bar.className = 'context-bar'

    const label = document.createElement('span')
    label.className = 'context-label'
    label.textContent = name.length > 18 ? name.slice(0, 18) + '…' : name
    bar.appendChild(label)

    const openBtn = document.createElement('button')
    openBtn.type = 'button'
    openBtn.className = 'context-chip active'
    openBtn.textContent = '打开'
    bindToolbarTap(openBtn, () => {
      if (!src) return
      if (window.AndroidBridge?.onAttachmentOpen) {
        window.AndroidBridge.onAttachmentOpen(src, name, mime)
      } else {
        window.open(src, '_blank')
      }
    })
    bar.appendChild(openBtn)

    const saveBtn = document.createElement('button')
    saveBtn.type = 'button'
    saveBtn.className = 'context-chip'
    saveBtn.textContent = '另存为'
    bindToolbarTap(saveBtn, () => {
      if (!src) return
      if (window.AndroidBridge?.onAttachmentSaveAs) {
        window.AndroidBridge.onAttachmentSaveAs(src, name, mime)
      } else {
        showToast(`预览模式：${name}`)
      }
    })
    bar.appendChild(saveBtn)

    const delBtn = document.createElement('button')
    delBtn.type = 'button'
    delBtn.className = 'context-chip danger'
    delBtn.textContent = '删除'
    bindToolbarTap(delBtn, () => {
      editor.chain().focus().deleteSelection().run()
      syncNodeSelectionState()
      renderAllToolbarUI()
    })
    bar.appendChild(delBtn)

    contextBarSlotEl.appendChild(bar)
    return
  }

  // 1.5. Selected horizontal rule actions
  if (isHrSelected) {
    const bar = document.createElement('div')
    bar.className = 'context-bar'

    const label = document.createElement('span')
    label.className = 'context-label'
    label.textContent = '已选中分割线（可按键盘删除键）'
    bar.appendChild(label)

    const delBtn = document.createElement('button')
    delBtn.type = 'button'
    delBtn.className = 'context-chip danger'
    delBtn.textContent = '删除分割线'
    bindToolbarTap(delBtn, () => {
      editor.chain().focus().deleteSelection().run()
      syncNodeSelectionState()
      renderAllToolbarUI()
    })
    bar.appendChild(delBtn)

    contextBarSlotEl.appendChild(bar)
    return
  }

  // 2. Table actions when cursor is inside a table
  if (editor.isActive('table')) {
    const bar = document.createElement('div')
    bar.className = 'context-bar'

    const label = document.createElement('span')
    label.className = 'context-label'
    label.textContent = '表格'
    bar.appendChild(label)

    const actions: Array<{ text: string; danger?: boolean; run: () => void }> = [
      { text: '+ 行', run: () => editor.chain().focus().addRowAfter().run() },
      { text: '- 行', run: () => editor.chain().focus().deleteRow().run() },
      { text: '+ 列', run: () => editor.chain().focus().addColumnAfter().run() },
      { text: '- 列', run: () => editor.chain().focus().deleteColumn().run() },
      { text: '切换表头', run: () => editor.chain().focus().toggleHeaderRow().run() },
      { text: '删除表格', danger: true, run: () => editor.chain().focus().deleteTable().run() },
    ]

    for (const item of actions) {
      const btn = document.createElement('button')
      btn.type = 'button'
      btn.className = item.danger ? 'context-chip danger' : 'context-chip'
      btn.textContent = item.text
      bindToolbarTap(btn, () => {
        item.run()
        renderAllToolbarUI()
      })
      bar.appendChild(btn)
    }

    contextBarSlotEl.appendChild(bar)
    return
  }

  // 3. Link actions when cursor is inside a link
  if (editor.isActive('link') && activePanel !== 'link') {
    const href: string = editor.getAttributes('link').href || ''
    const bar = document.createElement('div')
    bar.className = 'context-bar'

    const label = document.createElement('span')
    label.className = 'context-label'
    label.textContent = href.length > 26 ? href.slice(0, 26) + '…' : href || '超链接'
    bar.appendChild(label)

    const openBtn = document.createElement('button')
    openBtn.type = 'button'
    openBtn.className = 'context-chip'
    openBtn.textContent = '打开'
    bindToolbarTap(openBtn, () => {
      if (!href) return
      if (window.AndroidBridge?.onLinkClick) {
        window.AndroidBridge.onLinkClick(href)
      } else {
        showToast(`链接地址：${href}`)
      }
    })
    bar.appendChild(openBtn)

    const editBtn = document.createElement('button')
    editBtn.type = 'button'
    editBtn.className = 'context-chip'
    editBtn.textContent = '编辑'
    bindToolbarTap(editBtn, () => {
      activePanel = 'link'
      renderAllToolbarUI()
    })
    bar.appendChild(editBtn)

    const rmBtn = document.createElement('button')
    rmBtn.type = 'button'
    rmBtn.className = 'context-chip danger'
    rmBtn.textContent = '取消链接'
    bindToolbarTap(rmBtn, () => {
      editor.chain().focus().extendMarkRange('link').unsetLink().run()
      renderAllToolbarUI()
    })
    bar.appendChild(rmBtn)

    contextBarSlotEl.appendChild(bar)
  }
}

function renderSubPanel() {
  if (!subPanelSlotEl) return
  subPanelSlotEl.innerHTML = ''
  if (!activePanel || isReadOnly) return

  const panel = document.createElement('div')
  panel.className = 'sub-panel'

  if (activePanel === 'secondary') {
    const header = document.createElement('div')
    header.className = 'sub-panel-header'

    const title = document.createElement('span')
    title.className = 'sub-panel-title'
    title.textContent = '更多工具'

    const customBtn = document.createElement('button')
    customBtn.type = 'button'
    customBtn.className = 'sub-panel-action'
    customBtn.innerHTML = `${ICONS.settings}<span>自定义工具栏</span>`
    bindToolbarTap(
      customBtn,
      () => {
        activePanel = null
        isCustomizerOpen = true
        renderAllToolbarUI()
        renderCustomizerModal()
      },
      false
    )

    header.appendChild(title)
    header.appendChild(customBtn)
    panel.appendChild(header)

    if (toolbarConfig.secondary.length === 0) {
      const empty = document.createElement('div')
      empty.className = 'secondary-empty'
      empty.textContent = '全部按钮都已设为常驻，可在右上角「自定义工具栏」中调整。'
      panel.appendChild(empty)
    } else {
      const grid = document.createElement('div')
      grid.className = 'secondary-grid'

      for (const id of toolbarConfig.secondary) {
        const meta = TOOL_MAP[id]
        if (!meta) continue
        const item = document.createElement('button')
        item.type = 'button'
        item.className = 'secondary-item'
        if (isToolActive(id)) item.classList.add('active')
        if (isToolDisabled(id)) item.classList.add('disabled')
        item.innerHTML = `${renderToolIconHtml(id)}<span>${meta.shortLabel}</span>`
        bindToolbarTap(item, () => {
          if (!isToolDisabled(id)) executeTool(id, true)
        })
        grid.appendChild(item)
      }
      panel.appendChild(grid)
    }
  } else if (activePanel === 'heading') {
    const header = document.createElement('div')
    header.className = 'sub-panel-header'
    header.innerHTML = `<span class="sub-panel-title">段落与标题</span>`
    panel.appendChild(header)

    const row = document.createElement('div')
    row.className = 'option-row'
    const options: Array<{ label: string; active: boolean; run: () => void }> = [
      {
        label: '正文',
        active: !editor.isActive('heading'),
        run: () => editor.chain().focus().setParagraph().run(),
      },
      {
        label: '一级标题',
        active: editor.isActive('heading', { level: 1 }),
        run: () => editor.chain().focus().toggleHeading({ level: 1 }).run(),
      },
      {
        label: '二级标题',
        active: editor.isActive('heading', { level: 2 }),
        run: () => editor.chain().focus().toggleHeading({ level: 2 }).run(),
      },
      {
        label: '三级标题',
        active: editor.isActive('heading', { level: 3 }),
        run: () => editor.chain().focus().toggleHeading({ level: 3 }).run(),
      },
    ]

    for (const opt of options) {
      const chip = document.createElement('button')
      chip.type = 'button'
      chip.className = opt.active ? 'option-chip active' : 'option-chip'
      chip.textContent = opt.label
      bindToolbarTap(chip, () => {
        opt.run()
        activePanel = null
        renderAllToolbarUI()
      })
      row.appendChild(chip)
    }
    panel.appendChild(row)
  } else if (activePanel === 'textColor') {
    const header = document.createElement('div')
    header.className = 'sub-panel-header'
    header.innerHTML = `<span class="sub-panel-title">字体颜色</span>`
    panel.appendChild(header)

    const currentColor = editor.getAttributes('textStyle').color || null
    const row = document.createElement('div')
    row.className = 'color-row'

    for (const opt of TEXT_COLORS) {
      const btn = document.createElement('button')
      btn.type = 'button'
      btn.className =
        currentColor === opt.value ? 'color-swatch-item active' : 'color-swatch-item'
      const dotStyle =
        opt.swatch === 'default'
          ? `background: var(--surface); color: var(--text);`
          : `background: ${opt.swatch}; color: #fff;`
      btn.innerHTML = `
        <span class="color-dot" style="${dotStyle}">A</span>
        <span class="color-name">${opt.name}</span>
      `
      bindToolbarTap(btn, () => {
        if (opt.value === null) {
          editor.chain().focus().unsetColor().run()
        } else {
          editor.chain().focus().setColor(opt.value).run()
        }
        activePanel = null
        renderAllToolbarUI()
      })
      row.appendChild(btn)
    }
    panel.appendChild(row)
  } else if (activePanel === 'highlight') {
    const header = document.createElement('div')
    header.className = 'sub-panel-header'
    header.innerHTML = `<span class="sub-panel-title">文字背景高亮</span>`
    panel.appendChild(header)

    const currentHl = editor.getAttributes('highlight').color || null
    const row = document.createElement('div')
    row.className = 'color-row'

    for (const opt of HIGHLIGHT_COLORS) {
      const btn = document.createElement('button')
      btn.type = 'button'
      btn.className = currentHl === opt.value ? 'color-swatch-item active' : 'color-swatch-item'
      const dotStyle =
        opt.swatch === 'none'
          ? `background: var(--surface);`
          : `background: ${opt.swatch};`
      const dotText = opt.swatch === 'none' ? '×' : ''
      btn.innerHTML = `
        <span class="color-dot" style="${dotStyle}">${dotText}</span>
        <span class="color-name">${opt.name}</span>
      `
      bindToolbarTap(btn, () => {
        if (opt.value === null) {
          editor.chain().focus().unsetHighlight().run()
        } else {
          editor.chain().focus().setHighlight({ color: opt.value }).run()
        }
        activePanel = null
        renderAllToolbarUI()
      })
      row.appendChild(btn)
    }
    panel.appendChild(row)
  } else if (activePanel === 'align') {
    const header = document.createElement('div')
    header.className = 'sub-panel-header'
    header.innerHTML = `<span class="sub-panel-title">对齐方式</span>`
    panel.appendChild(header)

    const row = document.createElement('div')
    row.className = 'option-row'
    const aligns: Array<{ key: 'left' | 'center' | 'right'; label: string; icon: string }> = [
      { key: 'left', label: '左对齐', icon: ICONS.alignLeft },
      { key: 'center', label: '居中', icon: ICONS.alignCenter },
      { key: 'right', label: '右对齐', icon: ICONS.alignRight },
    ]
    for (const a of aligns) {
      const active =
        a.key === 'left'
          ? !editor.isActive({ textAlign: 'center' }) && !editor.isActive({ textAlign: 'right' })
          : editor.isActive({ textAlign: a.key })
      const chip = document.createElement('button')
      chip.type = 'button'
      chip.className = active ? 'option-chip active' : 'option-chip'
      chip.innerHTML = `${a.icon}<span>${a.label}</span>`
      bindToolbarTap(chip, () => {
        editor.chain().focus().setTextAlign(a.key).run()
        activePanel = null
        renderAllToolbarUI()
      })
      row.appendChild(chip)
    }
    panel.appendChild(row)
  } else if (activePanel === 'link') {
    const existingHref: string = editor.getAttributes('link').href || ''
    const { from, to } = editor.state.selection
    const selectedText = editor.state.doc.textBetween(from, to, ' ')

    const header = document.createElement('div')
    header.className = 'sub-panel-header'
    header.innerHTML = `<span class="sub-panel-title">${existingHref ? '编辑超链接' : '插入超链接'}</span>`
    panel.appendChild(header)

    const form = document.createElement('div')
    form.className = 'link-form'

    const textInput = document.createElement('input')
    textInput.type = 'text'
    textInput.className = 'link-input'
    textInput.placeholder = '显示文字（可选）'
    textInput.value = selectedText

    const urlInput = document.createElement('input')
    urlInput.type = 'url'
    urlInput.className = 'link-input'
    urlInput.placeholder = '输入网址，例如 https://example.com'
    urlInput.value = existingHref

    const actions = document.createElement('div')
    actions.className = 'link-actions'

    if (existingHref) {
      const removeBtn = document.createElement('button')
      removeBtn.type = 'button'
      removeBtn.className = 'btn-danger'
      removeBtn.textContent = '移除链接'
      removeBtn.addEventListener('click', () => {
        editor.chain().focus().extendMarkRange('link').unsetLink().run()
        activePanel = null
        renderAllToolbarUI()
      })
      actions.appendChild(removeBtn)
    }

    const cancelBtn = document.createElement('button')
    cancelBtn.type = 'button'
    cancelBtn.className = 'btn-secondary'
    cancelBtn.textContent = '取消'
    cancelBtn.addEventListener('click', () => {
      activePanel = null
      renderAllToolbarUI()
    })

    const confirmBtn = document.createElement('button')
    confirmBtn.type = 'button'
    confirmBtn.className = 'btn-primary'
    confirmBtn.textContent = '确定'
    confirmBtn.addEventListener('click', () => {
      let url = urlInput.value.trim()
      if (!url) {
        showToast('请输入有效网址')
        return
      }
      if (!/^https?:\/\//i.test(url) && !/^mailto:/i.test(url)) {
        url = `https://${url}`
      }
      const label = textInput.value.trim()
      if (existingHref) {
        editor.chain().focus().extendMarkRange('link').setLink({ href: url }).run()
      } else if (from !== to) {
        if (label && label !== selectedText) {
          editor
            .chain()
            .focus()
            .insertContent(`<a href="${escapeHtml(url)}">${escapeHtml(label)}</a>`)
            .run()
        } else {
          editor.chain().focus().setLink({ href: url }).run()
        }
      } else {
        editor
          .chain()
          .focus()
          .insertContent(`<a href="${escapeHtml(url)}">${escapeHtml(label || url)}</a> `)
          .run()
      }
      activePanel = null
      renderAllToolbarUI()
    })

    actions.appendChild(cancelBtn)
    actions.appendChild(confirmBtn)
    form.appendChild(textInput)
    form.appendChild(urlInput)
    form.appendChild(actions)
    panel.appendChild(form)

    window.setTimeout(() => urlInput.focus(), 30)
  }

  subPanelSlotEl.appendChild(panel)
}

function renderCustomizerModal() {
  if (!modalSlotEl) return
  modalSlotEl.innerHTML = ''
  if (!isCustomizerOpen) return

  const backdrop = document.createElement('div')
  backdrop.className = 'modal-backdrop'
  backdrop.addEventListener('click', (e) => {
    if (e.target === backdrop) {
      isCustomizerOpen = false
      renderCustomizerModal()
    }
  })

  const sheet = document.createElement('div')
  sheet.className = 'modal-sheet'

  const header = document.createElement('div')
  header.className = 'modal-header'
  header.innerHTML = `
    <div>
      <div class="modal-title">自定义工具栏</div>
      <div class="modal-subtitle">挑选常用功能常驻底部栏，调整排列顺序，其余自动收进二级菜单</div>
    </div>
  `
  const closeBtn = document.createElement('button')
  closeBtn.type = 'button'
  closeBtn.className = 'icon-mini-btn'
  closeBtn.innerHTML = ICONS.close
  closeBtn.addEventListener('click', () => {
    isCustomizerOpen = false
    renderCustomizerModal()
  })
  header.appendChild(closeBtn)

  const body = document.createElement('div')
  body.className = 'modal-body'

  const renderSection = (section: 'pinned' | 'secondary', title: string, items: ToolId[]) => {
    const secHeader = document.createElement('div')
    secHeader.className = 'section-header'
    secHeader.innerHTML = `<span>${title}（${items.length}）</span>`
    body.appendChild(secHeader)

    const list = document.createElement('div')
    list.className = 'custom-list'

    if (items.length === 0) {
      const empty = document.createElement('div')
      empty.className = 'secondary-empty'
      empty.textContent = section === 'secondary' ? '暂无收进二级菜单的功能' : '至少保留 1 个常驻按钮'
      list.appendChild(empty)
    }

    items.forEach((id, index) => {
      const meta = TOOL_MAP[id]
      if (!meta) return

      const row = document.createElement('div')
      row.className = 'custom-row'

      row.innerHTML = `
        <div class="custom-row-icon">${ICONS[meta.icon]}</div>
        <div class="custom-row-info">
          <div class="custom-row-name">${meta.label}</div>
          <div class="custom-row-group">${meta.group}</div>
        </div>
      `

      const controls = document.createElement('div')
      controls.className = 'custom-row-controls'

      const upBtn = document.createElement('button')
      upBtn.type = 'button'
      upBtn.className = 'icon-mini-btn'
      upBtn.title = '上移'
      upBtn.disabled = index === 0
      upBtn.innerHTML = ICONS.chevronUp
      upBtn.addEventListener('click', () => {
        const nextList = [...items]
        ;[nextList[index - 1], nextList[index]] = [nextList[index], nextList[index - 1]]
        persistToolbarConfig(
          section === 'pinned'
            ? { pinned: nextList, secondary: toolbarConfig.secondary }
            : { pinned: toolbarConfig.pinned, secondary: nextList }
        )
        renderAllToolbarUI()
        renderCustomizerModal()
      })

      const downBtn = document.createElement('button')
      downBtn.type = 'button'
      downBtn.className = 'icon-mini-btn'
      downBtn.title = '下移'
      downBtn.disabled = index === items.length - 1
      downBtn.innerHTML = ICONS.chevronDown
      downBtn.addEventListener('click', () => {
        const nextList = [...items]
        ;[nextList[index], nextList[index + 1]] = [nextList[index + 1], nextList[index]]
        persistToolbarConfig(
          section === 'pinned'
            ? { pinned: nextList, secondary: toolbarConfig.secondary }
            : { pinned: toolbarConfig.pinned, secondary: nextList }
        )
        renderAllToolbarUI()
        renderCustomizerModal()
      })

      const moveBtn = document.createElement('button')
      moveBtn.type = 'button'
      if (section === 'pinned') {
        moveBtn.className = 'move-section-btn to-secondary'
        moveBtn.textContent = '移入二级'
        moveBtn.addEventListener('click', () => {
          if (toolbarConfig.pinned.length <= 1) {
            showToast('常驻工具栏至少保留 1 个按钮')
            return
          }
          const nextPinned = toolbarConfig.pinned.filter((x) => x !== id)
          const nextSecondary = [id, ...toolbarConfig.secondary]
          persistToolbarConfig({ pinned: nextPinned, secondary: nextSecondary })
          renderAllToolbarUI()
          renderCustomizerModal()
        })
      } else {
        moveBtn.className = 'move-section-btn to-pinned'
        moveBtn.textContent = '设为常驻'
        moveBtn.addEventListener('click', () => {
          const nextSecondary = toolbarConfig.secondary.filter((x) => x !== id)
          const nextPinned = [...toolbarConfig.pinned, id]
          persistToolbarConfig({ pinned: nextPinned, secondary: nextSecondary })
          renderAllToolbarUI()
          renderCustomizerModal()
        })
      }

      controls.appendChild(upBtn)
      controls.appendChild(downBtn)
      controls.appendChild(moveBtn)
      row.appendChild(controls)
      list.appendChild(row)
    })

    body.appendChild(list)
  }

  renderSection('pinned', '常驻底部工具栏', toolbarConfig.pinned)
  renderSection('secondary', '二级菜单（点击 ··· 展开）', toolbarConfig.secondary)

  const footer = document.createElement('div')
  footer.className = 'modal-footer'

  const resetBtn = document.createElement('button')
  resetBtn.type = 'button'
  resetBtn.className = 'btn-ghost'
  resetBtn.innerHTML = `${ICONS.reset}<span>恢复默认</span>`
  resetBtn.addEventListener('click', () => {
    persistToolbarConfig({
      pinned: [...DEFAULT_TOOLBAR_CONFIG.pinned],
      secondary: [...DEFAULT_TOOLBAR_CONFIG.secondary],
    })
    renderAllToolbarUI()
    renderCustomizerModal()
    showToast('已恢复默认工具栏布局')
  })

  const doneBtn = document.createElement('button')
  doneBtn.type = 'button'
  doneBtn.className = 'btn-primary'
  doneBtn.textContent = '完成'
  doneBtn.addEventListener('click', () => {
    isCustomizerOpen = false
    renderCustomizerModal()
  })

  footer.appendChild(resetBtn)
  footer.appendChild(doneBtn)

  sheet.appendChild(header)
  sheet.appendChild(body)
  sheet.appendChild(footer)
  backdrop.appendChild(sheet)
  modalSlotEl.appendChild(backdrop)
}

function openImageLightbox(url: string) {
  const backdrop = document.createElement('div')
  backdrop.className = 'modal-backdrop'
  backdrop.style.alignItems = 'center'
  backdrop.style.padding = '16px'
  backdrop.innerHTML = `<img src="${escapeHtml(url)}" style="max-width:100%;max-height:85vh;border-radius:12px;" />`
  backdrop.addEventListener('click', () => backdrop.remove())
  document.body.appendChild(backdrop)
}

function shouldShowToolbar(): boolean {
  if (isReadOnly) return false
  if (__PREVIEW_MODE__) return true
  return (
    isEditingActive ||
    activePanel !== null ||
    selectedImageInfo !== null ||
    selectedAttachmentInfo !== null ||
    isHrSelected
  )
}

function buildEditorToolbarStateJson(): string {
  if (!editor) {
    return JSON.stringify({
      canUndo: false,
      canRedo: false,
      headingLevel: 0,
      bold: false,
      italic: false,
      underline: false,
      strike: false,
      textColor: null,
      highlightColor: null,
      textAlign: 'left',
      blockquote: false,
      taskList: false,
      bulletList: false,
      orderedList: false,
      codeBlock: false,
      inTable: false,
      inLink: false,
      linkHref: '',
      selectedText: '',
      selectedImage: null,
      selectedAttachment: null,
      isHrSelected: false,
    })
  }

  let headingLevel = 0
  if (editor.isActive('heading', { level: 1 })) headingLevel = 1
  else if (editor.isActive('heading', { level: 2 })) headingLevel = 2
  else if (editor.isActive('heading', { level: 3 })) headingLevel = 3

  let textAlign: 'left' | 'center' | 'right' = 'left'
  if (editor.isActive({ textAlign: 'center' })) textAlign = 'center'
  else if (editor.isActive({ textAlign: 'right' })) textAlign = 'right'

  const { from, to } = editor.state.selection
  const selectedText = from !== to ? editor.state.doc.textBetween(from, to, ' ').slice(0, 200) : ''
  const inLink = editor.isActive('link')
  const linkHref = inLink ? String(editor.getAttributes('link').href || '') : ''

  return JSON.stringify({
    canUndo: !isReadOnly && editor.can().undo(),
    canRedo: !isReadOnly && editor.can().redo(),
    headingLevel,
    bold: editor.isActive('bold'),
    italic: editor.isActive('italic'),
    underline: editor.isActive('underline'),
    strike: editor.isActive('strike'),
    textColor: editor.getAttributes('textStyle').color || null,
    highlightColor: editor.getAttributes('highlight').color || null,
    textAlign,
    blockquote: editor.isActive('blockquote'),
    taskList: editor.isActive('taskList'),
    bulletList: editor.isActive('bulletList'),
    orderedList: editor.isActive('orderedList'),
    codeBlock: editor.isActive('codeBlock'),
    inTable: editor.isActive('table'),
    inLink,
    linkHref,
    selectedText,
    selectedImage: selectedImageInfo,
    selectedAttachment: selectedAttachmentInfo,
    isHrSelected,
  })
}

function emitEditorStateNow(force = false) {
  if (stateEmitTimer !== null) {
    window.clearTimeout(stateEmitTimer)
    stateEmitTimer = null
  }
  if (!isAndroidHost || !window.AndroidBridge?.onEditorStateChanged) return
  const json = buildEditorToolbarStateJson()
  if (!force && json === lastEmittedToolbarStateJson) return
  lastEmittedToolbarStateJson = json
  window.AndroidBridge.onEditorStateChanged(json)
}

function emitEditorState(force = false) {
  if (!isAndroidHost || !window.AndroidBridge?.onEditorStateChanged) return
  // During active Android range selection handle drags (non-empty TextSelection with no doc change),
  // debounce bridge updates so we never flood Compose recompositions on every dragged character.
  if (
    !force &&
    editor &&
    !lastTrDocChanged &&
    editor.state.selection instanceof TextSelection &&
    !editor.state.selection.empty &&
    !selectedImageInfo &&
    !selectedAttachmentInfo &&
    !isHrSelected
  ) {
    if (stateEmitTimer !== null) {
      window.clearTimeout(stateEmitTimer)
    }
    stateEmitTimer = window.setTimeout(() => {
      stateEmitTimer = null
      emitEditorStateNow(false)
    }, 120)
    return
  }
  emitEditorStateNow(force)
}

function execNativeCommand(raw: RichEditorCommandPayload | string) {
  if (!editor || isReadOnly) return
  let cmd: RichEditorCommandPayload | null = null
  if (typeof raw === 'string') {
    try {
      cmd = JSON.parse(raw) as RichEditorCommandPayload
    } catch {
      return
    }
  } else if (raw && typeof raw === 'object') {
    cmd = raw
  }
  if (!cmd) return

  switch (cmd.type) {
    case 'tool': {
      switch (cmd.tool) {
        case 'undo':
          editor.chain().focus().undo().run()
          break
        case 'redo':
          editor.chain().focus().redo().run()
          break
        case 'bold':
          editor.chain().focus().toggleBold().run()
          break
        case 'italic':
          editor.chain().focus().toggleItalic().run()
          break
        case 'underline':
          editor.chain().focus().toggleUnderline().run()
          break
        case 'strike':
          editor.chain().focus().toggleStrike().run()
          break
        case 'blockquote':
          editor.chain().focus().toggleBlockquote().run()
          break
        case 'horizontalRule':
          editor.chain().focus().setHorizontalRule().run()
          break
        case 'taskList':
          editor.chain().focus().toggleTaskList().run()
          break
        case 'bulletList':
          editor.chain().focus().toggleBulletList().run()
          break
        case 'orderedList':
          editor.chain().focus().toggleOrderedList().run()
          break
        case 'codeBlock':
          editor.chain().focus().toggleCodeBlock().run()
          break
        case 'table':
          if (editor.isActive('table')) {
            showToast('已在表格内，可使用上方快捷条增删行列')
          } else {
            editor
              .chain()
              .focus()
              .insertTable({ rows: 3, cols: 3, withHeaderRow: true })
              .run()
          }
          break
      }
      break
    }
    case 'heading': {
      const level = Number(cmd.level) || 0
      if (level === 1 || level === 2 || level === 3) {
        editor.chain().focus().toggleHeading({ level }).run()
      } else {
        editor.chain().focus().setParagraph().run()
      }
      break
    }
    case 'textColor': {
      if (!cmd.color) {
        editor.chain().focus().unsetColor().run()
      } else {
        editor.chain().focus().setColor(cmd.color).run()
      }
      break
    }
    case 'highlight': {
      if (!cmd.color) {
        editor.chain().focus().unsetHighlight().run()
      } else {
        editor.chain().focus().setHighlight({ color: cmd.color }).run()
      }
      break
    }
    case 'align': {
      const align = cmd.align === 'center' || cmd.align === 'right' ? cmd.align : 'left'
      editor.chain().focus().setTextAlign(align).run()
      break
    }
    case 'link': {
      if (cmd.action === 'unset') {
        editor.chain().focus().extendMarkRange('link').unsetLink().run()
      } else if (cmd.action === 'apply') {
        let url = (cmd.url || '').trim()
        if (!url) return
        if (!/^https?:\/\//i.test(url) && !/^mailto:/i.test(url)) {
          url = `https://${url}`
        }
        const label = (cmd.text || '').trim()
        const existingHref: string = editor.getAttributes('link').href || ''
        const { from, to } = editor.state.selection
        const selectedText = editor.state.doc.textBetween(from, to, ' ')
        if (existingHref) {
          editor.chain().focus().extendMarkRange('link').setLink({ href: url }).run()
        } else if (from !== to) {
          if (label && label !== selectedText) {
            editor
              .chain()
              .focus()
              .insertContent(`<a href="${escapeHtml(url)}">${escapeHtml(label)}</a>`)
              .run()
          } else {
            editor.chain().focus().setLink({ href: url }).run()
          }
        } else {
          editor
            .chain()
            .focus()
            .insertContent(`<a href="${escapeHtml(url)}">${escapeHtml(label || url)}</a> `)
            .run()
        }
      }
      break
    }
    case 'imageScale': {
      const s = cmd.scale
      if (s !== 50 && s !== 75 && s !== 100 && s !== 125) break
      const sel = editor.state.selection
      if (sel instanceof NodeSelection && sel.node.type.name === 'image') {
        const tr = editor.state.tr.setNodeMarkup(sel.from, undefined, {
          ...sel.node.attrs,
          scale: s,
        })
        tr.setSelection(NodeSelection.create(tr.doc, sel.from))
        editor.view.dispatch(tr)
      } else {
        editor.chain().updateAttributes('image', { scale: s }).run()
      }
      break
    }
    case 'deleteSelection': {
      const sel = editor.state.selection
      if (sel instanceof NodeSelection && sel.node.type.name === 'image') {
        editor.commands.deleteSelection()
        if (!editor.isFocused) {
          setEditingActive(false)
        }
      } else {
        editor.chain().focus().deleteSelection().run()
      }
      break
    }
    case 'table': {
      switch (cmd.action) {
        case 'addRowAfter':
          editor.chain().focus().addRowAfter().run()
          break
        case 'deleteRow':
          editor.chain().focus().deleteRow().run()
          break
        case 'addColumnAfter':
          editor.chain().focus().addColumnAfter().run()
          break
        case 'deleteColumn':
          editor.chain().focus().deleteColumn().run()
          break
        case 'toggleHeaderRow':
          editor.chain().focus().toggleHeaderRow().run()
          break
        case 'deleteTable':
          editor.chain().focus().deleteTable().run()
          break
      }
      break
    }
  }

  syncNodeSelectionState()
  emitEditorState(true)
}

function renderAllToolbarUI() {
  if (isAndroidHost) {
    emitEditorState(false)
    return
  }
  toolbarDockEl?.classList.toggle('hidden', !shouldShowToolbar())
  renderContextBar()
  renderSubPanel()
  renderMainToolbar()
}

function setReadOnlyMode(readOnly: boolean) {
  isReadOnly = readOnly
  activePanel = null
  selectedImageInfo = null
  selectedAttachmentInfo = null
  isHrSelected = false
  if (readOnly) {
    setEditingActive(false)
  }
  editor?.setEditable(!readOnly)
  resetImageEditableLocks(editor)
  renderAllToolbarUI()
}

function insertAttachments(files: AttachmentItem[]) {
  if (!editor || !Array.isArray(files) || files.length === 0) return
  const valid = files.filter((f) => f && typeof f.src === 'string' && f.src.length > 0)
  if (valid.length === 0) return
  const nodes = valid.map((f) => ({
    type: 'fileAttachment',
    attrs: {
      src: f.src,
      name: f.name || '未命名文件',
      size: Number(f.size) || 0,
      mime: f.mime || '',
    },
  }))
  editor.chain().focus().insertContent(nodes).run()
  showToast(valid.length === 1 ? '已插入附件' : `已插入 ${valid.length} 个附件`)
}

function insertImageUrl(url: string, alt = '') {
  if (!url || !editor) return
  editor.chain().focus().setImage({ src: url, alt }).run()
  showToast('已插入图片，点图片可 4 档调大小')
}

function insertImageUrls(urls: string[]) {
  if (!editor || !Array.isArray(urls) || urls.length === 0) return
  const valid = urls.filter((u): u is string => typeof u === 'string' && u.length > 0)
  if (valid.length === 0) return
  if (valid.length === 1) {
    insertImageUrl(valid[0])
    return
  }
  const nodes = valid.map((src) => ({ type: 'image', attrs: { src, alt: '' } }))
  editor.chain().focus().insertContent(nodes).run()
  showToast(`已插入 ${valid.length} 张图片，点图片可 4 档调大小`)
}

function flushContentChanged() {
  if (isApplyingExternalContent || !editor) return
  if (contentChangeTimer !== null) {
    window.clearTimeout(contentChangeTimer)
    contentChangeTimer = null
  }
  const html = editor.getHTML()
  window.AndroidBridge?.onContentChanged?.(html)
}

function scheduleNotifyContentChanged() {
  if (isApplyingExternalContent) return
  if (contentChangeTimer !== null) {
    window.clearTimeout(contentChangeTimer)
  }
  contentChangeTimer = window.setTimeout(() => {
    contentChangeTimer = null
    const html = editor.getHTML()
    window.AndroidBridge?.onContentChanged?.(html)
  }, 100)
}

function syncEditorBottomPadding() {
  if (!isAndroidHost || !editorScrollEl) return
  const inset = Math.max(0, Math.ceil(currentBottomInset))
  editorScrollEl.style.marginBottom = inset > 0 ? `${inset}px` : ''
  editorScrollEl.style.paddingBottom = '24px'
}

function ensureCaretVisible(smooth = false) {
  if (!isAndroidHost || !editor || !editor.isFocused || !editorScrollEl) return
  // Never programmatically scroll while the user has a non-empty text selection / is dragging handles,
  // as Chromium Android dismisses selection handles & ActionMode on programmatic scrollBy.
  if (!editor.state.selection.empty) return
  if (currentBottomInset <= currentNavInset + 16) return
  try {
    const head = editor.state.selection.head
    const coords = editor.view.coordsAtPos(head)
    const scrollRect = editorScrollEl.getBoundingClientRect()
    const visibleBottom = scrollRect.bottom - 20
    const visibleTop = scrollRect.top + 16
    if (coords.bottom > visibleBottom) {
      editorScrollEl.scrollBy({
        top: coords.bottom - visibleBottom,
        behavior: smooth ? 'smooth' : 'auto',
      })
    } else if (coords.top < visibleTop) {
      editorScrollEl.scrollBy({
        top: coords.top - visibleTop,
        behavior: smooth ? 'smooth' : 'auto',
      })
    }
  } catch {
    // ignore out-of-range coords during doc transitions
  }
}

function applyNativeBottomInset(bottomInsetPx: number, navInsetPx?: number) {
  const safeBottom = Number.isFinite(bottomInsetPx) ? Math.max(0, bottomInsetPx) : 0
  const safeNav =
    typeof navInsetPx === 'number' && Number.isFinite(navInsetPx)
      ? Math.max(0, navInsetPx)
      : currentNavInset

  const grew = safeBottom > currentBottomInset + 0.5
  currentBottomInset = safeBottom
  currentNavInset = safeNav

  const rootStyle = document.documentElement.style
  rootStyle.setProperty('--bottom-inset', `${safeBottom}px`)
  rootStyle.setProperty('--nav-inset', `${safeNav}px`)

  syncEditorBottomPadding()
  if (grew && safeBottom > safeNav + 16) {
    requestAnimationFrame(() => ensureCaretVisible(true))
  }
}

function setupVisualViewportSync() {
  const syncViewport = () => {
    const vv = window.visualViewport
    if (vv) {
      appEl.style.top = `${Math.max(0, vv.offsetTop)}px`
      appEl.style.height = `${vv.height}px`
    } else {
      appEl.style.top = '0px'
      appEl.style.height = `${window.innerHeight}px`
    }
    if (window.scrollY !== 0 || window.scrollX !== 0) {
      window.scrollTo(0, 0)
    }
  }

  syncViewport()
  if (window.visualViewport) {
    window.visualViewport.addEventListener('resize', syncViewport)
    window.visualViewport.addEventListener('scroll', syncViewport)
  }
  window.addEventListener('resize', syncViewport)
  window.addEventListener('scroll', syncViewport, { passive: true })
  document.addEventListener('focusin', () => {
    syncViewport()
    window.setTimeout(syncViewport, 120)
    window.setTimeout(syncViewport, 320)
  })
  document.addEventListener('focusout', () => {
    window.setTimeout(syncViewport, 120)
  })
}

function parseBootstrapPayload(raw: EditorBootstrapPayload | string | undefined): EditorBootstrapPayload | null {
  if (!raw) return null
  if (typeof raw === 'string') {
    try {
      const parsed = JSON.parse(raw)
      return parsed && typeof parsed === 'object' ? (parsed as EditorBootstrapPayload) : null
    } catch {
      return null
    }
  }
  return typeof raw === 'object' ? raw : null
}

function readInitialBootstrap(): EditorBootstrapPayload | null {
  if (window.__KORI_BOOTSTRAP__) {
    return window.__KORI_BOOTSTRAP__
  }
  try {
    const raw = window.AndroidBridge?.getInitialBootstrapJson?.()
    const parsed = parseBootstrapPayload(raw)
    if (parsed) {
      window.__KORI_BOOTSTRAP__ = parsed
      return parsed
    }
  } catch {
    // ignore bridge read errors
  }
  return null
}

function setLoadingAttr(loading: boolean) {
  if (loading) {
    document.documentElement.setAttribute('data-loading', 'true')
  } else {
    document.documentElement.removeAttribute('data-loading')
  }
}

function notifyFirstPaintReady() {
  const seq = ++paintSeq
  requestAnimationFrame(() => {
    if (seq !== paintSeq) return
    requestAnimationFrame(() => {
      if (seq !== paintSeq) return
      window.AndroidBridge?.onFirstPaintReady?.()
    })
  })
}

function ensureTrailingParagraph() {
  if (!editor) return
  const lastNode = editor.state.doc.lastChild
  if (lastNode && lastNode.type.name !== 'paragraph') {
    const pType = editor.state.schema.nodes.paragraph
    if (pType) {
      isApplyingExternalContent = true
      try {
        const tr = editor.state.tr
          .insert(editor.state.doc.content.size, pType.create())
          .setMeta('addToHistory', false)
        editor.view.dispatch(tr)
      } finally {
        isApplyingExternalContent = false
      }
    }
  }
}

function replaceDocWithFreshHistory(html: string) {
  if (!editor) return
  isApplyingExternalContent = true
  try {
    const normalized = html || ''
    editor.commands.setContent(normalized, false)
  } finally {
    isApplyingExternalContent = false
  }
  ensureTrailingParagraph()
  isApplyingExternalContent = true
  try {
    const freshState = EditorState.create({
      doc: editor.state.doc,
      plugins: editor.state.plugins,
    })
    editor.view.updateState(freshState)
  } finally {
    isApplyingExternalContent = false
  }
}

interface OutlineHeadingPayload {
  index: number
  level: number
  text: string
  scrollRatio: number
}

function collectHeadingElements(): HTMLElement[] {
  if (!editor) return []
  const root = editor.view.dom as HTMLElement | null
  if (!root) return []
  const nodes = Array.from(root.querySelectorAll('h1, h2, h3')) as HTMLElement[]
  return nodes.filter((el) => (el.textContent || '').trim().length > 0)
}

function getHeadingOffsetInScroll(el: HTMLElement): number {
  if (!editorScrollEl) return 0
  const scrollRect = editorScrollEl.getBoundingClientRect()
  const elRect = el.getBoundingClientRect()
  return Math.max(0, elRect.top - scrollRect.top + editorScrollEl.scrollTop)
}

function emitOutline(force = false) {
  if (!isAndroidHost || !window.AndroidBridge?.onOutlineChanged) return
  const headings = collectHeadingElements()
  const maxScroll = editorScrollEl
    ? Math.max(0, editorScrollEl.scrollHeight - editorScrollEl.clientHeight)
    : 0
  const items: OutlineHeadingPayload[] = headings.map((el, index) => {
    const tag = el.tagName.toUpperCase()
    const level = tag === 'H1' ? 1 : tag === 'H2' ? 2 : 3
    const text = (el.textContent || '').replace(/\s+/g, ' ').trim()
    const offsetTop = getHeadingOffsetInScroll(el)
    const ratio = maxScroll > 1 ? Math.max(0, Math.min(1, offsetTop / maxScroll)) : 0
    return {
      index,
      level,
      text,
      scrollRatio: Math.round(ratio * 1000) / 1000,
    }
  })
  const json = JSON.stringify(items)
  if (!force && json === lastEmittedOutlineJson) return
  lastEmittedOutlineJson = json
  window.AndroidBridge.onOutlineChanged(json)
}

function computeActiveHeadingIndex(headings: HTMLElement[], scrollTop: number): number {
  if (headings.length === 0) return -1
  const threshold = scrollTop + 64
  let active = 0
  for (let i = 0; i < headings.length; i++) {
    const top = getHeadingOffsetInScroll(headings[i])
    if (top <= threshold) {
      active = i
    } else {
      break
    }
  }
  return active
}

function emitScrollMetrics(force = false) {
  if (!isAndroidHost || !editorScrollEl || !window.AndroidBridge?.onScrollMetricsChanged) return
  const scrollTop = Math.max(0, editorScrollEl.scrollTop)
  const viewportHeight = Math.max(0, editorScrollEl.clientHeight)
  const scrollHeight = Math.max(viewportHeight, editorScrollEl.scrollHeight)
  const maxScroll = Math.max(0, scrollHeight - viewportHeight)
  const headings = collectHeadingElements()
  const activeHeadingIndex = computeActiveHeadingIndex(headings, scrollTop)
  const key = `${Math.round(scrollTop)}|${Math.round(maxScroll)}|${Math.round(viewportHeight)}|${activeHeadingIndex}`
  if (!force && key === lastEmittedScrollMetricsKey) return
  lastEmittedScrollMetricsKey = key
  window.AndroidBridge.onScrollMetricsChanged(
    JSON.stringify({
      scrollTop: Math.round(scrollTop * 10) / 10,
      maxScroll: Math.round(maxScroll * 10) / 10,
      viewportHeight: Math.round(viewportHeight * 10) / 10,
      scrollHeight: Math.round(scrollHeight * 10) / 10,
      activeHeadingIndex,
    })
  )
}

function scheduleOutlineAndMetrics(force = false) {
  if (!isAndroidHost) return
  if (outlineSyncTimer !== null) {
    window.clearTimeout(outlineSyncTimer)
  }
  outlineSyncTimer = window.setTimeout(
    () => {
      outlineSyncTimer = null
      requestAnimationFrame(() => {
        emitOutline(force)
        emitScrollMetrics(force)
      })
    },
    force ? 32 : 120
  )
}

function scrollToHeadingByIndex(index: number) {
  if (!editorScrollEl) return
  const headings = collectHeadingElements()
  const target = headings[index]
  if (!target) return
  const targetTop = Math.max(0, getHeadingOffsetInScroll(target) - 14)
  editorScrollEl.scrollTo({ top: targetTop, behavior: 'smooth' })
  target.classList.remove('kori-heading-flash')
  void target.offsetWidth
  target.classList.add('kori-heading-flash')
  if (headingFlashTimer !== null) {
    window.clearTimeout(headingFlashTimer)
  }
  headingFlashTimer = window.setTimeout(() => {
    headingFlashTimer = null
    target.classList.remove('kori-heading-flash')
  }, 1000)
  requestAnimationFrame(() => emitScrollMetrics(true))
}

function scrollToFractionImmediate(fraction: number) {
  if (!editorScrollEl) return
  const clamped = Math.max(0, Math.min(1, Number.isFinite(fraction) ? fraction : 0))
  const maxScroll = Math.max(0, editorScrollEl.scrollHeight - editorScrollEl.clientHeight)
  editorScrollEl.scrollTop = clamped * maxScroll
  emitScrollMetrics(true)
}

function attachScrollAndOutlineObservers() {
  if (!isAndroidHost || !editorScrollEl) return
  editorScrollEl.addEventListener(
    'scroll',
    () => {
      if (!isAssistScrolling) {
        lastNativeScrollAt = performance.now()
      }
      if (scrollMetricsRafId !== null) return
      scrollMetricsRafId = requestAnimationFrame(() => {
        scrollMetricsRafId = null
        emitScrollMetrics(false)
      })
    },
    { passive: true }
  )

  editorScrollEl.addEventListener(
    'load',
    () => {
      scheduleOutlineAndMetrics(false)
    },
    true
  )

  if (typeof ResizeObserver !== 'undefined') {
    const ro = new ResizeObserver(() => {
      scheduleOutlineAndMetrics(false)
    })
    ro.observe(editorScrollEl)
    if (editor?.view?.dom) {
      ro.observe(editor.view.dom as HTMLElement)
    }
  }
}

function maybeAutoScrollSelectionDown() {
  if (!isAndroidHost || !editor || !editorScrollEl) return
  if (document.documentElement.classList.contains('kori-img-dragging')) return
  const sel = editor.state.selection
  if (!(sel instanceof TextSelection) || sel.empty) {
    prevSelectionTrack = { nonEmpty: false, from: sel.from, to: sel.to }
    return
  }

  const wasNonEmpty = prevSelectionTrack.nonEmpty
  const prevFrom = prevSelectionTrack.from
  const prevTo = prevSelectionTrack.to
  prevSelectionTrack = { nonEmpty: true, from: sel.from, to: sel.to }

  if (!wasNonEmpty || !inNativeSelectionChange) return
  const extendedDown = sel.to > prevTo || (sel.from > prevFrom && sel.to === prevTo)
  if (!extendedDown) return

  // Strictly rate-limited gentle assist (~18px / 100ms) that yields whenever Chromium's
  // native autoscroll is already active, eliminating any runaway selectionchange feedback loop.
  const now = performance.now()
  if (now - lastSelectionAutoScrollAt < 100 || now - lastNativeScrollAt < 110) return

  const movingPos = sel.to > prevTo ? sel.to : sel.from
  try {
    const coords = editor.view.coordsAtPos(movingPos)
    const scrollRect = editorScrollEl.getBoundingClientRect()
    const visibleBottom = scrollRect.bottom - 24
    if (coords.bottom > visibleBottom) {
      const maxScroll = Math.max(0, editorScrollEl.scrollHeight - editorScrollEl.clientHeight)
      if (editorScrollEl.scrollTop < maxScroll) {
        const delta = Math.min(20, Math.max(12, Math.ceil(coords.bottom - visibleBottom + 6)))
        lastSelectionAutoScrollAt = now
        isAssistScrolling = true
        editorScrollEl.scrollTop = Math.min(maxScroll, editorScrollEl.scrollTop + delta)
        requestAnimationFrame(() => {
          isAssistScrolling = false
        })
      }
    }
  } catch {
    // ignore transient out-of-range coords
  }
}

function cleanupStaleImageDragDom() {
  document.documentElement.classList.remove('kori-img-dragging')
  document.querySelectorAll('.img-drag-ghost, .img-drop-indicator').forEach((el) => el.remove())
  document.querySelectorAll('.img-dragging-source').forEach((el) => {
    el.classList.remove('img-dragging-source')
  })
  prevSelectionTrack = { nonEmpty: false, from: 0, to: 0 }
  resetImageEditableLocks(editor)
}

function isNodeInsideNonEditable(node: Node | null, root: HTMLElement): boolean {
  let cur: Node | null = node
  while (cur && cur !== root) {
    if (cur.nodeType === 1 && (cur as HTMLElement).contentEditable === 'false') {
      return true
    }
    cur = cur.parentNode
  }
  return false
}

function isDomSelectionValidInsideEditor(viewDom: HTMLElement): boolean {
  const sel = window.getSelection()
  if (!sel || sel.rangeCount === 0 || !sel.anchorNode || !sel.focusNode) return false
  if (!viewDom.contains(sel.anchorNode) || !viewDom.contains(sel.focusNode)) return false
  if (isNodeInsideNonEditable(sel.anchorNode, viewDom)) return false
  if (isNodeInsideNonEditable(sel.focusNode, viewDom)) return false
  return true
}

function isRealTextRangeSelection(
  browserSel: Selection | null,
  viewDom: HTMLElement
): boolean {
  if (!browserSel || browserSel.isCollapsed) return false
  if (browserSel.anchorNode === viewDom || browserSel.focusNode === viewDom) return false
  if (!isDomSelectionValidInsideEditor(viewDom)) return false
  return browserSel.toString().trim().length > 0
}

/**
 * Prevents ProseMirror's DOMSelState.sync() from rewriting window.getSelection()
 * (via sel.collapse / sel.extend) during native Android Chromium selectionchange
 * events (e.g. long-press word selection and dragging selection handles across paragraphs).
 * Calling collapse()/extend() programmatically during a handle drag causes Android Chromium's
 * TouchSelectionController to immediately drop both handles and dismiss the ActionMode toolbar.
 */
function installAndroidSelectionGuard(ed: Editor) {
  const isAndroidEnv = isAndroidHost || /Android/i.test(navigator.userAgent)
  if (!isAndroidEnv) return

  const view = ed.view as unknown as {
    dom: HTMLElement
    state: EditorState
    cursorWrapper: unknown
    lastSelectedViewDesc?: { deselectNode?: () => void }
    domObserver: {
      stopped: (fn: () => void) => void
      flush: (readSel?: boolean) => void
    }
    domSel?: {
      active: boolean
      synced: boolean
      range: unknown
      currentDocument: Document | null
      onSelectionChange?: () => void
      readRange: () => unknown
      sync: (force?: boolean) => void
    }
  }

  const domSel = view.domSel
  if (!domSel || typeof domSel.sync !== 'function') return

  let lastEditorFocusAt = 0
  const origSync = domSel.sync.bind(domSel)
  const origOnSelectionChange = domSel.onSelectionChange
  const doc = view.dom.ownerDocument

  if (typeof origOnSelectionChange === 'function') {
    doc.removeEventListener('selectionchange', origOnSelectionChange)
    const wrappedOnSelectionChange = () => {
      inNativeSelectionChange = true
      lastTrDocChanged = false
      try {
        origOnSelectionChange()
      } finally {
        inNativeSelectionChange = false
      }
    }
    domSel.onSelectionChange = wrappedOnSelectionChange
    if (domSel.currentDocument === doc) {
      doc.addEventListener('selectionchange', wrappedOnSelectionChange)
    }
  }

  domSel.sync = (force = false) => {
    const sel = view.state.selection
    const browserSel = window.getSelection()
    const isPostFocusRangeGuard =
      !isProgrammaticFocus &&
      Date.now() - lastEditorFocusAt < 80 &&
      isRealTextRangeSelection(browserSel, view.dom)
    if (
      (inNativeSelectionChange || isPostFocusRangeGuard) &&
      !force &&
      !lastTrDocChanged &&
      sel instanceof TextSelection &&
      !view.cursorWrapper &&
      isDomSelectionValidInsideEditor(view.dom)
    ) {
      view.domObserver.stopped(() => {
        if (view.lastSelectedViewDesc) {
          view.lastSelectedViewDesc.deselectNode?.()
          view.lastSelectedViewDesc = undefined
        }
        if (sel.visible && view.dom.classList.contains('ProseMirror-hideselection')) {
          view.dom.classList.remove('ProseMirror-hideselection')
        }
        domSel.synced = true
        domSel.active = true
        domSel.range = domSel.readRange()
      })
      return
    }
    origSync(force)
  }

  // When the user long-presses text while the editor is unfocused, Chromium focuses the editor
  // and establishes a non-empty native text selection simultaneously. Adopt that DOM selection
  // immediately without rewriting DOM selection so ProseMirror's 20ms post-focus sync timer
  // never collapses it. Never adopt root-level ranges across <figure> image blocks or programmatic focus.
  view.dom.addEventListener('focus', () => {
    if (isProgrammaticFocus) return
    if (document.documentElement.classList.contains('kori-img-dragging')) {
      ;(view.dom as HTMLElement).blur()
      window.AndroidBridge?.onHideKeyboard?.()
      return
    }
    lastEditorFocusAt = Date.now()
    const browserSel = window.getSelection()
    if (isRealTextRangeSelection(browserSel, view.dom)) {
      inNativeSelectionChange = true
      lastTrDocChanged = false
      try {
        view.domObserver.flush(true)
      } finally {
        inNativeSelectionChange = false
      }
    }
  })
}

function prepareForNote(raw: EditorBootstrapPayload | string) {
  const payload = parseBootstrapPayload(raw) || {}
  paintSeq++

  if (contentChangeTimer !== null) {
    window.clearTimeout(contentChangeTimer)
    contentChangeTimer = null
  }
  if (blurHideTimer !== null) {
    window.clearTimeout(blurHideTimer)
    blurHideTimer = null
  }
  if (toastTimer !== null) {
    window.clearTimeout(toastTimer)
    toastTimer = null
  }
  if (stateEmitTimer !== null) {
    window.clearTimeout(stateEmitTimer)
    stateEmitTimer = null
  }
  cleanupStaleImageDragDom()
  if (toastEl) {
    toastEl.style.display = 'none'
  }

  activePanel = null
  isCustomizerOpen = false
  renderCustomizerModal()
  selectedImageInfo = null
  selectedAttachmentInfo = null
  isHrSelected = false
  isEditingActive = __PREVIEW_MODE__ ? true : false
  lastEmittedToolbarStateJson = ''
  lastEmittedOutlineJson = ''
  lastEmittedScrollMetricsKey = ''
  if (outlineSyncTimer !== null) {
    window.clearTimeout(outlineSyncTimer)
    outlineSyncTimer = null
  }

  if (editorScrollEl) {
    editorScrollEl.scrollTop = 0
  }

  if (payload.theme) {
    applyTheme(payload.theme)
  }

  if (payload.toolbarConfigJson) {
    try {
      toolbarConfig = normalizeToolbarConfig(JSON.parse(payload.toolbarConfigJson))
      saveLocalToolbarConfig(toolbarConfig)
    } catch {
      // ignore invalid json
    }
  }

  const loading = Boolean(payload.loading)
  setLoadingAttr(loading)

  isReadOnly = Boolean(payload.readOnly)
  if (editor) {
    replaceDocWithFreshHistory(loading ? '' : payload.initialHtml || '')
    editor.setEditable(!isReadOnly)
  }

  renderAllToolbarUI()
  emitEditorState(true)
  scheduleOutlineAndMetrics(true)

  if (!loading) {
    notifyFirstPaintReady()
  }
}

function resetForPool() {
  paintSeq++

  if (contentChangeTimer !== null) {
    window.clearTimeout(contentChangeTimer)
    contentChangeTimer = null
  }
  if (blurHideTimer !== null) {
    window.clearTimeout(blurHideTimer)
    blurHideTimer = null
  }
  if (insetSettleTimer !== null) {
    window.clearTimeout(insetSettleTimer)
    insetSettleTimer = null
  }
  if (toastTimer !== null) {
    window.clearTimeout(toastTimer)
    toastTimer = null
  }
  if (stateEmitTimer !== null) {
    window.clearTimeout(stateEmitTimer)
    stateEmitTimer = null
  }
  cleanupStaleImageDragDom()
  if (toastEl) {
    toastEl.style.display = 'none'
  }

  if (editor) {
    ;(editor.view.dom as HTMLElement).blur()
  }
  if (document.activeElement instanceof HTMLElement) {
    document.activeElement.blur()
  }

  activePanel = null
  isCustomizerOpen = false
  renderCustomizerModal()
  selectedImageInfo = null
  selectedAttachmentInfo = null
  isHrSelected = false
  isEditingActive = false
  isReadOnly = false

  currentBottomInset = 0
  currentNavInset = 0
  lastEmittedToolbarStateJson = ''
  lastEmittedOutlineJson = ''
  lastEmittedScrollMetricsKey = ''
  if (outlineSyncTimer !== null) {
    window.clearTimeout(outlineSyncTimer)
    outlineSyncTimer = null
  }
  if (scrollMetricsRafId !== null) {
    window.cancelAnimationFrame(scrollMetricsRafId)
    scrollMetricsRafId = null
  }
  document.documentElement.style.setProperty('--bottom-inset', '0px')
  document.documentElement.style.setProperty('--nav-inset', '0px')
  if (editorScrollEl) {
    editorScrollEl.scrollTop = 0
    editorScrollEl.style.marginBottom = ''
    editorScrollEl.style.paddingBottom = ''
  }
  lastNativeScrollAt = 0
  lastSelectionAutoScrollAt = 0
  isAssistScrolling = false

  setLoadingAttr(true)

  if (editor) {
    replaceDocWithFreshHistory('')
    editor.setEditable(false)
  }

  renderAllToolbarUI()
}

function initEditor() {
  document.documentElement.classList.toggle('android-host', isAndroidHost)

  const bootstrap = readInitialBootstrap()
  const initialLoading = Boolean(bootstrap?.loading)

  if (bootstrap) {
    setLoadingAttr(initialLoading)
    if (bootstrap.theme) {
      applyTheme(bootstrap.theme)
    } else if (!isAndroidHost) {
      applyDarkModeClass(isDarkMode)
      document.documentElement.setAttribute('data-theme-ready', 'true')
    }
    if (bootstrap.toolbarConfigJson) {
      try {
        toolbarConfig = normalizeToolbarConfig(JSON.parse(bootstrap.toolbarConfigJson))
        saveLocalToolbarConfig(toolbarConfig)
      } catch {
        // ignore invalid json
      }
    }
    isReadOnly = Boolean(bootstrap.readOnly)
  } else {
    setLoadingAttr(false)
    applyDarkModeClass(isDarkMode)
    document.documentElement.setAttribute('data-theme-ready', 'true')
  }

  buildLayout()
  if (isAndroidHost) {
    window.addEventListener(
      'scroll',
      () => {
        if (window.scrollY !== 0 || window.scrollX !== 0) {
          window.scrollTo(0, 0)
        }
      },
      { passive: true }
    )
  } else {
    setupVisualViewportSync()
  }

  window.addEventListener('kori:image-preview', (ev) => {
    const src = (ev as CustomEvent<{ src?: string }>).detail?.src
    if (!src) return
    if (window.AndroidBridge?.onImageClick) {
      window.AndroidBridge.onImageClick(src)
    } else {
      openImageLightbox(src)
    }
  })

  window.addEventListener('kori:attachment-open', (ev) => {
    const detail = (ev as CustomEvent<AttachmentItem>).detail
    if (!detail?.src) return
    if (window.AndroidBridge?.onAttachmentOpen) {
      window.AndroidBridge.onAttachmentOpen(detail.src, detail.name || '未命名文件', detail.mime || '')
    } else {
      window.open(detail.src, '_blank')
    }
  })

  window.addEventListener('kori:attachment-selected', () => {
    setEditingActive(true)
    syncNodeSelectionState()
    renderAllToolbarUI()
  })

  window.addEventListener('kori:image-selected-no-kb', () => {
    syncNodeSelectionState()
    setEditingActive(true)
    renderAllToolbarUI()
    emitEditorStateNow(true)
    window.AndroidBridge?.onHideKeyboard?.()
  })

  window.addEventListener('kori:hide-keyboard', () => {
    window.AndroidBridge?.onHideKeyboard?.()
  })

  window.addEventListener('kori:haptic', () => {
    if (window.AndroidBridge?.onHapticFeedback) {
      window.AndroidBridge.onHapticFeedback()
    } else if (typeof navigator.vibrate === 'function') {
      navigator.vibrate(18)
    }
  })

  const initialContent = __PREVIEW_MODE__
    ? PREVIEW_SAMPLE_HTML
    : initialLoading
      ? ''
      : bootstrap?.initialHtml || ''

  editor = new Editor({
    element: editorMountEl,
    editable: !isReadOnly && !initialLoading,
    enableInputRules: false,
    enablePasteRules: false,
    extensions: [
      StarterKit.configure({
        heading: { levels: [1, 2, 3] },
        horizontalRule: false,
      }),
      CustomHorizontalRule,
      Underline,
      TextStyle,
      Color,
      Highlight.configure({ multicolor: true }),
      TextAlign.configure({ types: ['heading', 'paragraph'] }),
      TaskList,
      TaskItem.configure({ nested: true }),
      Link.configure({
        openOnClick: false,
        autolink: false,
        HTMLAttributes: {
          rel: 'noopener noreferrer nofollow',
        },
      }),
      CustomImage.configure({
        inline: false,
        allowBase64: true,
      }),
      FileAttachment,
      Table.configure({
        resizable: false,
      }),
      TableRow,
      TableHeader,
      TableCell,
      TrailingNode,
      Placeholder.configure({
        placeholder: '开始记录你的想法…',
      }),
    ],
    content: initialContent,
    editorProps: {
      handleDOMEvents: {
        dragstart(_view, event) {
          const target = event.target as HTMLElement | null
          if (target?.closest('img, .img-node, .hr-node, .file-attachment-card')) {
            event.preventDefault()
            return true
          }
          return false
        },
        beforeinput(view, event) {
          const inputType = (event as InputEvent).inputType
          if (
            (inputType === 'deleteContentBackward' || inputType === 'deleteContentForward') &&
            view.state.selection instanceof NodeSelection
          ) {
            event.preventDefault()
            view.dispatch(view.state.tr.deleteSelection().scrollIntoView())
            syncNodeSelectionState()
            renderAllToolbarUI()
            return true
          }
          return false
        },
      },
      handleClick(_view, _pos, event) {
        if (isAndroidHost) {
          window.AndroidBridge?.onEditorContentTapped?.()
        } else if (activePanel && activePanel !== 'link') {
          activePanel = null
          renderSubPanel()
          renderMainToolbar()
        }
        const target = event.target as HTMLElement | null
        if (!target) return false

        const anchor = target.closest('a')
        if (anchor && isReadOnly) {
          event.preventDefault()
          const href = anchor.getAttribute('href') || ''
          if (href) {
            if (window.AndroidBridge?.onLinkClick) {
              window.AndroidBridge.onLinkClick(href)
            } else {
              showToast(`链接：${href}`)
            }
          }
          return true
        }
        return false
      },
    },
    onSelectionUpdate() {
      syncNodeSelectionState()
      if (selectedImageInfo || selectedAttachmentInfo || isHrSelected) {
        setEditingActive(true)
      }
      maybeAutoScrollSelectionDown()
      renderAllToolbarUI()
      if (
        isAndroidHost &&
        currentBottomInset > currentNavInset + 16 &&
        editor.state.selection.empty
      ) {
        requestAnimationFrame(() => ensureCaretVisible(false))
      }
    },
    onTransaction({ transaction }) {
      lastTrDocChanged = transaction.docChanged
      renderMainToolbar()
    },
    onUpdate() {
      scheduleNotifyContentChanged()
      scheduleOutlineAndMetrics(false)
      if (isAndroidHost && currentBottomInset > currentNavInset + 16) {
        requestAnimationFrame(() => ensureCaretVisible(false))
      }
    },
    onFocus() {
      if (blurHideTimer !== null) {
        window.clearTimeout(blurHideTimer)
        blurHideTimer = null
      }
      setEditingActive(true)
    },
    onBlur() {
      if (contentChangeTimer !== null) {
        flushContentChanged()
      }
      if (!__PREVIEW_MODE__) {
        if (blurHideTimer !== null) window.clearTimeout(blurHideTimer)
        blurHideTimer = window.setTimeout(() => {
          blurHideTimer = null
          const activeEl = document.activeElement
          const insideToolbar = Boolean(activeEl && toolbarDockEl?.contains(activeEl))
          if (
            !editor.isFocused &&
            !insideToolbar &&
            !activePanel &&
            !isCustomizerOpen &&
            !selectedImageInfo &&
            !selectedAttachmentInfo &&
            !isHrSelected
          ) {
            setEditingActive(false)
          }
        }, 160)
      }
    },
  })

  document.addEventListener('visibilitychange', () => {
    if (document.hidden && contentChangeTimer !== null) {
      flushContentChanged()
    }
  })
  window.addEventListener('pagehide', () => {
    if (contentChangeTimer !== null) {
      flushContentChanged()
    }
  })

  installAndroidSelectionGuard(editor)
  ensureTrailingParagraph()
  attachScrollAndOutlineObservers()

  window.KoriEditor = {
    prepareForNote(bootstrapPayload: EditorBootstrapPayload | string) {
      prepareForNote(bootstrapPayload)
    },
    resetForPool() {
      resetForPool()
    },
    setContent(html: string) {
      setLoadingAttr(false)
      isApplyingExternalContent = true
      try {
        const normalized = html || ''
        if (editor.getHTML() !== normalized) {
          editor.commands.setContent(normalized, false)
        }
      } finally {
        isApplyingExternalContent = false
      }
      ensureTrailingParagraph()
      renderAllToolbarUI()
      scheduleOutlineAndMetrics(true)
    },
    getContent() {
      return editor.getHTML()
    },
    getPlainText() {
      return editor.getText({ blockSeparator: '\n' })
    },
    setReadOnly(readOnly: boolean) {
      setReadOnlyMode(Boolean(readOnly))
    },
    setTheme(theme: EditorTheme) {
      applyTheme(theme)
    },
    setToolbarConfig(configJson: string) {
      try {
        toolbarConfig = normalizeToolbarConfig(JSON.parse(configJson))
        saveLocalToolbarConfig(toolbarConfig)
        renderAllToolbarUI()
        if (isCustomizerOpen) renderCustomizerModal()
      } catch {
        // ignore invalid json
      }
    },
    execCommand(command: RichEditorCommandPayload | string) {
      execNativeCommand(command)
    },
    insertImage(url: string, alt?: string) {
      insertImageUrl(url, alt || '')
    },
    insertImages(urls: string[]) {
      insertImageUrls(urls)
    },
    insertAttachments(files: AttachmentItem[]) {
      insertAttachments(files)
    },
    focusEditor() {
      if (!isReadOnly) {
        resetImageEditableLocks(editor)
        setEditingActive(true)
        editor.chain().focus('end').run()
      }
    },
    blurEditor() {
      activePanel = null
      selectedImageInfo = null
      selectedAttachmentInfo = null
      isHrSelected = false
      cleanupStaleImageDragDom()
      if (contentChangeTimer !== null) {
        flushContentChanged()
      }
      if (editor && editor.state.selection instanceof NodeSelection) {
        const viewAny = editor.view as unknown as {
          lastSelectedViewDesc?: { deselectNode?: () => void }
        }
        viewAny.lastSelectedViewDesc?.deselectNode?.()
        viewAny.lastSelectedViewDesc = undefined
        const collapsePos = Math.min(editor.state.doc.content.size, editor.state.selection.from)
        const tr = editor.state.tr
          .setSelection(TextSelection.near(editor.state.doc.resolve(collapsePos), 1))
          .setMeta('addToHistory', false)
        editor.view.dispatch(tr)
      }
      ;(editor.view.dom as HTMLElement).blur()
      if (document.activeElement instanceof HTMLElement) {
        document.activeElement.blur()
      }
      setEditingActive(false)
      renderAllToolbarUI()
    },
    scrollToTop() {
      editorScrollEl?.scrollTo({ top: 0, behavior: 'smooth' })
    },
    scrollToHeading(index: number) {
      scrollToHeadingByIndex(index)
    },
    scrollToFraction(fraction: number) {
      scrollToFractionImmediate(fraction)
    },
    flush() {
      flushContentChanged()
    },
    openToolbarCustomizer() {
      activePanel = null
      isCustomizerOpen = true
      renderAllToolbarUI()
      renderCustomizerModal()
    },
    setBottomInset(bottomInsetPx: number, navInsetPx?: number) {
      applyNativeBottomInset(bottomInsetPx, navInsetPx)
    },
  }

  renderAllToolbarUI()
  emitEditorState(true)
  scheduleOutlineAndMetrics(true)
  window.AndroidBridge?.onReady?.(bootstrap?.bootstrapId || '')
  if (!initialLoading) {
    notifyFirstPaintReady()
  }
}

initEditor()

import type { IconName } from './icons'

export type ToolId =
  | 'undo'
  | 'redo'
  | 'heading'
  | 'bold'
  | 'italic'
  | 'underline'
  | 'strike'
  | 'textColor'
  | 'highlight'
  | 'align'
  | 'blockquote'
  | 'horizontalRule'
  | 'taskList'
  | 'bulletList'
  | 'orderedList'
  | 'codeBlock'
  | 'image'
  | 'attachment'
  | 'table'
  | 'link'

export interface ToolMeta {
  id: ToolId
  label: string
  shortLabel: string
  group: string
  icon: IconName
}

export const ALL_TOOLS: ToolMeta[] = [
  { id: 'undo', label: '撤销', shortLabel: '撤销', group: '基础排版', icon: 'undo' },
  { id: 'redo', label: '重做', shortLabel: '重做', group: '基础排版', icon: 'redo' },
  { id: 'heading', label: '标题层级', shortLabel: '标题', group: '基础排版', icon: 'heading' },
  { id: 'bold', label: '加粗', shortLabel: '加粗', group: '基础排版', icon: 'bold' },
  { id: 'italic', label: '斜体', shortLabel: '斜体', group: '基础排版', icon: 'italic' },
  { id: 'underline', label: '下划线', shortLabel: '下划线', group: '基础排版', icon: 'underline' },
  { id: 'strike', label: '删除线', shortLabel: '删除线', group: '基础排版', icon: 'strike' },
  { id: 'textColor', label: '字体颜色', shortLabel: '字色', group: '颜色与段落', icon: 'textColor' },
  { id: 'highlight', label: '背景高亮', shortLabel: '高亮', group: '颜色与段落', icon: 'highlight' },
  { id: 'align', label: '对齐方式', shortLabel: '对齐', group: '颜色与段落', icon: 'align' },
  { id: 'blockquote', label: '引用块', shortLabel: '引用', group: '颜色与段落', icon: 'blockquote' },
  { id: 'horizontalRule', label: '分割线', shortLabel: '分割线', group: '颜色与段落', icon: 'horizontalRule' },
  { id: 'taskList', label: '待办清单', shortLabel: '待办', group: '列表与代码', icon: 'taskList' },
  { id: 'bulletList', label: '无序列表', shortLabel: '无序', group: '列表与代码', icon: 'bulletList' },
  { id: 'orderedList', label: '有序列表', shortLabel: '有序', group: '列表与代码', icon: 'orderedList' },
  { id: 'codeBlock', label: '代码块', shortLabel: '代码', group: '列表与代码', icon: 'codeBlock' },
  { id: 'image', label: '插入图片', shortLabel: '图片', group: '图片与附件', icon: 'image' },
  { id: 'attachment', label: '导入附件', shortLabel: '附件', group: '图片与附件', icon: 'attachment' },
  { id: 'table', label: '插入表格', shortLabel: '表格', group: '图片与附件', icon: 'table' },
  { id: 'link', label: '超链接', shortLabel: '链接', group: '图片与附件', icon: 'link' },
]

export const TOOL_MAP: Record<ToolId, ToolMeta> = Object.fromEntries(
  ALL_TOOLS.map((t) => [t.id, t])
) as Record<ToolId, ToolMeta>

export interface ToolbarConfig {
  pinned: ToolId[]
  secondary: ToolId[]
}

export const DEFAULT_TOOLBAR_CONFIG: ToolbarConfig = {
  pinned: [
    'undo',
    'redo',
    'heading',
    'bold',
    'italic',
    'underline',
    'textColor',
    'highlight',
    'taskList',
    'bulletList',
    'image',
  ],
  secondary: [
    'strike',
    'orderedList',
    'align',
    'blockquote',
    'horizontalRule',
    'codeBlock',
    'attachment',
    'table',
    'link',
  ],
}

const VALID_IDS = new Set<string>(ALL_TOOLS.map((t) => t.id))
const STORAGE_KEY = 'korinote_toolbar_config_v1'

export function normalizeToolbarConfig(raw: unknown): ToolbarConfig {
  const seen = new Set<ToolId>()
  const pinned: ToolId[] = []
  const secondary: ToolId[] = []

  if (raw && typeof raw === 'object') {
    const obj = raw as { pinned?: unknown; secondary?: unknown }
    if (Array.isArray(obj.pinned)) {
      for (const id of obj.pinned) {
        if (typeof id === 'string' && VALID_IDS.has(id) && !seen.has(id as ToolId)) {
          seen.add(id as ToolId)
          pinned.push(id as ToolId)
        }
      }
    }
    if (Array.isArray(obj.secondary)) {
      for (const id of obj.secondary) {
        if (typeof id === 'string' && VALID_IDS.has(id) && !seen.has(id as ToolId)) {
          seen.add(id as ToolId)
          secondary.push(id as ToolId)
        }
      }
    }
  }

  // Append any missing tools to their default section
  for (const id of DEFAULT_TOOLBAR_CONFIG.pinned) {
    if (!seen.has(id)) {
      seen.add(id)
      pinned.push(id)
    }
  }
  for (const id of DEFAULT_TOOLBAR_CONFIG.secondary) {
    if (!seen.has(id)) {
      seen.add(id)
      secondary.push(id)
    }
  }

  // Ensure at least 1 tool remains pinned
  if (pinned.length === 0 && secondary.length > 0) {
    const first = secondary.shift()!
    pinned.push(first)
  }

  return { pinned, secondary }
}

export function loadLocalToolbarConfig(): ToolbarConfig {
  try {
    const saved = localStorage.getItem(STORAGE_KEY)
    if (saved) {
      return normalizeToolbarConfig(JSON.parse(saved))
    }
  } catch {
    // ignore storage errors
  }
  return {
    pinned: [...DEFAULT_TOOLBAR_CONFIG.pinned],
    secondary: [...DEFAULT_TOOLBAR_CONFIG.secondary],
  }
}

export function saveLocalToolbarConfig(config: ToolbarConfig): string {
  const json = JSON.stringify(config)
  try {
    localStorage.setItem(STORAGE_KEY, json)
  } catch {
    // ignore storage errors
  }
  return json
}

export interface ColorOption {
  name: string
  value: string | null
  swatch: string
}

export const TEXT_COLORS: ColorOption[] = [
  { name: '默认', value: null, swatch: 'default' },
  { name: '红色', value: '#ef4444', swatch: '#ef4444' },
  { name: '橙色', value: '#f97316', swatch: '#f97316' },
  { name: '琥珀', value: '#eab308', swatch: '#eab308' },
  { name: '绿色', value: '#22c55e', swatch: '#22c55e' },
  { name: '青色', value: '#06b6d4', swatch: '#06b6d4' },
  { name: '蓝色', value: '#3b82f6', swatch: '#3b82f6' },
  { name: '紫色', value: '#a855f7', swatch: '#a855f7' },
  { name: '灰色', value: '#9ca3af', swatch: '#9ca3af' },
]

export const HIGHLIGHT_COLORS: ColorOption[] = [
  { name: '无高亮', value: null, swatch: 'none' },
  { name: '暖黄', value: 'rgba(250, 204, 21, 0.34)', swatch: '#facc15' },
  { name: '薄荷', value: 'rgba(52, 211, 153, 0.30)', swatch: '#34d399' },
  { name: '天蓝', value: 'rgba(56, 189, 248, 0.30)', swatch: '#38bdf8' },
  { name: '浅紫', value: 'rgba(192, 132, 252, 0.30)', swatch: '#c084fc' },
  { name: '柔粉', value: 'rgba(251, 113, 133, 0.30)', swatch: '#fb7185' },
  { name: '柔橙', value: 'rgba(251, 146, 60, 0.30)', swatch: '#fb923c' },
  { name: '浅灰', value: 'rgba(156, 163, 175, 0.28)', swatch: '#9ca3af' },
]

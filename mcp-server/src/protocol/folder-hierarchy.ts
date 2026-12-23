import { DEFAULT_FOLDER_COLOR, type FolderEntity } from './types.js'

/**
 * Named folder color presets matching Color.kt (toArgb().toLong() signed 32-bit Int).
 */
export const FOLDER_COLOR_PRESETS: Record<string, number> = {
  default: DEFAULT_FOLDER_COLOR,
  red: -2614432, // 0xFFD81B60 as signed Int32
  orange: -765666, // 0xFFF4511E
  yellow: -141259, // 0xFFFDD835
  green: -12345273, // 0xFF43A047
  cyan: -16742021, // 0xFF00897B
  blue: -16540699, // 0xFF039BE5
  purple: -10603087, // 0xFF5E35B1
}

export function resolveFolderColorValue(
  color?: string | number | null
): number {
  if (color === undefined || color === null || color === '') {
    return DEFAULT_FOLDER_COLOR
  }
  if (typeof color === 'number' && Number.isFinite(color)) {
    return Math.trunc(color)
  }
  const normalized = String(color).trim().toLowerCase()
  if (normalized in FOLDER_COLOR_PRESETS) {
    return FOLDER_COLOR_PRESETS[normalized]
  }
  // Support #RRGGBB or #AARRGGBB hex strings
  const hexMatch = /^#([0-9a-f]{6}|[0-9a-f]{8})$/i.exec(normalized)
  if (hexMatch) {
    const raw = hexMatch[1]
    const argbHex = raw.length === 6 ? `ff${raw}` : raw
    const unsigned = parseInt(argbHex, 16) >>> 0
    return unsigned > 0x7fffffff ? unsigned - 0x100000000 : unsigned
  }
  throw new Error(
    `Invalid folder color "${color}". Use a preset name (${Object.keys(FOLDER_COLOR_PRESETS).join(', ')}), a #RRGGBB hex string, or an integer colorValue.`
  )
}

/**
 * Exact match to canAssignParentFolder() in FolderHierarchy.kt.
 * Strictly enforces max 2-level folder hierarchy.
 */
export function canAssignParentFolder(
  folderId: string,
  candidateParentId: string | null | undefined,
  allFolders: FolderEntity[]
): boolean {
  const normalizedParentId = candidateParentId?.trim() || null
  if (!normalizedParentId) return true
  if (folderId.trim().length > 0 && normalizedParentId === folderId) return false
  // If this folder already has children, it cannot become a child (would create 3 levels)
  if (
    folderId.trim().length > 0 &&
    allFolders.some((f) => f.parentId === folderId)
  ) {
    return false
  }
  const candidate = allFolders.find((f) => f.id === normalizedParentId)
  if (!candidate) return false
  // Candidate parent must itself be a top-level folder
  return !candidate.parentId || candidate.parentId.trim().length === 0
}

/**
 * Exact match to sanitizeTwoLevelFolders() in FolderHierarchy.kt.
 */
export function sanitizeTwoLevelFolders(folders: FolderEntity[]): FolderEntity[] {
  if (folders.length === 0) return []
  const byId = new Map(folders.map((f) => [f.id, f]))
  return folders.map((folder) => {
    const pid = folder.parentId?.trim() || null
    if (!pid) {
      return folder.parentId !== null ? { ...folder, parentId: null } : folder
    }
    const parent = byId.get(pid)
    const valid =
      parent !== undefined &&
      parent.id !== folder.id &&
      (!parent.parentId || parent.parentId.trim().length === 0)
    return valid ? folder : { ...folder, parentId: null }
  })
}

export function formatFolderPath(
  folderId: string | null | undefined,
  allFolders: FolderEntity[],
  uncategorizedLabel = '未分类'
): string {
  if (!folderId || folderId.trim().length === 0) return uncategorizedLabel
  const folder = allFolders.find((f) => f.id === folderId)
  if (!folder) return uncategorizedLabel
  const pid = folder.parentId?.trim()
  if (!pid) return folder.name
  const parent = allFolders.find((f) => f.id === pid)
  if (!parent) return folder.name
  return `${parent.name} / ${folder.name}`
}

export function collectFolderAndSubfolderIds(
  folderId: string,
  allFolders: FolderEntity[],
  includeSubfolders: boolean
): Set<string> {
  const result = new Set<string>([folderId])
  if (includeSubfolders) {
    for (const folder of allFolders) {
      if (folder.parentId === folderId) {
        result.add(folder.id)
      }
    }
  }
  return result
}

/**
 * Exact match to computeExcludedFolderIds() in FolderHierarchy.kt.
 * A folder is excluded from "All" if it has excludeFromAll=true OR its top-level parent has excludeFromAll=true.
 */
export function computeExcludedFolderIds(allFolders: FolderEntity[]): Set<string> {
  const excludedParents = new Set<string>()
  const excluded = new Set<string>()
  for (const folder of allFolders) {
    if (folder.excludeFromAll) {
      excluded.add(folder.id)
      if (!folder.parentId || folder.parentId.trim().length === 0) {
        excludedParents.add(folder.id)
      }
    }
  }
  if (excludedParents.size > 0) {
    for (const folder of allFolders) {
      const pid = folder.parentId?.trim()
      if (pid && excludedParents.has(pid)) {
        excluded.add(folder.id)
      }
    }
  }
  return excluded
}

export interface FolderTreeItem {
  id: string
  name: string
  parentId: string | null
  path: string
  colorValue: number
  isStarred: boolean
  excludeFromAll: boolean
  effectiveExcludeFromAll: boolean
  sortOrder: number
  createdAt: string
  directNoteCount: number
  totalNoteCount: number
  children: Array<{
    id: string
    name: string
    parentId: string
    path: string
    colorValue: number
    isStarred: boolean
    excludeFromAll: boolean
    effectiveExcludeFromAll: boolean
    sortOrder: number
    createdAt: string
    directNoteCount: number
  }>
}

export function buildFolderTree(
  folders: FolderEntity[],
  directNoteCountByFolderId: Map<string, number>
): FolderTreeItem[] {
  const sanitized = sanitizeTwoLevelFolders(folders)
  const sortFolders = (a: FolderEntity, b: FolderEntity) => {
    if (a.isStarred !== b.isStarred) return a.isStarred ? -1 : 1
    if (a.sortOrder !== b.sortOrder) return a.sortOrder - b.sortOrder
    return a.name.localeCompare(b.name)
  }

  const topLevel = sanitized
    .filter((f) => !f.parentId)
    .sort(sortFolders)
  const childrenByParent = new Map<string, FolderEntity[]>()
  for (const f of sanitized) {
    if (f.parentId) {
      const list = childrenByParent.get(f.parentId) ?? []
      list.push(f)
      childrenByParent.set(f.parentId, list)
    }
  }

  return topLevel.map((parent) => {
    const parentExcluded = Boolean(parent.excludeFromAll)
    const kids = (childrenByParent.get(parent.id) ?? []).sort(sortFolders)
    const directCount = directNoteCountByFolderId.get(parent.id) ?? 0
    const childItems = kids.map((child) => {
      const childExcluded = Boolean(child.excludeFromAll)
      return {
        id: child.id,
        name: child.name,
        parentId: parent.id,
        path: `${parent.name} / ${child.name}`,
        colorValue: child.colorValue,
        isStarred: child.isStarred,
        excludeFromAll: childExcluded,
        effectiveExcludeFromAll: childExcluded || parentExcluded,
        sortOrder: child.sortOrder,
        createdAt: child.createdAt,
        directNoteCount: directNoteCountByFolderId.get(child.id) ?? 0,
      }
    })
    const totalCount =
      directCount + childItems.reduce((sum, c) => sum + c.directNoteCount, 0)
    return {
      id: parent.id,
      name: parent.name,
      parentId: null,
      path: parent.name,
      colorValue: parent.colorValue,
      isStarred: parent.isStarred,
      excludeFromAll: parentExcluded,
      effectiveExcludeFromAll: parentExcluded,
      sortOrder: parent.sortOrder,
      createdAt: parent.createdAt,
      directNoteCount: directCount,
      totalNoteCount: totalCount,
      children: childItems,
    }
  })
}

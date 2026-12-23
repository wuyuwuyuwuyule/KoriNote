package org.yangdai.kori.domain.model

import androidx.compose.runtime.Immutable
import org.yangdai.kori.data.local.dao.FolderDao.FolderWithNoteCount
import org.yangdai.kori.data.local.entity.FolderEntity

/**
 * 删除包含子文件夹的父文件夹时的处理方式
 */
enum class FolderDeleteMode {
    /** 仅解散分组：子文件夹升回顶层，父文件夹直属笔记变为未分类，不丢失笔记 */
    DISSOLVE_GROUP,

    /** 连同子文件夹一起移入回收站：父文件夹与所有子文件夹的笔记全部软删除移入回收站 */
    MOVE_ALL_TO_TRASH
}

/**
 * 顶层文件夹节点（最多两级目录结构）
 */
@Immutable
data class FolderTreeNode(
    val parent: FolderWithNoteCount,
    val children: List<FolderWithNoteCount> = emptyList()
) {
    val folder: FolderEntity
        get() = parent.folder

    val directNoteCount: Int
        get() = parent.noteCount

    val totalNoteCount: Int
        get() = parent.noteCount + children.sumOf { it.noteCount }

    val hasChildren: Boolean
        get() = children.isNotEmpty()
}

/**
 * 用于弹窗选择器或管理列表的扁平化两级文件夹条目
 */
@Immutable
data class FlatFolderItem(
    val item: FolderWithNoteCount,
    val isSubFolder: Boolean,
    val parentName: String? = null,
    val totalNoteCount: Int = item.noteCount,
    val childCount: Int = 0,
    val isParentExcludedFromAll: Boolean = false
) {
    val folder: FolderEntity
        get() = item.folder

    val isEffectivelyExcludedFromAll: Boolean
        get() = folder.excludeFromAll || (isSubFolder && isParentExcludedFromAll)
}

/**
 * 顶层文件夹内当前选中的二级子目录筛选态
 */
@Immutable
sealed interface SubFolderSelection {
    /** 查看父文件夹及所有子文件夹汇总笔记 */
    data object All : SubFolderSelection

    /** 仅查看直接放在父文件夹下的笔记（未归入具体子文件夹） */
    data object DirectOnly : SubFolderSelection

    /** 仅查看指定子文件夹下的笔记 */
    data class SubFolder(val folderId: String) : SubFolderSelection
}

/**
 * 将扁平的文件夹列表组装为严格两级的树形结构。
 * 若出现孤儿（parentId 指向不存在的文件夹或指向另一个子文件夹），安全回退为顶层文件夹，防止数据不可见。
 */
fun buildFolderHierarchy(folders: List<FolderWithNoteCount>): List<FolderTreeNode> {
    if (folders.isEmpty()) return emptyList()

    val byId = folders.associateBy { it.folder.id }
    val validTopLevelIds = LinkedHashSet<String>()
    for (entry in folders) {
        val pid = entry.folder.parentId?.takeIf { it.isNotBlank() }
        val parent = pid?.let { byId[it]?.folder }
        val isTrueChild = parent != null && parent.id != entry.folder.id && parent.parentId.isNullOrBlank()
        if (!isTrueChild) {
            validTopLevelIds.add(entry.folder.id)
        }
    }

    val childrenMap = LinkedHashMap<String, MutableList<FolderWithNoteCount>>()
    for (entry in folders) {
        if (entry.folder.id !in validTopLevelIds) {
            val pid = entry.folder.parentId!!
            childrenMap.getOrPut(pid) { mutableListOf() }.add(entry)
        }
    }

    return folders
        .filter { it.folder.id in validTopLevelIds }
        .map { top ->
            FolderTreeNode(
                parent = top,
                children = childrenMap[top.folder.id].orEmpty()
            )
        }
}

/**
 * 将两级文件夹结构扁平化为有序展示列表（父文件夹紧跟其子文件夹）。
 */
fun flattenFolderHierarchy(folders: List<FolderWithNoteCount>): List<FlatFolderItem> {
    val tree = buildFolderHierarchy(folders)
    val result = ArrayList<FlatFolderItem>(folders.size)
    for (node in tree) {
        result.add(
            FlatFolderItem(
                item = node.parent,
                isSubFolder = false,
                parentName = null,
                totalNoteCount = node.totalNoteCount,
                childCount = node.children.size
            )
        )
        for (child in node.children) {
            result.add(
                FlatFolderItem(
                    item = child,
                    isSubFolder = true,
                    parentName = node.folder.name,
                    totalNoteCount = child.noteCount,
                    childCount = 0,
                    isParentExcludedFromAll = node.folder.excludeFromAll
                )
            )
        }
    }
    return result
}

/**
 * 判断是否允许将 [folderId] 设为 [candidateParentId] 的子文件夹（严格保证最多两级）。
 */
fun canAssignParentFolder(
    folderId: String,
    candidateParentId: String?,
    allFolders: List<FolderEntity>
): Boolean {
    val normalizedParentId = candidateParentId?.takeIf { it.isNotBlank() } ?: return true
    if (folderId.isNotBlank() && normalizedParentId == folderId) return false
    // 如果当前文件夹已经拥有子文件夹，则不能再降级为子文件夹（否则会变成三级）
    if (folderId.isNotBlank() && allFolders.any { it.parentId == folderId }) return false
    val candidate = allFolders.firstOrNull { it.id == normalizedParentId } ?: return false
    // 目标父文件夹本身必须是顶层文件夹
    return candidate.parentId.isNullOrBlank()
}

/**
 * 列出可作为 [editingFolderId] 父文件夹的候选顶层文件夹列表。
 */
fun eligibleParentFoldersFor(
    editingFolderId: String,
    allFolders: List<FolderEntity>
): List<FolderEntity> {
    if (editingFolderId.isNotBlank() && allFolders.any { it.parentId == editingFolderId }) {
        return emptyList()
    }
    return allFolders.filter { candidate ->
        candidate.parentId.isNullOrBlank() && candidate.id != editingFolderId
    }
}

/**
 * 格式化文件夹完整路径，例如「游戏记录 / RPG」或「游戏记录」。
 */
fun formatFolderPath(
    folderId: String?,
    allFolders: List<FolderEntity>,
    uncategorizedLabel: String
): String {
    if (folderId.isNullOrBlank()) return uncategorizedLabel
    val folder = allFolders.firstOrNull { it.id == folderId } ?: return uncategorizedLabel
    val pid = folder.parentId?.takeIf { it.isNotBlank() } ?: return folder.name
    val parent = allFolders.firstOrNull { it.id == pid } ?: return folder.name
    return "${parent.name} / ${folder.name}"
}

/**
 * 规范化导入或同步后的文件夹列表，消除自引用、断链和超过两级的嵌套。
 */
fun sanitizeTwoLevelFolders(folders: List<FolderEntity>): List<FolderEntity> {
    if (folders.isEmpty()) return emptyList()
    val byId = folders.associateBy { it.id }
    return folders.map { folder ->
        val pid = folder.parentId?.takeIf { it.isNotBlank() }
        if (pid == null) {
            if (folder.parentId != null) folder.copy(parentId = null) else folder
        } else {
            val parent = byId[pid]
            val valid = parent != null && parent.id != folder.id && parent.parentId.isNullOrBlank()
            if (valid) folder else folder.copy(parentId = null)
        }
    }
}

/**
 * 计算在「全部」列表与桌面小组件中需要隐藏的文件夹 ID 集合。
 * 规则：
 * - 自身开启 excludeFromAll 的文件夹（顶层或子文件夹）
 * - 父文件夹开启 excludeFromAll 的所有子文件夹（自动继承）
 */
fun computeExcludedFolderIds(folders: List<FolderEntity>): Set<String> {
    if (folders.isEmpty()) return emptySet()
    val excludedParents = HashSet<String>()
    val excluded = HashSet<String>()
    for (folder in folders) {
        if (folder.excludeFromAll) {
            excluded.add(folder.id)
            if (folder.parentId.isNullOrBlank()) {
                excludedParents.add(folder.id)
            }
        }
    }
    if (excludedParents.isNotEmpty()) {
        for (folder in folders) {
            val pid = folder.parentId?.takeIf { it.isNotBlank() }
            if (pid != null && pid in excludedParents) {
                excluded.add(folder.id)
            }
        }
    }
    return excluded
}

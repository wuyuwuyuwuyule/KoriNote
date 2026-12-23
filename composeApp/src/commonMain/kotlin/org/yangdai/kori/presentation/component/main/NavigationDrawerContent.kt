package org.yangdai.kori.presentation.component.main

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.DriveFileMove
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.outlined.CloudDone
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.CloudSync
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.DriveFileRenameOutline
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.FolderOff
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material.icons.outlined.TaskAlt
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.fastForEach
import kori.composeapp.generated.resources.Res
import kori.composeapp.generated.resources.all_content
import kori.composeapp.generated.resources.delete
import kori.composeapp.generated.resources.exclude_from_all_inherited_hint
import kori.composeapp.generated.resources.exclude_from_all_title
import kori.composeapp.generated.resources.lock
import kori.composeapp.generated.resources.manage_folders
import kori.composeapp.generated.resources.move_to_top_level
import kori.composeapp.generated.resources.new_folder
import kori.composeapp.generated.resources.new_subfolder
import kori.composeapp.generated.resources.pin_folder
import kori.composeapp.generated.resources.recently_deleted
import kori.composeapp.generated.resources.rename
import kori.composeapp.generated.resources.settings
import kori.composeapp.generated.resources.show_in_all_action
import kori.composeapp.generated.resources.todo_list_title
import kori.composeapp.generated.resources.uncategorized
import kori.composeapp.generated.resources.unpin_folder
import kori.composeapp.generated.resources.cloud_sync
import kori.composeapp.generated.resources.webdav_never_synced
import kori.composeapp.generated.resources.webdav_not_configured
import kori.composeapp.generated.resources.webdav_sync_now
import kori.composeapp.generated.resources.webdav_syncing
import kori.composeapp.generated.resources.webdav_waiting_wifi
import org.jetbrains.compose.resources.stringResource
import org.yangdai.kori.data.local.dao.FolderDao.FolderWithNoteCount
import org.yangdai.kori.data.local.entity.FolderEntity
import org.yangdai.kori.data.local.entity.defaultFolderColor
import org.yangdai.kori.data.sync.CloudSyncConfig
import org.yangdai.kori.data.sync.SyncStatus
import org.yangdai.kori.data.sync.SyncUiState
import org.yangdai.kori.domain.model.FolderTreeNode
import org.yangdai.kori.domain.model.SubFolderSelection
import org.yangdai.kori.presentation.component.TooltipIconButton
import org.yangdai.kori.presentation.component.setting.detail.formatSyncRelativeTime
import org.yangdai.kori.presentation.navigation.Screen
import org.yangdai.kori.presentation.theme.rememberPinAccentColor

private val PinYellowColor: Color
    @Composable get() = rememberPinAccentColor()

/**
 * 抽屉状态数据类，用于统一管理抽屉中需要显示的所有数据
 */
@Stable
data class DrawerState(
    val allNotesCount: Int = 0,
    val uncategorizedNotesCount: Int = 0,
    val activeTodosCount: Int = 0,
    val trashNotesCount: Int = 0,
    val foldersWithNoteCounts: List<FolderWithNoteCount> = emptyList(),
    val folderHierarchy: List<FolderTreeNode> = emptyList(),
    val selectedSubFolderByParent: Map<String, SubFolderSelection> = emptyMap(),
    val selectedItem: DrawerItem = DrawerItem.AllNotes,
    val isAppProtected: Boolean = false,
    val isCloudSyncSupported: Boolean = false,
    val cloudSyncConfig: CloudSyncConfig = CloudSyncConfig(),
    val cloudSyncState: SyncUiState = SyncUiState()
)

@Immutable
sealed class DrawerItem(val id: String) {
    data object AllNotes : DrawerItem("all_notes")
    data object Uncategorized : DrawerItem("uncategorized")
    data object Todo : DrawerItem("todo")
    data object Trash : DrawerItem("trash")
    data class Folder(val folder: FolderEntity) : DrawerItem(folder.id)

    companion object {
        val Saver: Saver<DrawerItem, Any> = listSaver(
            save = { drawerItem ->
                when (drawerItem) {
                    is AllNotes -> listOf("AllNotes")
                    is Uncategorized -> listOf("Uncategorized")
                    is Todo -> listOf("Todo")
                    is Trash -> listOf("Trash")
                    is Folder -> listOf(
                        "Folder",
                        drawerItem.folder.id,
                        drawerItem.folder.name,
                        drawerItem.folder.colorValue,
                        drawerItem.folder.createdAt,
                        drawerItem.folder.isStarred,
                        drawerItem.folder.sortOrder,
                        drawerItem.folder.parentId ?: "",
                        drawerItem.folder.excludeFromAll
                    )
                }
            },
            restore = { state ->
                when (state[0]) {
                    "AllNotes" -> AllNotes
                    "Uncategorized" -> Uncategorized
                    "Todo" -> Todo
                    "Trash" -> Trash
                    "Folder" -> Folder(
                        FolderEntity(
                            id = state[1] as String,
                            name = state[2] as String,
                            colorValue = (state[3] as Number).toLong(),
                            createdAt = state[4] as String,
                            isStarred = (state.getOrNull(5) as? Boolean) ?: false,
                            sortOrder = (state.getOrNull(6) as? Number)?.toInt() ?: 0,
                            parentId = (state.getOrNull(7) as? String)?.takeIf { it.isNotBlank() },
                            excludeFromAll = (state.getOrNull(8) as? Boolean) ?: false
                        )
                    )

                    else -> AllNotes
                }
            }
        )
    }
}

@Composable
private fun DrawerRowItem(
    icon: ImageVector,
    iconTint: Color,
    label: String,
    count: Int?,
    isSelected: Boolean,
    isPinned: Boolean = false,
    isExcludedFromAll: Boolean = false,
    isIndented: Boolean = false,
    hasExpandChevron: Boolean = false,
    isExpanded: Boolean = false,
    onToggleExpand: (() -> Unit)? = null,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null
) {
    val selectedBg = MaterialTheme.colorScheme.surfaceContainerHigh
    val shape = RoundedCornerShape(14.dp)
    val contentColor = if (isSelected) {
        MaterialTheme.colorScheme.onSurface
    } else {
        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.88f)
    }
    val countColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f)
    val chevronRotation by animateFloatAsState(
        targetValue = if (isExpanded) 90f else 0f,
        animationSpec = tween(durationMillis = 180),
        label = "drawerChevronRotation"
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(
                start = if (isIndented) 30.dp else 12.dp,
                end = 12.dp,
                top = 2.dp,
                bottom = 2.dp
            )
            .height(if (isIndented) 44.dp else 48.dp)
            .clip(shape)
            .background(if (isSelected) selectedBg else Color.Transparent)
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            )
            .padding(start = 14.dp, end = if (hasExpandChevron) 4.dp else 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = iconTint,
            modifier = Modifier.size(if (isIndented) 19.dp else 21.dp)
        )
        Spacer(Modifier.width(if (isIndented) 12.dp else 14.dp))
        Text(
            text = label,
            style = if (isIndented) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.bodyLarge,
            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
            color = contentColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        if (isExcludedFromAll) {
            Icon(
                imageVector = Icons.Outlined.VisibilityOff,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.58f),
                modifier = Modifier
                    .padding(end = 6.dp)
                    .size(14.dp)
            )
        }
        if (isPinned) {
            Icon(
                imageVector = Icons.Default.PushPin,
                contentDescription = null,
                tint = PinYellowColor,
                modifier = Modifier
                    .padding(end = 6.dp)
                    .size(14.dp)
                    .rotate(42f)
            )
        }
        if (count != null) {
            Text(
                text = count.toString(),
                style = MaterialTheme.typography.labelLarge,
                color = countColor,
                maxLines = 1
            )
        }
        if (hasExpandChevron && onToggleExpand != null) {
            IconButton(
                onClick = onToggleExpand,
                modifier = Modifier.size(34.dp)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .size(19.dp)
                        .rotate(chevronRotation)
                )
            }
        }
    }
}

@Composable
fun NavigationDrawerContent(
    drawerState: DrawerState,
    showCloseButton: Boolean = true,
    onCloseClick: () -> Unit = {},
    onCreateFolderClick: () -> Unit = {},
    onCreateSubFolderClick: (FolderEntity) -> Unit = {},
    onMoveFolderToTopLevel: (FolderEntity) -> Unit = {},
    onTogglePinFolder: (FolderEntity) -> Unit = {},
    onToggleExcludeFromAll: (FolderEntity) -> Unit = {},
    onRenameFolder: (FolderEntity) -> Unit = {},
    onDeleteFolder: (FolderEntity) -> Unit = {},
    onSyncNowClick: () -> Unit = {},
    onOpenSyncSettings: () -> Unit = {},
    onLockClick: () -> Unit,
    navigateToScreen: (Screen) -> Unit,
    onItemClick: (DrawerItem) -> Unit,
    onTopFolderClick: (FolderEntity) -> Unit = { onItemClick(DrawerItem.Folder(it)) },
    onSubFolderClick: (parent: FolderEntity, child: FolderEntity) -> Unit = { _, child ->
        onItemClick(DrawerItem.Folder(child))
    }
) {
    val haptic = LocalHapticFeedback.current
    val expandedParentIds = remember { mutableStateMapOf<String, Boolean>() }

    Column(
        modifier = Modifier
            .verticalScroll(rememberScrollState())
            .padding(top = 6.dp)
    ) {
        // Xiaomi-style minimalist header: top-left ×, top-right New Folder + Settings
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (showCloseButton) {
                IconButton(onClick = onCloseClick) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Spacer(Modifier.weight(1f))
            if (drawerState.isAppProtected) {
                TooltipIconButton(
                    hint = stringResource(Res.string.lock),
                    icon = Icons.Outlined.Lock,
                    onClick = onLockClick
                )
            }
            TooltipIconButton(
                hint = stringResource(Res.string.new_folder),
                icon = Icons.Outlined.CreateNewFolder,
                onClick = onCreateFolderClick
            )
            TooltipIconButton(
                hint = stringResource(Res.string.settings),
                icon = Icons.Outlined.Settings,
                onClick = { navigateToScreen(Screen.Settings) }
            )
        }

        Spacer(Modifier.height(4.dp))

        // Top section: 全部内容, 未分类, 最近删除
        DrawerRowItem(
            icon = Icons.Outlined.Description,
            iconTint = if (drawerState.selectedItem == DrawerItem.AllNotes) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
            label = stringResource(Res.string.all_content),
            count = drawerState.allNotesCount,
            isSelected = drawerState.selectedItem == DrawerItem.AllNotes,
            onClick = { onItemClick(DrawerItem.AllNotes) }
        )

        DrawerRowItem(
            icon = Icons.Outlined.FolderOff,
            iconTint = if (drawerState.selectedItem == DrawerItem.Uncategorized) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
            label = stringResource(Res.string.uncategorized),
            count = drawerState.uncategorizedNotesCount,
            isSelected = drawerState.selectedItem == DrawerItem.Uncategorized,
            onClick = { onItemClick(DrawerItem.Uncategorized) }
        )

        DrawerRowItem(
            icon = Icons.Outlined.TaskAlt,
            iconTint = if (drawerState.selectedItem == DrawerItem.Todo) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
            label = stringResource(Res.string.todo_list_title),
            count = drawerState.activeTodosCount,
            isSelected = drawerState.selectedItem == DrawerItem.Todo,
            onClick = { onItemClick(DrawerItem.Todo) }
        )

        DrawerRowItem(
            icon = Icons.Outlined.DeleteOutline,
            iconTint = if (drawerState.selectedItem == DrawerItem.Trash) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
            label = stringResource(Res.string.recently_deleted),
            count = drawerState.trashNotesCount,
            isSelected = drawerState.selectedItem == DrawerItem.Trash,
            onClick = { onItemClick(DrawerItem.Trash) }
        )

        // Thin solid divider
        HorizontalDivider(
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
            thickness = 0.6.dp,
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
        )

        // Two-level collapsible list of custom folders
        drawerState.folderHierarchy.fastForEach { node ->
            val folder = node.folder
            val activeSubSelection = drawerState.selectedSubFolderByParent[folder.id] ?: SubFolderSelection.All
            val isParentSelected = drawerState.selectedItem.id == folder.id &&
                (!node.hasChildren || activeSubSelection !is SubFolderSelection.SubFolder)
            val isChildActive = drawerState.selectedItem.id == folder.id &&
                activeSubSelection is SubFolderSelection.SubFolder
            val isExpanded = expandedParentIds[folder.id] ?: isChildActive

            key(folder.id) {
                var showFolderMenu by remember { mutableStateOf(false) }
                val tint = when {
                    folder.colorValue != defaultFolderColor -> Color(folder.colorValue)
                    isParentSelected -> MaterialTheme.colorScheme.primary
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                }
                Box {
                    DrawerRowItem(
                        icon = if (isParentSelected || isExpanded) Icons.Outlined.FolderOpen else Icons.Outlined.Folder,
                        iconTint = tint,
                        label = folder.name,
                        count = node.totalNoteCount,
                        isSelected = isParentSelected,
                        isPinned = folder.isStarred,
                        isExcludedFromAll = folder.excludeFromAll,
                        hasExpandChevron = node.hasChildren,
                        isExpanded = isExpanded,
                        onToggleExpand = if (node.hasChildren) {
                            { expandedParentIds[folder.id] = !isExpanded }
                        } else {
                            null
                        },
                        onClick = { onTopFolderClick(folder) },
                        onLongClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            showFolderMenu = true
                        }
                    )

                    DropdownMenu(
                        expanded = showFolderMenu,
                        onDismissRequest = { showFolderMenu = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text(stringResource(Res.string.new_subfolder)) },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Outlined.CreateNewFolder,
                                    contentDescription = null
                                )
                            },
                            onClick = {
                                showFolderMenu = false
                                expandedParentIds[folder.id] = true
                                onCreateSubFolderClick(folder)
                            }
                        )
                        DropdownMenuItem(
                            text = {
                                Text(
                                    stringResource(
                                        if (folder.isStarred) Res.string.unpin_folder
                                        else Res.string.pin_folder
                                    )
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = if (folder.isStarred) Icons.Default.PushPin else Icons.Outlined.PushPin,
                                    contentDescription = null,
                                    tint = if (folder.isStarred) PinYellowColor else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            },
                            onClick = {
                                showFolderMenu = false
                                onTogglePinFolder(folder)
                            }
                        )
                        DropdownMenuItem(
                            text = {
                                Text(
                                    stringResource(
                                        if (folder.excludeFromAll) Res.string.show_in_all_action
                                        else Res.string.exclude_from_all_title
                                    )
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = if (folder.excludeFromAll) Icons.Outlined.Visibility else Icons.Outlined.VisibilityOff,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            },
                            onClick = {
                                showFolderMenu = false
                                onToggleExcludeFromAll(folder)
                            }
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(Res.string.rename)) },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Outlined.DriveFileRenameOutline,
                                    contentDescription = null
                                )
                            },
                            onClick = {
                                showFolderMenu = false
                                onRenameFolder(folder)
                            }
                        )
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = stringResource(Res.string.delete),
                                    color = MaterialTheme.colorScheme.error
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Outlined.DeleteOutline,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.error
                                )
                            },
                            onClick = {
                                showFolderMenu = false
                                onDeleteFolder(folder)
                            }
                        )
                    }
                }

                if (node.hasChildren) {
                    AnimatedVisibility(
                        visible = isExpanded,
                        enter = expandVertically(tween(180)) + fadeIn(tween(150)),
                        exit = shrinkVertically(tween(160)) + fadeOut(tween(120))
                    ) {
                        Column {
                            node.children.fastForEach { childEntry ->
                                val child = childEntry.folder
                                val isSelectedChild = drawerState.selectedItem.id == folder.id &&
                                    (activeSubSelection as? SubFolderSelection.SubFolder)?.folderId == child.id
                                key(child.id) {
                                    var showChildMenu by remember { mutableStateOf(false) }
                                    val childTint = when {
                                        child.colorValue != defaultFolderColor -> Color(child.colorValue)
                                        isSelectedChild -> MaterialTheme.colorScheme.primary
                                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                                    }
                                    Box {
                                        DrawerRowItem(
                                            icon = if (isSelectedChild) Icons.Outlined.FolderOpen else Icons.Outlined.Folder,
                                            iconTint = childTint,
                                            label = child.name,
                                            count = childEntry.noteCount,
                                            isSelected = isSelectedChild,
                                            isPinned = child.isStarred,
                                            isExcludedFromAll = child.excludeFromAll || folder.excludeFromAll,
                                            isIndented = true,
                                            onClick = { onSubFolderClick(folder, child) },
                                            onLongClick = {
                                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                showChildMenu = true
                                            }
                                        )

                                        DropdownMenu(
                                            expanded = showChildMenu,
                                            onDismissRequest = { showChildMenu = false }
                                        ) {
                                            DropdownMenuItem(
                                                text = {
                                                    Text(
                                                        stringResource(
                                                            if (child.isStarred) Res.string.unpin_folder
                                                            else Res.string.pin_folder
                                                        )
                                                    )
                                                },
                                                leadingIcon = {
                                                    Icon(
                                                        imageVector = if (child.isStarred) Icons.Default.PushPin else Icons.Outlined.PushPin,
                                                        contentDescription = null,
                                                        tint = if (child.isStarred) PinYellowColor else MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                },
                                                onClick = {
                                                    showChildMenu = false
                                                    onTogglePinFolder(child)
                                                }
                                            )
                                            if (folder.excludeFromAll) {
                                                DropdownMenuItem(
                                                    enabled = false,
                                                    text = {
                                                        Text(
                                                            text = stringResource(Res.string.exclude_from_all_inherited_hint),
                                                            maxLines = 2,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                    },
                                                    leadingIcon = {
                                                        Icon(
                                                            imageVector = Icons.Outlined.VisibilityOff,
                                                            contentDescription = null
                                                        )
                                                    },
                                                    onClick = {}
                                                )
                                            } else {
                                                DropdownMenuItem(
                                                    text = {
                                                        Text(
                                                            stringResource(
                                                                if (child.excludeFromAll) Res.string.show_in_all_action
                                                                else Res.string.exclude_from_all_title
                                                            )
                                                        )
                                                    },
                                                    leadingIcon = {
                                                        Icon(
                                                            imageVector = if (child.excludeFromAll) Icons.Outlined.Visibility else Icons.Outlined.VisibilityOff,
                                                            contentDescription = null,
                                                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                                                        )
                                                    },
                                                    onClick = {
                                                        showChildMenu = false
                                                        onToggleExcludeFromAll(child)
                                                    }
                                                )
                                            }
                                            DropdownMenuItem(
                                                text = { Text(stringResource(Res.string.rename)) },
                                                leadingIcon = {
                                                    Icon(
                                                        imageVector = Icons.Outlined.DriveFileRenameOutline,
                                                        contentDescription = null
                                                    )
                                                },
                                                onClick = {
                                                    showChildMenu = false
                                                    onRenameFolder(child)
                                                }
                                            )
                                            DropdownMenuItem(
                                                text = { Text(stringResource(Res.string.move_to_top_level)) },
                                                leadingIcon = {
                                                    Icon(
                                                        imageVector = Icons.AutoMirrored.Outlined.DriveFileMove,
                                                        contentDescription = null
                                                    )
                                                },
                                                onClick = {
                                                    showChildMenu = false
                                                    onMoveFolderToTopLevel(child)
                                                }
                                            )
                                            DropdownMenuItem(
                                                text = {
                                                    Text(
                                                        text = stringResource(Res.string.delete),
                                                        color = MaterialTheme.colorScheme.error
                                                    )
                                                },
                                                leadingIcon = {
                                                    Icon(
                                                        imageVector = Icons.Outlined.DeleteOutline,
                                                        contentDescription = null,
                                                        tint = MaterialTheme.colorScheme.error
                                                    )
                                                },
                                                onClick = {
                                                    showChildMenu = false
                                                    onDeleteFolder(child)
                                                }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Subtle manage & reorder folders entry at bottom
        Spacer(Modifier.height(6.dp))
        TextButton(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            onClick = { navigateToScreen(Screen.Folders) }
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.Tune,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = stringResource(Res.string.manage_folders),
                    style = MaterialTheme.typography.labelLarge
                )
            }
        }

        if (drawerState.isCloudSyncSupported) {
            DrawerCloudSyncBar(
                config = drawerState.cloudSyncConfig,
                syncState = drawerState.cloudSyncState,
                onSyncNowClick = onSyncNowClick,
                onOpenSyncSettings = onOpenSyncSettings
            )
        }

        Spacer(Modifier.height(8.dp))
        Spacer(Modifier.windowInsetsBottomHeight(WindowInsets.navigationBars))
    }
}

@Composable
private fun DrawerCloudSyncBar(
    config: CloudSyncConfig,
    syncState: SyncUiState,
    onSyncNowClick: () -> Unit,
    onOpenSyncSettings: () -> Unit
) {
    val isSyncing = syncState.status == SyncStatus.SYNCING
    val infiniteTransition = rememberInfiniteTransition(label = "drawerSyncSpin")
    val spinDegrees by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "drawerSyncAngle"
    )

    val statusIcon = when {
        !config.isConfigured -> Icons.Outlined.CloudOff
        syncState.status == SyncStatus.ERROR -> Icons.Outlined.ErrorOutline
        syncState.status == SyncStatus.WAITING_WIFI -> Icons.Outlined.Wifi
        syncState.status == SyncStatus.SUCCESS -> Icons.Outlined.CloudDone
        else -> Icons.Outlined.CloudSync
    }
    val statusTint = when {
        syncState.status == SyncStatus.ERROR -> MaterialTheme.colorScheme.error
        config.isReadyToSync -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    val subtitleText = when {
        !config.isConfigured -> stringResource(Res.string.webdav_not_configured)
        isSyncing -> syncState.stageMessage.ifBlank { stringResource(Res.string.webdav_syncing) }
        !syncState.lastError.isNullOrBlank() -> syncState.lastError.orEmpty()
        syncState.status == SyncStatus.WAITING_WIFI -> stringResource(Res.string.webdav_waiting_wifi)
        else -> {
            val timeText = formatSyncRelativeTime(syncState.lastSyncTimeIso)
            if (timeText.isBlank()) {
                stringResource(Res.string.webdav_never_synced)
            } else if (syncState.lastSummary.isNotBlank()) {
                "$timeText · ${syncState.lastSummary}"
            } else {
                timeText
            }
        }
    }

    Spacer(Modifier.height(6.dp))
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.72f),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable { onOpenSyncSettings() }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = statusIcon,
                contentDescription = null,
                tint = statusTint,
                modifier = Modifier.size(20.dp)
            )
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                val syncTitle = if (config.isConfigured) {
                    "${config.activeProvider.displayName} ${stringResource(Res.string.cloud_sync)}"
                } else {
                    stringResource(Res.string.cloud_sync)
                }
                Text(
                    text = syncTitle,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitleText,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (syncState.status == SyncStatus.ERROR && !isSyncing) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (config.isConfigured) {
                IconButton(
                    enabled = !isSyncing,
                    onClick = onSyncNowClick
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Sync,
                        contentDescription = stringResource(Res.string.webdav_sync_now),
                        tint = if (isSyncing) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier
                            .size(20.dp)
                            .rotate(if (isSyncing) spinDegrees else 0f)
                    )
                }
            }
        }
    }
}

package org.yangdai.kori.presentation.component.main

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kori.composeapp.generated.resources.Res
import kori.composeapp.generated.resources.all_pill
import kori.composeapp.generated.resources.manage_folders
import kori.composeapp.generated.resources.uncategorized
import org.jetbrains.compose.resources.stringResource
import org.yangdai.kori.data.local.dao.FolderDao
import org.yangdai.kori.data.local.entity.FolderEntity
import org.yangdai.kori.data.local.entity.defaultFolderColor
import org.yangdai.kori.presentation.theme.LocalAppConfig

private val PillPinYellow = Color(0xFFF5A623)

@Composable
fun FolderFilterBar(
    foldersWithNoteCounts: List<FolderDao.FolderWithNoteCount>,
    selectedDrawerItem: DrawerItem,
    onSelectAll: () -> Unit,
    onSelectUncategorized: () -> Unit,
    onSelectFolder: (FolderEntity) -> Unit,
    onManageFoldersClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val listState = rememberLazyListState()
    val isDark = LocalAppConfig.current.darkMode
    val unselectedContainerColor = if (isDark) {
        MaterialTheme.colorScheme.surfaceContainerLow
    } else {
        MaterialTheme.colorScheme.surfaceContainerLowest
    }

    LaunchedEffect(selectedDrawerItem, foldersWithNoteCounts) {
        val targetIndex = when (selectedDrawerItem) {
            DrawerItem.AllNotes -> 1
            DrawerItem.Uncategorized -> 2
            is DrawerItem.Folder -> {
                val idx = foldersWithNoteCounts.indexOfFirst { it.folder.id == selectedDrawerItem.folder.id }
                if (idx >= 0) idx + 3 else 1
            }

            else -> 1
        }
        val visibleItems = listState.layoutInfo.visibleItemsInfo
        val isFullyVisible = visibleItems.any {
            it.index == targetIndex &&
                it.offset >= listState.layoutInfo.viewportStartOffset &&
                it.offset + it.size <= listState.layoutInfo.viewportEndOffset
        }
        if (!isFullyVisible) {
            listState.animateScrollToItem(targetIndex)
        }
    }

    LazyRow(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 12.dp, bottom = 6.dp),
        state = listState,
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        item(key = "manage_folders_button") {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = unselectedContainerColor,
                modifier = Modifier
                    .height(34.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .clickable(
                        role = Role.Button,
                        onClickLabel = stringResource(Res.string.manage_folders),
                        onClick = onManageFoldersClick
                    )
            ) {
                Box(
                    modifier = Modifier.padding(horizontal = 12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Folder,
                        contentDescription = stringResource(Res.string.manage_folders),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        item(key = "all_notes_pill") {
            FolderFilterPill(
                label = stringResource(Res.string.all_pill),
                selected = selectedDrawerItem == DrawerItem.AllNotes,
                accentDotColor = null,
                isPinned = false,
                unselectedContainerColor = unselectedContainerColor,
                onClick = onSelectAll
            )
        }

        item(key = "uncategorized_pill") {
            FolderFilterPill(
                label = stringResource(Res.string.uncategorized),
                selected = selectedDrawerItem == DrawerItem.Uncategorized,
                accentDotColor = null,
                isPinned = false,
                unselectedContainerColor = unselectedContainerColor,
                onClick = onSelectUncategorized
            )
        }

        items(
            items = foldersWithNoteCounts,
            key = { it.folder.id }
        ) { item ->
            val dotColor = if (item.folder.colorValue != defaultFolderColor) {
                Color(item.folder.colorValue)
            } else {
                null
            }
            val selected = (selectedDrawerItem as? DrawerItem.Folder)?.folder?.id == item.folder.id
            FolderFilterPill(
                label = item.folder.name,
                selected = selected,
                accentDotColor = dotColor,
                isPinned = item.folder.isStarred,
                unselectedContainerColor = unselectedContainerColor,
                onClick = { onSelectFolder(item.folder) }
            )
        }
    }
}

@Composable
private fun FolderFilterPill(
    label: String,
    selected: Boolean,
    accentDotColor: Color?,
    isPinned: Boolean,
    unselectedContainerColor: Color,
    onClick: () -> Unit
) {
    val containerColor by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            unselectedContainerColor
        },
        label = "FolderPillContainer"
    )
    val contentColor by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.onPrimaryContainer
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
        label = "FolderPillContent"
    )

    val shape = RoundedCornerShape(18.dp)
    Surface(
        shape = shape,
        color = containerColor,
        modifier = Modifier
            .height(34.dp)
            .clip(shape)
            .clickable(role = Role.Tab, onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            if (isPinned) {
                Icon(
                    imageVector = Icons.Default.PushPin,
                    contentDescription = null,
                    tint = PillPinYellow,
                    modifier = Modifier.size(11.dp).rotate(42f)
                )
            } else if (accentDotColor != null) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(accentDotColor)
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

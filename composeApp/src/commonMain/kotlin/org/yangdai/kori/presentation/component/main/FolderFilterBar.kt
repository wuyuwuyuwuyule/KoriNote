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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kori.composeapp.generated.resources.Res
import kori.composeapp.generated.resources.all_pill
import kori.composeapp.generated.resources.manage_folders
import org.jetbrains.compose.resources.stringResource
import org.yangdai.kori.data.local.dao.FolderDao
import org.yangdai.kori.data.local.entity.FolderEntity
import org.yangdai.kori.data.local.entity.defaultFolderColor
import org.yangdai.kori.presentation.theme.LocalAppConfig

@Composable
fun FolderFilterBar(
    foldersWithNoteCounts: List<FolderDao.FolderWithNoteCount>,
    selectedFolderId: String?,
    onSelectAll: () -> Unit,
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

    LaunchedEffect(selectedFolderId, foldersWithNoteCounts) {
        val targetIndex = if (selectedFolderId == null) {
            1
        } else {
            val idx = foldersWithNoteCounts.indexOfFirst { it.folder.id == selectedFolderId }
            if (idx >= 0) idx + 2 else 1
        }
        val isVisible = listState.layoutInfo.visibleItemsInfo.any { it.index == targetIndex }
        if (!isVisible) {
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
                selected = selectedFolderId == null,
                accentDotColor = null,
                unselectedContainerColor = unselectedContainerColor,
                onClick = onSelectAll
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
            FolderFilterPill(
                label = item.folder.name,
                selected = selectedFolderId == item.folder.id,
                accentDotColor = dotColor,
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
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (accentDotColor != null) {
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

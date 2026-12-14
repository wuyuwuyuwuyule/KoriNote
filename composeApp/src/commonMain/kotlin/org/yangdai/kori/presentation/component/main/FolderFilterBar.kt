package org.yangdai.kori.presentation.component.main

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kori.composeapp.generated.resources.Res
import kori.composeapp.generated.resources.all_pill
import kori.composeapp.generated.resources.manage_folders
import kori.composeapp.generated.resources.uncategorized
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import org.jetbrains.compose.resources.stringResource
import org.yangdai.kori.data.local.entity.FolderEntity
import org.yangdai.kori.data.local.entity.defaultFolderColor
import org.yangdai.kori.domain.model.FolderTreeNode
import org.yangdai.kori.presentation.theme.LocalAppConfig
import org.yangdai.kori.presentation.theme.rememberPinAccentColor
import org.yangdai.kori.presentation.theme.scaledMotionDuration
import org.yangdai.kori.presentation.theme.scaledSpringStiffness
import kotlin.math.abs

private val PillPinColor: Color
    @Composable get() = rememberPinAccentColor()

@Composable
fun FolderFilterBar(
    folderHierarchy: List<FolderTreeNode>,
    selectedDrawerItem: DrawerItem,
    pagerState: PagerState? = null,
    listState: LazyListState = rememberLazyListState(),
    onSelectAll: () -> Unit,
    onSelectUncategorized: () -> Unit,
    onSelectFolder: (FolderEntity) -> Unit,
    onManageFoldersClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isDark = LocalAppConfig.current.darkMode
    val unselectedContainerColor = if (isDark) {
        MaterialTheme.colorScheme.surfaceContainerLow
    } else {
        MaterialTheme.colorScheme.surfaceContainerLowest
    }

    // Tab order: 0 = 全部, 1..N = 顶层自定义文件夹, N+1 = 未分类
    val activeTabIndex by remember(pagerState, selectedDrawerItem, folderHierarchy) {
        derivedStateOf {
            if (pagerState != null) {
                pagerState.targetPage
            } else {
                when (selectedDrawerItem) {
                    DrawerItem.AllNotes -> 0
                    is DrawerItem.Folder -> {
                        val idx = folderHierarchy.indexOfFirst { it.folder.id == selectedDrawerItem.folder.id }
                        if (idx >= 0) idx + 1 else 0
                    }

                    DrawerItem.Uncategorized -> folderHierarchy.size + 1
                    else -> 0
                }
            }
        }
    }

    var hasCompletedInitialSync by remember { mutableStateOf(false) }

    LaunchedEffect(activeTabIndex, folderHierarchy.size) {
        val isInitialSync = !hasCompletedInitialSync
        hasCompletedInitialSync = true

        if (listState.layoutInfo.visibleItemsInfo.isEmpty()) {
            snapshotFlow { listState.layoutInfo.visibleItemsInfo.isNotEmpty() }
                .first { it }
        }

        // LazyRow index 0 is the manage-folders icon button, so tab i maps to list index i + 1
        val targetListIndex = activeTabIndex + 1
        if (targetListIndex <= 1) {
            if (listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 0) {
                if (isInitialSync) {
                    listState.scrollToItem(0)
                } else {
                    listState.animateScrollToItem(0)
                }
            }
            return@LaunchedEffect
        }
        val layoutInfo = listState.layoutInfo
        val viewportStart = layoutInfo.viewportStartOffset
        val viewportEnd = layoutInfo.viewportEndOffset
        val viewportWidth = (viewportEnd - viewportStart).coerceAtLeast(0)
        val margin = (viewportWidth * 0.12f).toInt()
        val itemInfo = layoutInfo.visibleItemsInfo.firstOrNull { it.index == targetListIndex }
        val isComfortablyVisible = itemInfo != null &&
            itemInfo.offset >= viewportStart + margin &&
            itemInfo.offset + itemInfo.size <= viewportEnd - margin
        if (!isComfortablyVisible) {
            if (isInitialSync) {
                listState.scrollToItem(
                    index = targetListIndex,
                    scrollOffset = -(viewportWidth / 3)
                )
            } else {
                listState.animateScrollToItem(
                    index = targetListIndex,
                    scrollOffset = -(viewportWidth / 3)
                )
            }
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
                tabIndex = 0,
                pagerState = pagerState,
                fallbackSelected = selectedDrawerItem == DrawerItem.AllNotes,
                accentDotColor = null,
                isPinned = false,
                unselectedContainerColor = unselectedContainerColor,
                onClick = onSelectAll
            )
        }

        itemsIndexed(
            items = folderHierarchy,
            key = { _, node -> node.folder.id }
        ) { index, node ->
            val dotColor = if (node.folder.colorValue != defaultFolderColor) {
                Color(node.folder.colorValue)
            } else {
                null
            }
            val selected = (selectedDrawerItem as? DrawerItem.Folder)?.folder?.id == node.folder.id
            FolderFilterPill(
                label = node.folder.name,
                tabIndex = index + 1,
                pagerState = pagerState,
                fallbackSelected = selected,
                accentDotColor = dotColor,
                isPinned = node.folder.isStarred,
                hasSubFolders = node.hasChildren,
                unselectedContainerColor = unselectedContainerColor,
                onClick = { onSelectFolder(node.folder) }
            )
        }

        item(key = "uncategorized_pill") {
            FolderFilterPill(
                label = stringResource(Res.string.uncategorized),
                tabIndex = folderHierarchy.size + 1,
                pagerState = pagerState,
                fallbackSelected = selectedDrawerItem == DrawerItem.Uncategorized,
                accentDotColor = null,
                isPinned = false,
                hasSubFolders = false,
                unselectedContainerColor = unselectedContainerColor,
                onClick = onSelectUncategorized
            )
        }
    }
}

@Composable
private fun FolderFilterPill(
    label: String,
    tabIndex: Int,
    pagerState: PagerState?,
    fallbackSelected: Boolean,
    accentDotColor: Color?,
    isPinned: Boolean,
    hasSubFolders: Boolean = false,
    unselectedContainerColor: Color,
    onClick: () -> Unit
) {
    val appConfig = LocalAppConfig.current
    val motionStyle = appConfig.motionStyle
    val motionSpeed = appConfig.motionSpeed
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    val latestFallbackSelected by rememberUpdatedState(fallbackSelected)
    val latestMotionSpeed by rememberUpdatedState(motionSpeed)

    val selectionAnimatable = remember(pagerState, tabIndex) {
        val initial = if (pagerState == null) {
            if (fallbackSelected) 1f else 0f
        } else if (pagerState.isScrollInProgress) {
            val position = pagerState.currentPage + pagerState.currentPageOffsetFraction
            (1f - abs(position - tabIndex)).coerceIn(0f, 1f)
        } else {
            if (pagerState.currentPage == tabIndex) 1f else 0f
        }
        Animatable(initial)
    }

    LaunchedEffect(pagerState, tabIndex) {
        snapshotFlow {
            if (pagerState == null) {
                Pair(false, if (latestFallbackSelected) 1f else 0f)
            } else if (pagerState.isScrollInProgress) {
                val position = pagerState.currentPage + pagerState.currentPageOffsetFraction
                Pair(true, (1f - abs(position - tabIndex)).coerceIn(0f, 1f))
            } else {
                Pair(false, if (pagerState.currentPage == tabIndex) 1f else 0f)
            }
        }
            .distinctUntilChanged()
            .collectLatest { (isScrolling, target) ->
                if (isScrolling) {
                    selectionAnimatable.snapTo(target)
                } else if (abs(selectionAnimatable.value - target) > 0.001f) {
                    selectionAnimatable.animateTo(
                        targetValue = target,
                        animationSpec = tween(
                            durationMillis = scaledMotionDuration(190, latestMotionSpeed),
                            easing = FastOutSlowInEasing
                        )
                    )
                } else {
                    selectionAnimatable.snapTo(target)
                }
            }
    }

    val selectionFraction = selectionAnimatable.value

    val pressScale by animateFloatAsState(
        targetValue = if (isPressed) 0.95f else 1f,
        animationSpec = spring(
            dampingRatio = if (isPressed) 0.88f else motionStyle.springDampingRatio,
            stiffness = scaledSpringStiffness(if (isPressed) 1400f else 900f, motionSpeed)
        ),
        label = "folderPillPressScale"
    )

    val containerColor = lerp(
        start = unselectedContainerColor,
        stop = MaterialTheme.colorScheme.primaryContainer,
        fraction = selectionFraction
    )
    val contentColor = lerp(
        start = MaterialTheme.colorScheme.onSurfaceVariant,
        stop = MaterialTheme.colorScheme.onPrimaryContainer,
        fraction = selectionFraction
    )

    val shape = RoundedCornerShape(18.dp)
    Surface(
        shape = shape,
        color = containerColor,
        modifier = Modifier
            .graphicsLayer {
                if (pressScale != 1f) {
                    scaleX = pressScale
                    scaleY = pressScale
                }
            }
            .height(34.dp)
            .clip(shape)
            .clickable(
                interactionSource = interactionSource,
                indication = LocalIndication.current,
                role = Role.Tab,
                onClick = onClick
            )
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
                    tint = PillPinColor,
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
                fontWeight = if (selectionFraction >= 0.5f) FontWeight.SemiBold else FontWeight.Normal,
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (hasSubFolders) {
                Icon(
                    imageVector = Icons.Default.KeyboardArrowDown,
                    contentDescription = null,
                    tint = contentColor.copy(alpha = 0.72f),
                    modifier = Modifier.size(14.dp)
                )
            }
        }
    }
}

package org.yangdai.kori.presentation.component.main

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kori.composeapp.generated.resources.Res
import kori.composeapp.generated.resources.subfolder_all_pill
import kori.composeapp.generated.resources.subfolder_direct_pill
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import org.jetbrains.compose.resources.stringResource
import org.yangdai.kori.data.local.entity.defaultFolderColor
import org.yangdai.kori.domain.model.FolderTreeNode
import org.yangdai.kori.domain.model.SubFolderSelection
import org.yangdai.kori.presentation.theme.LocalAppConfig
import org.yangdai.kori.presentation.theme.scaledMotionDuration
import org.yangdai.kori.presentation.theme.scaledSpringStiffness
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt

private val SubPillAccent = Color(0xFFF5A623)

/**
 * 方案 A 二级小胶囊栏：展示「全部(总数)」「子文件夹(数量)...」「未细分(直属数量)」。
 */
@Composable
fun SubFolderFilterBar(
    node: FolderTreeNode,
    selection: SubFolderSelection,
    onSelect: (SubFolderSelection) -> Unit,
    modifier: Modifier = Modifier
) {
    if (!node.hasChildren) return

    val listState = rememberLazyListState()
    val isDark = LocalAppConfig.current.darkMode
    val unselectedBg = if (isDark) {
        MaterialTheme.colorScheme.surfaceContainerLow
    } else {
        MaterialTheme.colorScheme.surfaceContainerLowest
    }
    val selectedBg = if (isDark) {
        SubPillAccent.copy(alpha = 0.22f)
    } else {
        SubPillAccent.copy(alpha = 0.14f)
    }
    val selectedBorder = SubPillAccent.copy(alpha = if (isDark) 0.85f else 0.75f)
    val selectedText = if (isDark) Color(0xFFFFD17A) else Color(0xFF8C5200)
    val borderStrokeColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)

    val activeListIndex = remember(selection, node.children) {
        when (selection) {
            SubFolderSelection.All -> 0
            is SubFolderSelection.SubFolder -> {
                val idx = node.children.indexOfFirst { it.folder.id == selection.folderId }
                if (idx >= 0) idx + 1 else 0
            }

            SubFolderSelection.DirectOnly -> node.children.size + 1
        }
    }

    var hasCompletedInitialSync by remember(node.folder.id) { mutableStateOf(false) }

    LaunchedEffect(activeListIndex, node.folder.id) {
        val isInitialSync = !hasCompletedInitialSync
        hasCompletedInitialSync = true

        if (listState.layoutInfo.visibleItemsInfo.isEmpty()) {
            snapshotFlow { listState.layoutInfo.visibleItemsInfo.isNotEmpty() }
                .first { it }
        }

        if (activeListIndex <= 0) {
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
        val itemInfo = layoutInfo.visibleItemsInfo.firstOrNull { it.index == activeListIndex }
        val viewportWidth = (layoutInfo.viewportEndOffset - layoutInfo.viewportStartOffset).coerceAtLeast(0)
        val margin = (viewportWidth * 0.10f).toInt()
        val isComfortablyVisible = itemInfo != null &&
            itemInfo.offset >= layoutInfo.viewportStartOffset + margin &&
            itemInfo.offset + itemInfo.size <= layoutInfo.viewportEndOffset - margin
        if (!isComfortablyVisible) {
            if (isInitialSync) {
                listState.scrollToItem(
                    index = activeListIndex,
                    scrollOffset = -(viewportWidth / 4)
                )
            } else {
                listState.animateScrollToItem(
                    index = activeListIndex,
                    scrollOffset = -(viewportWidth / 4)
                )
            }
        }
    }

    LazyRow(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 2.dp, bottom = 6.dp),
        state = listState,
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(7.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        item(key = "sub_all_${node.folder.id}") {
            SubFolderMiniPill(
                label = stringResource(Res.string.subfolder_all_pill),
                count = node.totalNoteCount,
                selected = selection == SubFolderSelection.All,
                dotColor = null,
                unselectedBg = unselectedBg,
                selectedBg = selectedBg,
                selectedBorder = selectedBorder,
                defaultBorder = borderStrokeColor,
                selectedText = selectedText,
                onClick = { onSelect(SubFolderSelection.All) }
            )
        }

        itemsIndexed(
            items = node.children,
            key = { _, child -> child.folder.id }
        ) { _, child ->
            val dotColor = if (child.folder.colorValue != defaultFolderColor) {
                Color(child.folder.colorValue)
            } else {
                null
            }
            SubFolderMiniPill(
                label = child.folder.name,
                count = child.noteCount,
                selected = (selection as? SubFolderSelection.SubFolder)?.folderId == child.folder.id,
                dotColor = dotColor,
                unselectedBg = unselectedBg,
                selectedBg = selectedBg,
                selectedBorder = selectedBorder,
                defaultBorder = borderStrokeColor,
                selectedText = selectedText,
                onClick = { onSelect(SubFolderSelection.SubFolder(child.folder.id)) }
            )
        }

        if (node.directNoteCount > 0) {
            item(key = "sub_direct_${node.folder.id}") {
                SubFolderMiniPill(
                    label = stringResource(Res.string.subfolder_direct_pill),
                    count = node.directNoteCount,
                    selected = selection == SubFolderSelection.DirectOnly,
                    dotColor = null,
                    unselectedBg = unselectedBg,
                    selectedBg = selectedBg,
                    selectedBorder = selectedBorder,
                    defaultBorder = borderStrokeColor,
                    selectedText = selectedText,
                    onClick = { onSelect(SubFolderSelection.DirectOnly) }
                )
            }
        }
    }
}

@Composable
private fun SubFolderMiniPill(
    label: String,
    count: Int,
    selected: Boolean,
    dotColor: Color?,
    unselectedBg: Color,
    selectedBg: Color,
    selectedBorder: Color,
    defaultBorder: Color,
    selectedText: Color,
    onClick: () -> Unit
) {
    val appConfig = LocalAppConfig.current
    val motionStyle = appConfig.motionStyle
    val motionSpeed = appConfig.motionSpeed
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    val pillColorDur = scaledMotionDuration(190, motionSpeed)
    val pillColorAnimSpec = remember(pillColorDur) { tween<Color>(durationMillis = pillColorDur, easing = FastOutSlowInEasing) }
    val containerColor by animateColorAsState(
        targetValue = if (selected) selectedBg else unselectedBg,
        animationSpec = pillColorAnimSpec,
        label = "subPillBg"
    )
    val borderColor by animateColorAsState(
        targetValue = if (selected) selectedBorder else defaultBorder,
        animationSpec = pillColorAnimSpec,
        label = "subPillBorder"
    )
    val contentColor by animateColorAsState(
        targetValue = if (selected) selectedText else MaterialTheme.colorScheme.onSurfaceVariant,
        animationSpec = pillColorAnimSpec,
        label = "subPillContent"
    )
    val borderWidth by animateDpAsState(
        targetValue = if (selected) 1.dp else 0.75.dp,
        animationSpec = tween(durationMillis = pillColorDur, easing = FastOutSlowInEasing),
        label = "subPillBorderWidth"
    )
    val pressScale by animateFloatAsState(
        targetValue = if (isPressed) 0.94f else 1f,
        animationSpec = spring(
            dampingRatio = if (isPressed) 0.88f else motionStyle.springDampingRatio,
            stiffness = scaledSpringStiffness(if (isPressed) 1400f else 900f, motionSpeed)
        ),
        label = "subPillPressScale"
    )

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = containerColor,
        border = BorderStroke(
            width = borderWidth,
            color = borderColor
        ),
        modifier = Modifier
            .graphicsLayer {
                if (pressScale != 1f) {
                    scaleX = pressScale
                    scaleY = pressScale
                }
            }
            .height(28.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(
                interactionSource = interactionSource,
                indication = LocalIndication.current,
                role = Role.Tab,
                onClick = onClick
            )
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            if (dotColor != null) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(dotColor)
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = count.toString(),
                style = MaterialTheme.typography.labelSmall,
                color = contentColor.copy(alpha = 0.72f),
                maxLines = 1
            )
        }
    }
}

/**
 * 做法 2（跟手伸缩）：固定在主胶囊栏下方，根据 HorizontalPager 实时滑动进度 1:1 展开或收起。
 */
@Composable
fun InteractiveSubFolderDock(
    pagerTabs: List<DrawerItem>,
    folderNodeById: Map<String, FolderTreeNode>,
    pagerState: PagerState,
    selectedSubFolderByParent: Map<String, SubFolderSelection>,
    onSelectSubFolder: (parentId: String, selection: SubFolderSelection) -> Unit,
    modifier: Modifier = Modifier
) {
    val motionSpeed = LocalAppConfig.current.motionSpeed
    val latestPagerTabs by rememberUpdatedState(pagerTabs)
    val latestFolderNodeById by rememberUpdatedState(folderNodeById)
    val latestMotionSpeed by rememberUpdatedState(motionSpeed)

    val computeDockState: () -> InteractiveDockState = remember(pagerState) {
        {
            val tabs = latestPagerTabs
            val nodeMap = latestFolderNodeById
            if (tabs.isEmpty()) {
                InteractiveDockState(0f, null, 0f)
            } else {
                val maxIdx = tabs.lastIndex.coerceAtLeast(0)
                val progress = (pagerState.currentPage + pagerState.currentPageOffsetFraction)
                    .coerceIn(0f, maxIdx.toFloat())
                val leftIdx = floor(progress).toInt().coerceIn(0, maxIdx)
                val rightIdx = ceil(progress).toInt().coerceIn(0, maxIdx)
                val t = (progress - leftIdx).coerceIn(0f, 1f)

                val leftNode = (tabs.getOrNull(leftIdx) as? DrawerItem.Folder)
                    ?.let { nodeMap[it.folder.id] }
                    ?.takeIf { it.hasChildren }
                val rightNode = (tabs.getOrNull(rightIdx) as? DrawerItem.Folder)
                    ?.let { nodeMap[it.folder.id] }
                    ?.takeIf { it.hasChildren }

                val leftHas = if (leftNode != null) 1f else 0f
                val rightHas = if (rightNode != null) 1f else 0f
                val expand = (leftHas * (1f - t) + rightHas * t).coerceIn(0f, 1f)

                val activeNode = when {
                    leftNode != null && rightNode != null && leftIdx != rightIdx -> {
                        if (t < 0.5f) leftNode else rightNode
                    }

                    leftNode != null -> leftNode
                    rightNode != null -> rightNode
                    else -> null
                }

                val innerAlpha = if (leftNode != null && rightNode != null && leftIdx != rightIdx) {
                    (abs(t - 0.5f) * 2f).coerceIn(0f, 1f)
                } else {
                    1f
                }

                InteractiveDockState(
                    expandFraction = expand,
                    activeNode = activeNode,
                    innerAlpha = innerAlpha
                )
            }
        }
    }

    // Only triggers recomposition when the active subfolder-bearing parent folder changes.
    val activeDockNode by remember(pagerState) {
        derivedStateOf { computeDockState().activeNode }
    }

    // Keep last visible subfolder node mounted while collapsing smoothly after a direct pill tap
    var retainedNode by remember { mutableStateOf<FolderTreeNode?>(activeDockNode) }
    if (activeDockNode != null) {
        retainedNode = activeDockNode
    }

    val expandAnimatable = remember(pagerState) { Animatable(computeDockState().expandFraction) }

    LaunchedEffect(pagerState) {
        snapshotFlow {
            Pair(pagerState.isScrollInProgress, computeDockState().expandFraction)
        }
            .distinctUntilChanged()
            .collectLatest { (isScrolling, target) ->
                if (isScrolling) {
                    expandAnimatable.snapTo(target)
                } else if (abs(expandAnimatable.value - target) > 0.001f) {
                    expandAnimatable.animateTo(
                        targetValue = target,
                        animationSpec = tween(
                            durationMillis = scaledMotionDuration(220, latestMotionSpeed),
                            easing = CubicBezierEasing(0.22f, 1.0f, 0.36f, 1.0f)
                        )
                    )
                } else {
                    expandAnimatable.snapTo(target)
                }
            }
    }

    val isVisible by remember(expandAnimatable) {
        derivedStateOf { expandAnimatable.value > 0.001f }
    }
    val displayNode = activeDockNode ?: retainedNode

    if (displayNode == null || !isVisible) {
        if (activeDockNode == null && !isVisible) {
            retainedNode = null
        }
        return
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clipToBounds()
            .layout { measurable, constraints ->
                val placeable = measurable.measure(constraints)
                val expand = expandAnimatable.value
                val targetHeight = (placeable.height * expand).roundToInt().coerceAtLeast(0)
                layout(placeable.width, targetHeight) {
                    if (targetHeight > 0) {
                        placeable.placeRelative(0, 0)
                    }
                }
            }
            .graphicsLayer {
                val expand = expandAnimatable.value
                val innerAlpha = if (pagerState.isScrollInProgress) computeDockState().innerAlpha else 1f
                alpha = (expand * innerAlpha).coerceIn(0f, 1f)
                translationY = -(1f - expand) * 8.dp.toPx()
            }
    ) {
        AnimatedContent(
            targetState = displayNode,
            contentKey = { it.folder.id },
            transitionSpec = {
                val dur = scaledMotionDuration(170, motionSpeed)
                (fadeIn(tween(dur)) togetherWith fadeOut(tween((dur * 0.7f).roundToInt().coerceAtLeast(50))))
                    .using(SizeTransform(clip = false))
            },
            label = "interactiveSubFolderDockNode"
        ) { targetNode ->
            val selection = selectedSubFolderByParent[targetNode.folder.id] ?: SubFolderSelection.All
            SubFolderFilterBar(
                node = targetNode,
                selection = selection,
                onSelect = { onSelectSubFolder(targetNode.folder.id, it) }
            )
        }
    }
}

private data class InteractiveDockState(
    val expandFraction: Float,
    val activeNode: FolderTreeNode?,
    val innerAlpha: Float
)

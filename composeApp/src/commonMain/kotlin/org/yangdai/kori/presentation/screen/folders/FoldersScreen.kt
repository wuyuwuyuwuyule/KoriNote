package org.yangdai.kori.presentation.screen.folders

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListItemInfo
import androidx.compose.foundation.lazy.LazyListLayoutInfo
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.SortByAlpha
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.SubdirectoryArrowRight
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.backhandler.BackHandler
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kori.composeapp.generated.resources.Res
import kori.composeapp.generated.resources.deleting_a_folder_will_also_delete_all_the_notes_it_contains_and_they_cannot_be_restored_do_you_want_to_continue
import kori.composeapp.generated.resources.drag_to_reorder_hint
import kori.composeapp.generated.resources.exclude_from_all_badge
import kori.composeapp.generated.resources.folders
import kori.composeapp.generated.resources.new_subfolder
import kori.composeapp.generated.resources.note_count
import kori.composeapp.generated.resources.pin_folder
import kori.composeapp.generated.resources.sort_by
import kori.composeapp.generated.resources.subfolder_count_badge
import kori.composeapp.generated.resources.unpin_folder
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import org.yangdai.kori.data.local.entity.FolderEntity
import org.yangdai.kori.data.local.entity.defaultFolderColor
import org.yangdai.kori.domain.model.FlatFolderItem
import org.yangdai.kori.domain.model.FolderTreeNode
import org.yangdai.kori.domain.model.buildFolderHierarchy
import org.yangdai.kori.domain.model.eligibleParentFoldersFor
import org.yangdai.kori.presentation.component.BlockBounds
import org.yangdai.kori.presentation.component.LazyListCapsuleScrollbar
import org.yangdai.kori.presentation.component.PlatformStyleTopAppBar
import org.yangdai.kori.presentation.component.PlatformStyleTopAppBarNavigationIcon
import org.yangdai.kori.presentation.component.PlatformStyleTopAppBarTitle
import org.yangdai.kori.presentation.component.SwapDirection
import org.yangdai.kori.presentation.component.TooltipIconButton
import org.yangdai.kori.presentation.component.computeAutoScrollDeltaPx
import org.yangdai.kori.presentation.component.dialog.DeleteParentFolderDialog
import org.yangdai.kori.presentation.component.dialog.FolderSortOptionBottomSheet
import org.yangdai.kori.presentation.component.dialog.ModifyFolderDialog
import org.yangdai.kori.presentation.component.dialog.WarningDialog
import org.yangdai.kori.presentation.component.evaluateSwapDirection
import org.yangdai.kori.presentation.component.flattenFolderHierarchyIds
import org.yangdai.kori.presentation.component.reconcilePendingFolderHierarchy
import org.yangdai.kori.presentation.component.rememberPlatformStyleTopAppBarState
import org.yangdai.kori.presentation.theme.rememberPinAccentColor
import kotlin.math.abs
import kotlin.uuid.Uuid

private val FolderPinYellow: Color
    @Composable get() = rememberPinAccentColor()

private data class FolderDragTarget(
    val folderId: String,
    val isParent: Boolean,
    val parentId: String?
)

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun FoldersScreen(
    viewModel: FoldersViewModel = koinViewModel(),
    navigateUp: () -> Unit
) {
    val persistedFolders by viewModel.folders.collectAsStateWithLifecycle()
    val persistedHierarchy = remember(persistedFolders) { buildFolderHierarchy(persistedFolders) }
    var localHierarchy by remember { mutableStateOf(persistedHierarchy) }
    var pendingOrderedIds by remember { mutableStateOf<List<String>?>(null) }

    // Viewport-space drag state
    var draggingId by remember { mutableStateOf<String?>(null) }
    var draggingIsParent by remember { mutableStateOf(false) }
    var draggingParentId by remember { mutableStateOf<String?>(null) }
    var pointerYInContainer by remember { mutableFloatStateOf(0f) }
    var fingerOffsetInItem by remember { mutableFloatStateOf(0f) }
    var draggedBlockHeightPx by remember { mutableFloatStateOf(0f) }
    var pendingSwapExpectedIndex by remember { mutableStateOf<Int?>(null) }
    var initialDragHierarchy by remember { mutableStateOf<List<FolderTreeNode>>(emptyList()) }
    var initialDragOrderedIds by remember { mutableStateOf<List<String>>(emptyList()) }

    // Smooth drop-settling animation state
    var settlingId by remember { mutableStateOf<String?>(null) }
    var settlingIsParent by remember { mutableStateOf(false) }
    val settlingOffset = remember { Animatable(0f) }

    var lazyColumnCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    val handleBoundsInContainer = remember { mutableStateMapOf<String, Rect>() }

    // Reconcile persisted hierarchy without reverting during async DB/DataStore persistence
    LaunchedEffect(persistedHierarchy, draggingId, pendingOrderedIds) {
        if (draggingId != null) return@LaunchedEffect
        val (resolved, clearPending) = reconcilePendingFolderHierarchy(
            persistedHierarchy = persistedHierarchy,
            localHierarchy = localHierarchy,
            pendingOrderedIds = pendingOrderedIds
        )
        localHierarchy = resolved
        if (clearPending) pendingOrderedIds = null
    }

    LaunchedEffect(pendingOrderedIds) {
        if (pendingOrderedIds != null) {
            delay(1_500L)
            pendingOrderedIds = null
        }
    }

    val flatItems = remember(localHierarchy) {
        buildList {
            for (node in localHierarchy) {
                add(
                    FlatFolderItem(
                        item = node.parent,
                        isSubFolder = false,
                        parentName = null,
                        totalNoteCount = node.totalNoteCount,
                        childCount = node.children.size
                    )
                )
                for (child in node.children) {
                    add(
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
        }
    }

    var showSortDialog by rememberSaveable { mutableStateOf(false) }
    val topAppBarState = rememberPlatformStyleTopAppBarState()

    var selectedFolder by remember { mutableStateOf<FolderEntity?>(null) }
    var deletingFolder by remember { mutableStateOf<FolderEntity?>(null) }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current

    val listItemSpacingPx = with(density) { 8.dp.toPx() }
    val swapHysteresisPx = with(density) { 2.dp.toPx() }
    val defaultSubFolderHeightPx = with(density) { 62.dp.toPx() }
    val handleHitLeftSlopPx = with(density) { 4.dp.toPx() }
    val handleHitRightSlopPx = with(density) { 12.dp.toPx() }
    val autoScrollEdgePx = with(density) { 72.dp.toPx() }
    val maxAutoScrollSpeedPxPerSec = with(density) { 760.dp.toPx() }

    fun computeCurrentDragTranslationY(activeId: String): Float {
        val layoutInfo = listState.layoutInfo
        val itemInfo = layoutInfo.visibleItemsInfo.firstOrNull { it.key == activeId } ?: return 0f
        val desiredTop = (pointerYInContainer + layoutInfo.viewportStartOffset) - fingerOffsetInItem
        return desiredTop - itemInfo.offset
    }

    fun trySwapWhileDragging() {
        val activeId = draggingId ?: return
        val layoutInfo = listState.layoutInfo
        val visibleItems = layoutInfo.visibleItemsInfo
        val visibleByKey = visibleItems.associateBy { it.key }
        val currentInfo = visibleByKey[activeId] ?: return

        // Guard against stale layoutInfo before Compose completes relayout of the previous swap
        val expectedIdx = pendingSwapExpectedIndex
        if (expectedIdx != null) {
            if (currentInfo.index != expectedIdx) return
            pendingSwapExpectedIndex = null
        }

        val headerCount = if (flatItems.size > 1) 1 else 0
        val desiredVisualTop = (pointerYInContainer + layoutInfo.viewportStartOffset) - fingerOffsetInItem

        if (draggingIsParent) {
            val nodeIdx = localHierarchy.indexOfFirst { it.folder.id == activeId }
            if (nodeIdx < 0) return
            val activeNode = localHierarchy[nodeIdx]

            // Refresh dragged block height from live measurements (covers parent + all its subfolders)
            measureNodeBlockBounds(
                node = activeNode,
                visibleByKey = visibleByKey,
                fallbackSubHeightPx = defaultSubFolderHeightPx,
                spacingPx = listItemSpacingPx
            )?.let { bounds ->
                if (bounds.height > 0f) {
                    draggedBlockHeightPx = bounds.height
                }
            }

            val curStarred = activeNode.folder.isStarred
            val prevNode = if (nodeIdx > 0 && localHierarchy[nodeIdx - 1].folder.isStarred == curStarred) {
                localHierarchy[nodeIdx - 1]
            } else {
                null
            }
            val nextNode = if (nodeIdx < localHierarchy.lastIndex && localHierarchy[nodeIdx + 1].folder.isStarred == curStarred) {
                localHierarchy[nodeIdx + 1]
            } else {
                null
            }

            val prevBounds = prevNode?.let {
                measureNodeBlockBounds(it, visibleByKey, defaultSubFolderHeightPx, listItemSpacingPx)
            }
            val nextBounds = nextNode?.let {
                measureNodeBlockBounds(it, visibleByKey, defaultSubFolderHeightPx, listItemSpacingPx)
            }

            val direction = evaluateSwapDirection(
                draggedVisualTop = desiredVisualTop,
                draggedHeight = draggedBlockHeightPx,
                prevNeighbor = prevBounds,
                nextNeighbor = nextBounds,
                hysteresisPx = swapHysteresisPx
            )
            if (direction == SwapDirection.NONE) return

            val targetNodeIdx = if (direction == SwapDirection.DOWN) nodeIdx + 1 else nodeIdx - 1
            val oldStartLazy = headerCount + computeFlatIndexOfFolder(localHierarchy, activeId)
            val neighborNode = localHierarchy[targetNodeIdx]
            val neighborStartLazy = headerCount + computeFlatIndexOfFolder(localHierarchy, neighborNode.folder.id)
            val minAffected = minOf(oldStartLazy, neighborStartLazy)
            val maxAffected = maxOf(
                oldStartLazy + activeNode.children.size,
                neighborStartLazy + neighborNode.children.size
            )

            val firstVisIdx = listState.firstVisibleItemIndex
            val firstVisOffset = listState.firstVisibleItemScrollOffset

            val mutable = localHierarchy.toMutableList()
            val moved = mutable.removeAt(nodeIdx)
            mutable.add(targetNodeIdx, moved)
            localHierarchy = mutable

            val newParentFlatIdx = computeFlatIndexOfFolder(mutable, activeId)
            pendingSwapExpectedIndex = headerCount + newParentFlatIdx

            if (firstVisIdx in minAffected..maxAffected) {
                listState.requestScrollToItem(firstVisIdx, firstVisOffset)
            }

            haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
        } else {
            val parentId = draggingParentId ?: return
            val parentIdx = localHierarchy.indexOfFirst { it.folder.id == parentId }
            if (parentIdx < 0) return
            val parentNode = localHierarchy[parentIdx]
            val childIdx = parentNode.children.indexOfFirst { it.folder.id == activeId }
            if (childIdx < 0) return

            draggedBlockHeightPx = currentInfo.size.toFloat()

            val curStarred = parentNode.children[childIdx].folder.isStarred
            val prevBounds = if (childIdx > 0 && parentNode.children[childIdx - 1].folder.isStarred == curStarred) {
                visibleByKey[parentNode.children[childIdx - 1].folder.id]
                    ?.let { BlockBounds(it.offset.toFloat(), (it.offset + it.size).toFloat()) }
            } else {
                null
            }
            val nextBounds = if (childIdx < parentNode.children.lastIndex &&
                parentNode.children[childIdx + 1].folder.isStarred == curStarred
            ) {
                visibleByKey[parentNode.children[childIdx + 1].folder.id]
                    ?.let { BlockBounds(it.offset.toFloat(), (it.offset + it.size).toFloat()) }
            } else {
                null
            }

            val direction = evaluateSwapDirection(
                draggedVisualTop = desiredVisualTop,
                draggedHeight = draggedBlockHeightPx,
                prevNeighbor = prevBounds,
                nextNeighbor = nextBounds,
                hysteresisPx = swapHysteresisPx
            )
            if (direction == SwapDirection.NONE) return

            val targetChildIdx = if (direction == SwapDirection.DOWN) childIdx + 1 else childIdx - 1
            val oldLazyIdx = headerCount + computeFlatIndexOfFolder(localHierarchy, activeId)

            val firstVisIdx = listState.firstVisibleItemIndex
            val firstVisOffset = listState.firstVisibleItemScrollOffset

            val nextChildren = parentNode.children.toMutableList()
            val moved = nextChildren.removeAt(childIdx)
            nextChildren.add(targetChildIdx, moved)
            val mutable = localHierarchy.toMutableList()
            mutable[parentIdx] = parentNode.copy(children = nextChildren)
            localHierarchy = mutable

            val newLazyIdx = headerCount + computeFlatIndexOfFolder(mutable, activeId)
            pendingSwapExpectedIndex = newLazyIdx

            val minAffected = minOf(oldLazyIdx, newLazyIdx)
            val maxAffected = maxOf(oldLazyIdx, newLazyIdx)
            if (firstVisIdx in minAffected..maxAffected) {
                listState.requestScrollToItem(firstVisIdx, firstVisOffset)
            }

            haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
        }
    }

    // Per-frame quadratic edge auto-scroll & pending-swap catch-up while dragging
    LaunchedEffect(draggingId) {
        if (draggingId == null) return@LaunchedEffect
        var lastFrameNanos = 0L
        while (isActive && draggingId != null) {
            val frameNanos = withFrameNanos { it }
            val dtSec = if (lastFrameNanos == 0L) 0f else (frameNanos - lastFrameNanos) / 1_000_000_000f
            lastFrameNanos = frameNanos

            if (pendingSwapExpectedIndex != null) {
                trySwapWhileDragging()
            }

            val viewportHeight = listState.layoutInfo.viewportSize.height.toFloat()
            val delta = computeAutoScrollDeltaPx(
                pointerYInViewport = pointerYInContainer,
                viewportHeight = viewportHeight,
                edgeZonePx = autoScrollEdgePx,
                maxSpeedPxPerSec = maxAutoScrollSpeedPxPerSec,
                deltaTimeSec = dtSec,
                canScrollBackward = listState.canScrollBackward,
                canScrollForward = listState.canScrollForward
            )
            if (delta != 0f) {
                val consumed = listState.scrollBy(delta)
                if (consumed != 0f) {
                    trySwapWhileDragging()
                }
            }
        }
    }

    fun finishDrag(cancelled: Boolean) {
        val releasedId = draggingId ?: return
        val wasParent = draggingIsParent
        val startSettlingOffsetY = if (cancelled) 0f else computeCurrentDragTranslationY(releasedId)

        if (cancelled) {
            if (initialDragHierarchy.isNotEmpty()) {
                localHierarchy = initialDragHierarchy
            }
        } else {
            val orderedIds = flattenFolderHierarchyIds(localHierarchy)
            if (orderedIds != initialDragOrderedIds && orderedIds.size > 1) {
                pendingOrderedIds = orderedIds
                viewModel.reorderFolders(orderedIds)
            }
        }

        draggingId = null
        draggingIsParent = false
        draggingParentId = null
        pendingSwapExpectedIndex = null
        initialDragHierarchy = emptyList()
        initialDragOrderedIds = emptyList()

        if (!cancelled && startSettlingOffsetY != 0f) {
            settlingId = releasedId
            settlingIsParent = wasParent
            scope.launch {
                settlingOffset.snapTo(startSettlingOffsetY)
                settlingOffset.animateTo(
                    targetValue = 0f,
                    animationSpec = spring(
                        stiffness = Spring.StiffnessMediumLow,
                        dampingRatio = Spring.DampingRatioNoBouncy
                    )
                )
                if (settlingId == releasedId) {
                    settlingId = null
                    settlingIsParent = false
                }
            }
        }
    }

    SharedTransitionLayout(Modifier.fillMaxSize()) {
        Scaffold(
            modifier = Modifier.nestedScroll(topAppBarState.scrollBehavior.nestedScrollConnection),
            topBar = {
                PlatformStyleTopAppBar(
                    state = topAppBarState,
                    modifier = Modifier.pointerInput(Unit) {
                        detectTapGestures(onDoubleTap = {
                            scope.launch {
                                listState.animateScrollToItem(0)
                            }
                        })
                    },
                    title = { PlatformStyleTopAppBarTitle(stringResource(Res.string.folders)) },
                    navigationIcon = { PlatformStyleTopAppBarNavigationIcon(navigateUp) },
                    actions = {
                        TooltipIconButton(
                            hint = stringResource(Res.string.sort_by),
                            icon = Icons.Default.SortByAlpha,
                            onClick = { showSortDialog = true },
                        )
                    },
                    colors = TopAppBarDefaults.topAppBarColors()
                        .copy(containerColor = MaterialTheme.colorScheme.surfaceContainer)
                )
            },
            floatingActionButton = {
                AnimatedVisibility(
                    selectedFolder == null,
                    enter = EnterTransition.None,
                    exit = ExitTransition.None
                ) {
                    FloatingActionButton(
                        modifier = Modifier.sharedBounds(
                            sharedContentState = rememberSharedContentState(key = "-bounds"),
                            animatedVisibilityScope = this,
                            clipInOverlayDuringTransition = OverlayClip(FloatingActionButtonDefaults.shape)
                        ),
                        onClick = { selectedFolder = FolderEntity() }
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.CreateNewFolder,
                            contentDescription = null
                        )
                    }
                }
            },
            containerColor = MaterialTheme.colorScheme.surfaceContainer
        ) { innerPadding ->

            val layoutDirection = LocalLayoutDirection.current

            Box(
                Modifier
                    .padding(top = innerPadding.calculateTopPadding())
                    .fillMaxSize()
                    .background(
                        color = MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp)
                    )
                    .padding(
                        start = innerPadding.calculateStartPadding(layoutDirection),
                        end = innerPadding.calculateEndPadding(layoutDirection)
                    )
            ) {
                LazyColumn(
                    state = listState,
                    userScrollEnabled = draggingId == null,
                    contentPadding = PaddingValues(
                        top = 12.dp,
                        start = 16.dp,
                        end = 16.dp,
                        bottom = innerPadding.calculateBottomPadding() + 88.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxSize()
                        .onGloballyPositioned { coords ->
                            lazyColumnCoords = coords
                        }
                        .pointerInput(Unit) {
                            val startSlop = viewConfiguration.touchSlop * 0.35f
                            awaitEachGesture {
                                val down = awaitFirstDown(
                                    requireUnconsumed = false,
                                    pass = PointerEventPass.Initial
                                )
                                val hitFolderId = findDragHandleHitFolderId(
                                    position = down.position,
                                    layoutInfo = listState.layoutInfo,
                                    handleBounds = handleBoundsInContainer,
                                    leftSlopPx = handleHitLeftSlopPx,
                                    rightSlopPx = handleHitRightSlopPx
                                ) ?: return@awaitEachGesture

                                val target = resolveDragTarget(hitFolderId, localHierarchy)
                                    ?: return@awaitEachGesture

                                var started = false
                                var pointerId = down.id
                                val startPos = down.position
                                var lastY = startPos.y

                                try {
                                    while (true) {
                                        val event = awaitPointerEvent(pass = PointerEventPass.Initial)
                                        val change = event.changes.firstOrNull { it.id == pointerId }
                                            ?: event.changes.firstOrNull { it.pressed }?.also { pointerId = it.id }
                                            ?: break

                                        if (!change.pressed) {
                                            if (started) {
                                                change.consume()
                                                finishDrag(cancelled = false)
                                            }
                                            break
                                        }

                                        val dx = change.position.x - startPos.x
                                        val dy = change.position.y - startPos.y

                                        if (!started) {
                                            if (abs(dx) > abs(dy) * 1.6f && abs(dx) > viewConfiguration.touchSlop) {
                                                break
                                            }
                                            if (abs(dy) >= startSlop) {
                                                val layoutInfo = listState.layoutInfo
                                                val visibleByKey = layoutInfo.visibleItemsInfo.associateBy { it.key }
                                                val itemInfo = visibleByKey[hitFolderId] ?: break
                                                val contentY = change.position.y + layoutInfo.viewportStartOffset

                                                started = true
                                                change.consume()
                                                scope.launch { settlingOffset.stop() }
                                                settlingId = null
                                                settlingIsParent = false

                                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                draggingId = target.folderId
                                                draggingIsParent = target.isParent
                                                draggingParentId = target.parentId
                                                pointerYInContainer = change.position.y
                                                fingerOffsetInItem = contentY - itemInfo.offset
                                                draggedBlockHeightPx = if (target.isParent) {
                                                    val node = localHierarchy.firstOrNull { it.folder.id == target.folderId }
                                                    node?.let {
                                                        measureNodeBlockBounds(
                                                            node = it,
                                                            visibleByKey = visibleByKey,
                                                            fallbackSubHeightPx = defaultSubFolderHeightPx,
                                                            spacingPx = listItemSpacingPx
                                                        )?.height
                                                    } ?: itemInfo.size.toFloat()
                                                } else {
                                                    itemInfo.size.toFloat()
                                                }
                                                pendingSwapExpectedIndex = null
                                                initialDragHierarchy = localHierarchy
                                                initialDragOrderedIds = flattenFolderHierarchyIds(localHierarchy)
                                                lastY = change.position.y
                                                trySwapWhileDragging()
                                            }
                                        } else {
                                            change.consume()
                                            if (change.position.y != lastY) {
                                                lastY = change.position.y
                                                pointerYInContainer = change.position.y
                                                trySwapWhileDragging()
                                            }
                                        }
                                    }
                                } finally {
                                    if (started && draggingId == target.folderId) {
                                        finishDrag(cancelled = true)
                                    }
                                }
                            }
                        }
                ) {
                    if (flatItems.size > 1) {
                        item(key = "reorder_hint") {
                            Text(
                                text = stringResource(Res.string.drag_to_reorder_hint),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                            )
                        }
                    }

                    itemsIndexed(
                        items = flatItems,
                        key = { _, entry -> entry.folder.id }
                    ) { _, entry ->
                        val item = entry.item
                        val folderId = item.folder.id
                        val isDraggedPrimary = draggingId == folderId
                        val isDraggedChild = draggingIsParent && draggingId != null && item.folder.parentId == draggingId
                        val isInDraggedGroup = isDraggedPrimary || isDraggedChild

                        val isSettlingPrimary = settlingId == folderId
                        val isSettlingChild = settlingIsParent && settlingId != null && item.folder.parentId == settlingId
                        val isInSettlingGroup = isSettlingPrimary || isSettlingChild

                        val canDragThis = remember(localHierarchy, folderId) {
                            resolveDragTarget(folderId, localHierarchy) != null
                        }

                        val liftScale by animateFloatAsState(
                            targetValue = if (isInDraggedGroup) 1.015f else 1f,
                            animationSpec = spring(
                                stiffness = Spring.StiffnessMedium,
                                dampingRatio = Spring.DampingRatioNoBouncy
                            ),
                            label = "FolderDragScale"
                        )

                        DisposableEffect(folderId) {
                            onDispose {
                                handleBoundsInContainer.remove(folderId)
                            }
                        }

                        FolderItem(
                            modifier = Modifier
                                .padding(start = if (entry.isSubFolder) 24.dp else 0.dp)
                                .then(if (!isInDraggedGroup && !isInSettlingGroup) Modifier.animateItem() else Modifier)
                                .zIndex(if (isInDraggedGroup) 2f else if (isInSettlingGroup) 1.5f else 0f)
                                .graphicsLayer {
                                    if (isInDraggedGroup) {
                                        val activePrimaryId = draggingId
                                        if (activePrimaryId != null) {
                                            val layoutInfo = listState.layoutInfo
                                            val primaryInfo = layoutInfo.visibleItemsInfo.firstOrNull { it.key == activePrimaryId }
                                            if (primaryInfo != null) {
                                                val desiredTop =
                                                    (pointerYInContainer + layoutInfo.viewportStartOffset) - fingerOffsetInItem
                                                translationY = desiredTop - primaryInfo.offset
                                            }
                                        }
                                        scaleX = liftScale
                                        scaleY = liftScale
                                    } else if (isInSettlingGroup) {
                                        translationY = settlingOffset.value
                                        scaleX = liftScale
                                        scaleY = liftScale
                                    }
                                },
                            flatItem = entry,
                            visible = selectedFolder != item.folder,
                            isDragging = isDraggedPrimary,
                            isDraggedGroupChild = isDraggedChild,
                            canDrag = canDragThis,
                            onClick = {
                                if (draggingId == null) {
                                    selectedFolder = item.folder
                                }
                            },
                            onCreateSubFolder = if (!entry.isSubFolder) {
                                {
                                    if (draggingId == null) {
                                        selectedFolder = FolderEntity(parentId = item.folder.id)
                                    }
                                }
                            } else {
                                null
                            },
                            onTogglePin = {
                                if (draggingId == null) {
                                    haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                                    viewModel.toggleFolderPin(item.folder)
                                }
                            },
                            dragHandleModifier = Modifier.onGloballyPositioned { coords ->
                                val root = lazyColumnCoords
                                if (root != null && root.isAttached && coords.isAttached) {
                                    handleBoundsInContainer[folderId] =
                                        root.localBoundingBoxOf(coords, clipBounds = false)
                                }
                            }
                        )
                    }
                }

                LazyListCapsuleScrollbar(
                    state = listState,
                    totalItemCount = flatItems.size,
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .padding(top = 12.dp, bottom = innerPadding.calculateBottomPadding() + 16.dp),
                    bubbleLabelForIndex = { idx ->
                        flatItems.getOrNull(idx)?.folder?.name?.take(10)
                    }
                )
            }
        }

        BackHandler(selectedFolder != null) {
            selectedFolder = null
        }

        val allFolderEntities = remember(persistedFolders) { persistedFolders.map { it.folder } }
        val editingHasChildren = remember(selectedFolder, allFolderEntities) {
            val id = selectedFolder?.id.orEmpty()
            id.isNotBlank() && allFolderEntities.any { it.parentId == id }
        }
        val availableParents = remember(selectedFolder, allFolderEntities) {
            val id = selectedFolder?.id.orEmpty()
            eligibleParentFoldersFor(id, allFolderEntities)
        }

        ModifyFolderDialog(
            folder = selectedFolder,
            availableParentFolders = availableParents,
            hasChildren = editingHasChildren,
            onDismissRequest = { selectedFolder = null },
            onDeleteRequest = {
                deletingFolder = selectedFolder
                selectedFolder = null
            },
            onConfirm = {
                if (it.id.isEmpty()) viewModel.createFolder(it.copy(id = Uuid.random().toString()))
                else viewModel.updateFolder(it)
                selectedFolder = null
            }
        )

        deletingFolder?.let { target ->
            val childCount = persistedHierarchy.firstOrNull { it.folder.id == target.id }?.children?.size ?: 0
            if (childCount > 0) {
                DeleteParentFolderDialog(
                    folder = target,
                    childCount = childCount,
                    onDismissRequest = { deletingFolder = null },
                    onConfirm = { mode ->
                        viewModel.deleteParentFolder(target.id, mode)
                        deletingFolder = null
                    }
                )
            } else {
                WarningDialog(
                    message = stringResource(Res.string.deleting_a_folder_will_also_delete_all_the_notes_it_contains_and_they_cannot_be_restored_do_you_want_to_continue),
                    onDismissRequest = { deletingFolder = null },
                    onConfirm = { viewModel.deleteFolder(target) }
                )
            }
        }

        if (showSortDialog) {
            FolderSortOptionBottomSheet(
                oFolderSortType = viewModel.folderSortType,
                onDismissRequest = { showSortDialog = false },
                onSortTypeSelected = {
                    pendingOrderedIds = null
                    viewModel.setFolderSorting(it)
                }
            )
        }
    }
}

private fun findDragHandleHitFolderId(
    position: Offset,
    layoutInfo: LazyListLayoutInfo,
    handleBounds: Map<String, Rect>,
    leftSlopPx: Float,
    rightSlopPx: Float
): String? {
    val contentY = position.y + layoutInfo.viewportStartOffset
    val hitItem = layoutInfo.visibleItemsInfo.firstOrNull { info ->
        contentY >= info.offset && contentY <= info.offset + info.size
    } ?: return null
    val folderId = hitItem.key as? String ?: return null
    val rect = handleBounds[folderId] ?: return null
    return if (position.x >= rect.left - leftSlopPx && position.x <= rect.right + rightSlopPx) {
        folderId
    } else {
        null
    }
}

private fun resolveDragTarget(
    folderId: String,
    hierarchy: List<FolderTreeNode>
): FolderDragTarget? {
    val parentNode = hierarchy.firstOrNull { it.folder.id == folderId }
    if (parentNode != null) {
        val movableCount = hierarchy.count { it.folder.isStarred == parentNode.folder.isStarred }
        return if (movableCount > 1) {
            FolderDragTarget(folderId = folderId, isParent = true, parentId = null)
        } else {
            null
        }
    }
    for (node in hierarchy) {
        val child = node.children.firstOrNull { it.folder.id == folderId }
        if (child != null) {
            val movableCount = node.children.count { it.folder.isStarred == child.folder.isStarred }
            return if (movableCount > 1) {
                FolderDragTarget(folderId = folderId, isParent = false, parentId = node.folder.id)
            } else {
                null
            }
        }
    }
    return null
}

private fun computeFlatIndexOfFolder(
    hierarchy: List<FolderTreeNode>,
    folderId: String
): Int {
    var index = 0
    for (node in hierarchy) {
        if (node.folder.id == folderId) return index
        index++
        for (child in node.children) {
            if (child.folder.id == folderId) return index
            index++
        }
    }
    return -1
}

private fun measureNodeBlockBounds(
    node: FolderTreeNode,
    visibleByKey: Map<Any, LazyListItemInfo>,
    fallbackSubHeightPx: Float,
    spacingPx: Float
): BlockBounds? {
    val parentInfo = visibleByKey[node.folder.id]
    if (node.children.isEmpty()) {
        val info = parentInfo ?: return null
        return BlockBounds(info.offset.toFloat(), (info.offset + info.size).toFloat())
    }

    val childInfos = node.children.mapIndexedNotNull { idx, child ->
        visibleByKey[child.folder.id]?.let { idx to it }
    }
    if (parentInfo == null && childInfos.isEmpty()) return null

    val measuredSubHeight = childInfos.firstOrNull()?.second?.size?.toFloat() ?: fallbackSubHeightPx
    val step = measuredSubHeight + spacingPx

    val top = if (parentInfo != null) {
        parentInfo.offset.toFloat()
    } else {
        val (firstChildIdx, firstChildInfo) = childInfos.first()
        val estimatedParentStep = measuredSubHeight * 1.12f + spacingPx
        firstChildInfo.offset.toFloat() - estimatedParentStep - firstChildIdx * step
    }

    val bottom = if (childInfos.isNotEmpty() && childInfos.last().first == node.children.lastIndex) {
        val lastInfo = childInfos.last().second
        (lastInfo.offset + lastInfo.size).toFloat()
    } else if (childInfos.isNotEmpty()) {
        val (lastVisIdx, lastVisInfo) = childInfos.last()
        val remaining = node.children.lastIndex - lastVisIdx
        (lastVisInfo.offset + lastVisInfo.size).toFloat() + remaining * step
    } else {
        val p = parentInfo!!
        (p.offset + p.size).toFloat() + node.children.size * step
    }

    return BlockBounds(top = top, bottom = bottom)
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun SharedTransitionScope.FolderItem(
    modifier: Modifier = Modifier,
    flatItem: FlatFolderItem,
    visible: Boolean,
    isDragging: Boolean = false,
    isDraggedGroupChild: Boolean = false,
    canDrag: Boolean = true,
    onClick: () -> Unit,
    onCreateSubFolder: (() -> Unit)? = null,
    onTogglePin: () -> Unit,
    dragHandleModifier: Modifier = Modifier
) = AnimatedVisibility(
    modifier = modifier,
    visible = visible,
    enter = fadeIn() + scaleIn(),
    exit = fadeOut() + scaleOut()
) {
    val folder = flatItem.folder
    val folderColor = if (folder.colorValue != defaultFolderColor)
        Color(folder.colorValue)
    else MaterialTheme.colorScheme.primary

    val targetElevation = when {
        isDragging -> 8.dp
        isDraggedGroupChild -> 6.dp
        else -> 1.dp
    }
    val elevation by animateDpAsState(
        targetValue = targetElevation,
        animationSpec = spring(
            stiffness = Spring.StiffnessMedium,
            dampingRatio = Spring.DampingRatioNoBouncy
        ),
        label = "FolderCardElevation"
    )

    ElevatedCard(
        modifier = Modifier
            .fillMaxWidth()
            .sharedBounds(
                sharedContentState = rememberSharedContentState(key = "${folder.id}-bounds"),
                animatedVisibilityScope = this,
                clipInOverlayDuringTransition = OverlayClip(CardDefaults.elevatedShape)
            ),
        elevation = CardDefaults.elevatedCardElevation(
            defaultElevation = elevation
        ),
        onClick = onClick
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    folderColor.copy(
                        alpha = when {
                            isDragging -> 0.16f
                            isDraggedGroupChild -> 0.11f
                            flatItem.isSubFolder -> 0.05f
                            else -> 0.08f
                        }
                    )
                )
                .padding(horizontal = 14.dp, vertical = if (flatItem.isSubFolder) 10.dp else 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = if (flatItem.isSubFolder) Icons.Outlined.SubdirectoryArrowRight else Icons.Default.Folder,
                contentDescription = null,
                tint = folderColor,
                modifier = Modifier.size(if (flatItem.isSubFolder) 24.dp else 34.dp)
            )
            Spacer(modifier = Modifier.width(if (flatItem.isSubFolder) 10.dp else 14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = folder.name,
                        style = (if (flatItem.isSubFolder) MaterialTheme.typography.titleSmall else MaterialTheme.typography.titleMedium).copy(
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (flatItem.isEffectivelyExcludedFromAll) {
                        Icon(
                            imageVector = Icons.Outlined.VisibilityOff,
                            contentDescription = stringResource(Res.string.exclude_from_all_badge),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }
                val noteCountText = pluralStringResource(
                    Res.plurals.note_count,
                    flatItem.totalNoteCount,
                    flatItem.totalNoteCount
                )
                val hiddenTag = if (flatItem.isEffectivelyExcludedFromAll) {
                    stringResource(Res.string.exclude_from_all_badge)
                } else {
                    null
                }
                val subtitle = buildList {
                    add(noteCountText)
                    if (!flatItem.isSubFolder && flatItem.childCount > 0) {
                        add(stringResource(Res.string.subfolder_count_badge, flatItem.childCount))
                    }
                    if (hiddenTag != null) {
                        add(hiddenTag)
                    }
                }.joinToString(" · ")
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (onCreateSubFolder != null) {
                TooltipIconButton(
                    hint = stringResource(Res.string.new_subfolder),
                    icon = Icons.Outlined.CreateNewFolder,
                    onClick = onCreateSubFolder
                )
            }

            IconButton(onClick = onTogglePin) {
                Icon(
                    imageVector = if (folder.isStarred) Icons.Default.PushPin else Icons.Outlined.PushPin,
                    contentDescription = stringResource(
                        if (folder.isStarred) Res.string.unpin_folder else Res.string.pin_folder
                    ),
                    tint = if (folder.isStarred) FolderPinYellow else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                    modifier = Modifier
                        .size(20.dp)
                        .rotate(if (folder.isStarred) 42f else 0f)
                )
            }

            Box(
                modifier = dragHandleModifier
                    .padding(4.dp)
                    .size(36.dp),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.DragHandle,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(
                        alpha = if (canDrag) 0.72f else 0.28f
                    ),
                    modifier = Modifier.size(22.dp)
                )
            }
        }
    }
}

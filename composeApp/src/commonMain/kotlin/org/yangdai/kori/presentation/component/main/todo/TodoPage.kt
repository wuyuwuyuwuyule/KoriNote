package org.yangdai.kori.presentation.component.main.todo

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.outlined.Checklist
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material.icons.outlined.TaskAlt
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import kori.composeapp.generated.resources.Res
import kori.composeapp.generated.resources.todo_clear_short
import kori.composeapp.generated.resources.todo_completed_section
import kori.composeapp.generated.resources.todo_empty_subtitle
import kori.composeapp.generated.resources.todo_empty_title
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate
import org.jetbrains.compose.resources.stringResource
import org.yangdai.kori.data.local.entity.TodoEntity
import org.yangdai.kori.data.local.entity.TodoSubTask
import org.yangdai.kori.data.local.entity.decodeTodoSubTasks
import org.yangdai.kori.presentation.component.BlockBounds
import org.yangdai.kori.presentation.component.SwapDirection
import org.yangdai.kori.presentation.component.computeAutoScrollDeltaPx
import org.yangdai.kori.presentation.component.evaluateSwapDirection
import org.yangdai.kori.presentation.component.reconcilePendingOrder
import org.yangdai.kori.presentation.screen.main.todayLocalDate
import org.yangdai.kori.presentation.theme.LocalAppConfig

@Composable
fun TodoPage(
    todos: List<TodoEntity>,
    onToggleCompleted: (TodoEntity) -> Unit,
    onToggleSubTask: (TodoEntity, String) -> Unit,
    onClickTodo: (TodoEntity) -> Unit,
    onReorderTodos: (List<String>) -> Unit,
    onClearCompleted: (List<TodoEntity>) -> Unit,
    onDraggingChange: (Boolean) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val today = remember { todayLocalDate() }
    val listState = rememberLazyListState()

    val currentOnReorderTodos by rememberUpdatedState(onReorderTodos)
    val currentOnDraggingChange by rememberUpdatedState(onDraggingChange)

    val swapHysteresisPx = with(density) { 2.dp.toPx() }
    val autoScrollEdgePx = with(density) { 72.dp.toPx() }
    val maxAutoScrollSpeedPxPerSec = with(density) { 760.dp.toPx() }

    val persistedPinned = remember(todos) {
        todos.filter { !it.isCompleted && it.isPinned }
    }
    val persistedNormal = remember(todos) {
        todos.filter { !it.isCompleted && !it.isPinned }
    }
    val completedTodos = remember(todos) {
        todos.filter { it.isCompleted }
    }

    var localPinned by remember { mutableStateOf(persistedPinned) }
    var localNormal by remember { mutableStateOf(persistedNormal) }
    var pendingPinnedOrder by remember { mutableStateOf<List<String>?>(null) }
    var pendingNormalOrder by remember { mutableStateOf<List<String>?>(null) }

    // Viewport-space drag state
    var draggingId by remember { mutableStateOf<String?>(null) }
    var draggingIsPinned by remember { mutableStateOf(false) }
    var pointerYInContainer by remember { mutableFloatStateOf(0f) }
    var fingerOffsetInItem by remember { mutableFloatStateOf(0f) }
    var draggedItemHeightPx by remember { mutableFloatStateOf(0f) }
    var pendingSwapExpectedIndex by remember { mutableStateOf<Int?>(null) }
    var initialDragOrder by remember { mutableStateOf<List<String>>(emptyList()) }

    // Smooth drop-settling animation state
    var settlingId by remember { mutableStateOf<String?>(null) }
    val settlingOffset = remember { Animatable(0f) }

    var isCompletedExpanded by rememberSaveable { mutableStateOf(false) }
    val expandedSubTaskCardIds = remember { mutableStateMapOf<String, Boolean>() }

    // Reconcile persisted Room emissions with optimistic local reorder without drop-revert flash
    LaunchedEffect(persistedPinned, persistedNormal, draggingId, pendingPinnedOrder, pendingNormalOrder) {
        if (draggingId != null) return@LaunchedEffect

        val (resolvedPinned, clearPinned) = reconcilePendingOrder(
            persisted = persistedPinned,
            pendingOrderIds = pendingPinnedOrder,
            idOf = { it.id }
        )
        localPinned = resolvedPinned
        if (clearPinned) pendingPinnedOrder = null

        val (resolvedNormal, clearNormal) = reconcilePendingOrder(
            persisted = persistedNormal,
            pendingOrderIds = pendingNormalOrder,
            idOf = { it.id }
        )
        localNormal = resolvedNormal
        if (clearNormal) pendingNormalOrder = null
    }

    // Safety timeout in case persistence fails or is superseded without matching
    LaunchedEffect(pendingPinnedOrder, pendingNormalOrder) {
        if (pendingPinnedOrder != null || pendingNormalOrder != null) {
            delay(1_500L)
            pendingPinnedOrder = null
            pendingNormalOrder = null
        }
    }

    LaunchedEffect(draggingId) {
        currentOnDraggingChange(draggingId != null)
    }

    DisposableEffect(Unit) {
        onDispose {
            currentOnDraggingChange(false)
        }
    }

    fun computeCurrentTranslationY(itemId: String): Float {
        val layoutInfo = listState.layoutInfo
        val itemInfo = layoutInfo.visibleItemsInfo.firstOrNull { it.key == itemId } ?: return 0f
        val desiredTop = (pointerYInContainer + layoutInfo.viewportStartOffset) - fingerOffsetInItem
        return desiredTop - itemInfo.offset
    }

    fun trySwapWhileDragging() {
        val activeId = draggingId ?: return
        val group = if (draggingIsPinned) localPinned else localNormal
        val currentIndex = group.indexOfFirst { it.id == activeId }
        if (currentIndex < 0) return

        val layoutInfo = listState.layoutInfo
        val visibleItems = layoutInfo.visibleItemsInfo
        val currentInfo = visibleItems.firstOrNull { it.key == activeId } ?: return

        // Guard against stale layoutInfo before Compose has laid out the previous swap
        val expectedIdx = pendingSwapExpectedIndex
        if (expectedIdx != null) {
            if (currentInfo.index != expectedIdx) return
            pendingSwapExpectedIndex = null
        }

        // Keep dragged height exact even across multi-line / expanded-subtask items
        draggedItemHeightPx = currentInfo.size.toFloat()

        val desiredVisualTop = (pointerYInContainer + layoutInfo.viewportStartOffset) - fingerOffsetInItem

        val prevBounds = if (currentIndex > 0) {
            visibleItems.firstOrNull { it.key == group[currentIndex - 1].id }
                ?.let { BlockBounds(it.offset.toFloat(), (it.offset + it.size).toFloat()) }
        } else {
            null
        }
        val nextBounds = if (currentIndex < group.lastIndex) {
            visibleItems.firstOrNull { it.key == group[currentIndex + 1].id }
                ?.let { BlockBounds(it.offset.toFloat(), (it.offset + it.size).toFloat()) }
        } else {
            null
        }

        val direction = evaluateSwapDirection(
            draggedVisualTop = desiredVisualTop,
            draggedHeight = draggedItemHeightPx,
            prevNeighbor = prevBounds,
            nextNeighbor = nextBounds,
            hysteresisPx = swapHysteresisPx
        )
        if (direction == SwapDirection.NONE) return

        val targetIndex = if (direction == SwapDirection.DOWN) currentIndex + 1 else currentIndex - 1
        val normalStart = localPinned.size + if (localPinned.isNotEmpty() && localNormal.isNotEmpty()) 1 else 0
        val currentLazyIdx = if (draggingIsPinned) currentIndex else normalStart + currentIndex
        val targetLazyIdx = if (draggingIsPinned) targetIndex else normalStart + targetIndex

        val firstVisIdx = listState.firstVisibleItemIndex
        val firstVisOffset = listState.firstVisibleItemScrollOffset

        val mutable = group.toMutableList()
        val moved = mutable.removeAt(currentIndex)
        mutable.add(targetIndex, moved)
        if (draggingIsPinned) {
            localPinned = mutable
        } else {
            localNormal = mutable
        }
        pendingSwapExpectedIndex = targetLazyIdx

        // Preserve viewport scroll anchor when the first visible item participates in a swap
        val minAffected = minOf(currentLazyIdx, targetLazyIdx)
        val maxAffected = maxOf(currentLazyIdx, targetLazyIdx)
        if (firstVisIdx in minAffected..maxAffected) {
            listState.requestScrollToItem(firstVisIdx, firstVisOffset)
        }

        haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
    }

    // Per-frame edge auto-scroll & pending-swap catch-up while dragging
    LaunchedEffect(draggingId) {
        if (draggingId == null) return@LaunchedEffect
        var lastFrameNanos = 0L
        while (isActive && draggingId != null) {
            val frameNanos = withFrameNanos { it }
            val dtSec = if (lastFrameNanos == 0L) 0f else (frameNanos - lastFrameNanos) / 1_000_000_000f
            lastFrameNanos = frameNanos

            // Re-check swap once LazyColumn finishes laying out a prior swap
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

    fun finishDrag() {
        val releasedId = draggingId ?: return
        val wasPinned = draggingIsPinned
        val startSettlingOffsetY = computeCurrentTranslationY(releasedId)

        val finalGroup = if (wasPinned) localPinned else localNormal
        val finalOrder = finalGroup.map { it.id }
        if (finalOrder != initialDragOrder && finalOrder.size > 1) {
            if (wasPinned) {
                pendingPinnedOrder = finalOrder
            } else {
                pendingNormalOrder = finalOrder
            }
            currentOnReorderTodos(finalOrder)
        }

        draggingId = null
        pendingSwapExpectedIndex = null
        initialDragOrder = emptyList()

        if (startSettlingOffsetY != 0f) {
            settlingId = releasedId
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
                }
            }
        }
    }

    if (todos.isEmpty()) {
        Box(
            modifier = modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(horizontal = 32.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                    modifier = Modifier.size(72.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Outlined.TaskAlt,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(34.dp)
                        )
                    }
                }
                Spacer(Modifier.height(16.dp))
                Text(
                    text = stringResource(Res.string.todo_empty_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = stringResource(Res.string.todo_empty_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        return
    }

    val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    LazyColumn(
        state = listState,
        userScrollEnabled = draggingId == null,
        contentPadding = PaddingValues(
            start = 14.dp,
            end = 14.dp,
            top = 12.dp,
            bottom = navBarBottom + 96.dp
        ),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                detectDragGesturesAfterLongPress(
                    onDragStart = { startOffset ->
                        val layoutInfo = listState.layoutInfo
                        val contentY = startOffset.y + layoutInfo.viewportStartOffset
                        val hitItem = layoutInfo.visibleItemsInfo.firstOrNull { info ->
                            contentY >= info.offset && contentY <= info.offset + info.size
                        } ?: return@detectDragGesturesAfterLongPress
                        val hitKey = hitItem.key as? String ?: return@detectDragGesturesAfterLongPress

                        val pinnedIdx = localPinned.indexOfFirst { it.id == hitKey }
                        val normalIdx = if (pinnedIdx < 0) localNormal.indexOfFirst { it.id == hitKey } else -1

                        val isPinnedTarget = pinnedIdx >= 0
                        val canDrag = (isPinnedTarget && localPinned.size > 1) ||
                            (normalIdx >= 0 && localNormal.size > 1)
                        if (!canDrag) return@detectDragGesturesAfterLongPress

                        scope.launch { settlingOffset.stop() }
                        settlingId = null

                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        draggingId = hitKey
                        draggingIsPinned = isPinnedTarget
                        pointerYInContainer = startOffset.y
                        fingerOffsetInItem = contentY - hitItem.offset
                        draggedItemHeightPx = hitItem.size.toFloat()
                        pendingSwapExpectedIndex = null
                        initialDragOrder = (if (isPinnedTarget) localPinned else localNormal).map { it.id }
                    },
                    onDrag = { change, _ ->
                        if (draggingId != null) {
                            change.consume()
                            pointerYInContainer = change.position.y
                            trySwapWhileDragging()
                        }
                    },
                    onDragEnd = { finishDrag() },
                    onDragCancel = { finishDrag() }
                )
            }
    ) {
        // Active Pinned group
        items(
            items = localPinned,
            key = { it.id }
        ) { todo ->
            val isDragging = draggingId == todo.id
            val isSettling = settlingId == todo.id
            val liftScale by animateFloatAsState(
                targetValue = if (isDragging) 1.02f else 1f,
                animationSpec = spring(
                    stiffness = Spring.StiffnessMedium,
                    dampingRatio = Spring.DampingRatioNoBouncy
                ),
                label = "TodoDragScale"
            )
            TodoItemCard(
                todo = todo,
                today = today,
                isDragging = isDragging,
                interactionEnabled = draggingId == null,
                isSubTasksExpanded = expandedSubTaskCardIds[todo.id] == true,
                onToggleSubTasksExpanded = {
                    if (draggingId == null) {
                        expandedSubTaskCardIds[todo.id] = !(expandedSubTaskCardIds[todo.id] == true)
                    }
                },
                onToggleCompleted = {
                    if (draggingId == null) {
                        haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                        onToggleCompleted(todo)
                    }
                },
                onToggleSubTask = { subId ->
                    if (draggingId == null) {
                        haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                        onToggleSubTask(todo, subId)
                    }
                },
                onClick = {
                    if (draggingId == null) {
                        onClickTodo(todo)
                    }
                },
                modifier = Modifier
                    .then(if (!isDragging && !isSettling) Modifier.animateItem() else Modifier)
                    .zIndex(if (isDragging) 2f else if (isSettling) 1.5f else 0f)
                    .graphicsLayer {
                        if (isDragging) {
                            val layoutInfo = listState.layoutInfo
                            val itemInfo = layoutInfo.visibleItemsInfo.firstOrNull { it.key == todo.id }
                            if (itemInfo != null) {
                                val desiredTop =
                                    (pointerYInContainer + layoutInfo.viewportStartOffset) - fingerOffsetInItem
                                translationY = desiredTop - itemInfo.offset
                            }
                            scaleX = liftScale
                            scaleY = liftScale
                        } else if (isSettling) {
                            translationY = settlingOffset.value
                            scaleX = liftScale
                            scaleY = liftScale
                        }
                    }
            )
        }

        if (localPinned.isNotEmpty() && localNormal.isNotEmpty()) {
            item(key = "pinned_divider") {
                Spacer(Modifier.height(2.dp))
            }
        }

        // Active Normal group
        items(
            items = localNormal,
            key = { it.id }
        ) { todo ->
            val isDragging = draggingId == todo.id
            val isSettling = settlingId == todo.id
            val liftScale by animateFloatAsState(
                targetValue = if (isDragging) 1.02f else 1f,
                animationSpec = spring(
                    stiffness = Spring.StiffnessMedium,
                    dampingRatio = Spring.DampingRatioNoBouncy
                ),
                label = "TodoDragScale"
            )
            TodoItemCard(
                todo = todo,
                today = today,
                isDragging = isDragging,
                interactionEnabled = draggingId == null,
                isSubTasksExpanded = expandedSubTaskCardIds[todo.id] == true,
                onToggleSubTasksExpanded = {
                    if (draggingId == null) {
                        expandedSubTaskCardIds[todo.id] = !(expandedSubTaskCardIds[todo.id] == true)
                    }
                },
                onToggleCompleted = {
                    if (draggingId == null) {
                        haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                        onToggleCompleted(todo)
                    }
                },
                onToggleSubTask = { subId ->
                    if (draggingId == null) {
                        haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                        onToggleSubTask(todo, subId)
                    }
                },
                onClick = {
                    if (draggingId == null) {
                        onClickTodo(todo)
                    }
                },
                modifier = Modifier
                    .then(if (!isDragging && !isSettling) Modifier.animateItem() else Modifier)
                    .zIndex(if (isDragging) 2f else if (isSettling) 1.5f else 0f)
                    .graphicsLayer {
                        if (isDragging) {
                            val layoutInfo = listState.layoutInfo
                            val itemInfo = layoutInfo.visibleItemsInfo.firstOrNull { it.key == todo.id }
                            if (itemInfo != null) {
                                val desiredTop =
                                    (pointerYInContainer + layoutInfo.viewportStartOffset) - fingerOffsetInItem
                                translationY = desiredTop - itemInfo.offset
                            }
                            scaleX = liftScale
                            scaleY = liftScale
                        } else if (isSettling) {
                            translationY = settlingOffset.value
                            scaleX = liftScale
                            scaleY = liftScale
                        }
                    }
            )
        }

        // Collapsible Completed section
        if (completedTodos.isNotEmpty()) {
            item(key = "completed_header") {
                val chevronRotation by animateFloatAsState(
                    targetValue = if (isCompletedExpanded) 180f else 0f,
                    label = "CompletedChevron"
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = if (localPinned.isNotEmpty() || localNormal.isNotEmpty()) 8.dp else 0.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(enabled = draggingId == null) { isCompletedExpanded = !isCompletedExpanded }
                        .padding(horizontal = 6.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.ExpandMore,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .size(20.dp)
                            .rotate(chevronRotation)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = stringResource(Res.string.todo_completed_section, completedTodos.size),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                    if (isCompletedExpanded) {
                        TextButton(
                            onClick = {
                                if (draggingId == null) {
                                    onClearCompleted(completedTodos)
                                }
                            },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = stringResource(Res.string.todo_clear_short),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            }

            if (isCompletedExpanded) {
                items(
                    items = completedTodos,
                    key = { it.id }
                ) { todo ->
                    TodoItemCard(
                        todo = todo,
                        today = today,
                        isDragging = false,
                        interactionEnabled = draggingId == null,
                        isSubTasksExpanded = expandedSubTaskCardIds[todo.id] == true,
                        onToggleSubTasksExpanded = {
                            if (draggingId == null) {
                                expandedSubTaskCardIds[todo.id] = !(expandedSubTaskCardIds[todo.id] == true)
                            }
                        },
                        onToggleCompleted = {
                            if (draggingId == null) {
                                haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                                onToggleCompleted(todo)
                            }
                        },
                        onToggleSubTask = { subId ->
                            if (draggingId == null) {
                                haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                                onToggleSubTask(todo, subId)
                            }
                        },
                        onClick = {
                            if (draggingId == null) {
                                onClickTodo(todo)
                            }
                        },
                        modifier = Modifier.animateItem()
                    )
                }
            }
        }
    }
}

@Composable
private fun TodoItemCard(
    todo: TodoEntity,
    today: LocalDate,
    isDragging: Boolean,
    interactionEnabled: Boolean,
    isSubTasksExpanded: Boolean,
    onToggleSubTasksExpanded: () -> Unit,
    onToggleCompleted: () -> Unit,
    onToggleSubTask: (String) -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isDark = LocalAppConfig.current.darkMode
    val subTasks = remember(todo.subtasksJson) { decodeTodoSubTasks(todo.subtasksJson) }
    val parsedDueDate = remember(todo.dueDate) { parseTodoDueDate(todo.dueDate) }

    val cardColor = when {
        isDragging -> MaterialTheme.colorScheme.surfaceContainerHighest
        isDark -> MaterialTheme.colorScheme.surfaceContainerHigh
        else -> MaterialTheme.colorScheme.surfaceContainerLowest
    }
    val border = if (isDragging) {
        BorderStroke(1.2.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.65f))
    } else if (!isDark) {
        BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
    } else {
        null
    }
    val elevation by animateDpAsState(
        targetValue = if (isDragging) 10.dp else 0.dp,
        animationSpec = spring(
            stiffness = Spring.StiffnessMedium,
            dampingRatio = Spring.DampingRatioNoBouncy
        ),
        label = "TodoDragElevation"
    )

    val expandRotation by animateFloatAsState(
        targetValue = if (isSubTasksExpanded) 180f else 0f,
        label = "SubTaskChevron"
    )

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .alpha(if (todo.isCompleted) 0.72f else 1f),
        shape = RoundedCornerShape(16.dp),
        color = cardColor,
        border = border,
        shadowElevation = elevation
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(enabled = interactionEnabled, onClick = onClick)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 6.dp, end = 10.dp, top = 10.dp, bottom = 10.dp),
                verticalAlignment = Alignment.Top
            ) {
                IconButton(
                    onClick = onToggleCompleted,
                    modifier = Modifier.size(38.dp)
                ) {
                    Icon(
                        imageVector = if (todo.isCompleted) {
                            Icons.Filled.CheckCircle
                        } else {
                            Icons.Outlined.RadioButtonUnchecked
                        },
                        contentDescription = null,
                        tint = if (todo.isCompleted) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f)
                        },
                        modifier = Modifier.size(22.dp)
                    )
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(top = 7.dp, start = 2.dp, end = 4.dp)
                ) {
                    Text(
                        text = todo.title,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Medium,
                        color = if (todo.isCompleted) {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                        textDecoration = if (todo.isCompleted) {
                            TextDecoration.LineThrough
                        } else {
                            TextDecoration.None
                        },
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis
                    )

                    if (todo.note.isNotBlank()) {
                        Spacer(Modifier.height(3.dp))
                        Text(
                            text = todo.note.replace('\n', ' '),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    val hasMetaRow = parsedDueDate != null || subTasks.isNotEmpty() || (todo.isPinned && !todo.isCompleted)
                    if (hasMetaRow) {
                        Spacer(Modifier.height(7.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (todo.isPinned && !todo.isCompleted) {
                                Icon(
                                    imageVector = Icons.Filled.PushPin,
                                    contentDescription = null,
                                    tint = TodoPinYellow,
                                    modifier = Modifier
                                        .size(14.dp)
                                        .rotate(40f)
                                )
                            }

                            if (parsedDueDate != null) {
                                DueDateChip(
                                    dueDate = parsedDueDate,
                                    isCompleted = todo.isCompleted,
                                    today = today
                                )
                            }

                            if (subTasks.isNotEmpty()) {
                                val doneCount = subTasks.count { it.isCompleted }
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable(enabled = interactionEnabled, onClick = onToggleSubTasksExpanded)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Checklist,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(13.dp)
                                        )
                                        Text(
                                            text = "$doneCount/${subTasks.size}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                if (subTasks.isNotEmpty()) {
                    IconButton(
                        onClick = onToggleSubTasksExpanded,
                        modifier = Modifier.size(34.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.ExpandMore,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .size(20.dp)
                                .rotate(expandRotation)
                        )
                    }
                }
            }

            // Inline expandable sub-tasks
            AnimatedVisibility(
                visible = isSubTasksExpanded && subTasks.isNotEmpty(),
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 42.dp, end = 14.dp, bottom = 10.dp)
                ) {
                    HorizontalDivider(
                        thickness = 0.5.dp,
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                        modifier = Modifier.padding(bottom = 6.dp)
                    )
                    subTasks.forEach { subTask ->
                        InlineSubTaskRow(
                            subTask = subTask,
                            interactionEnabled = interactionEnabled,
                            onToggle = { onToggleSubTask(subTask.id) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun InlineSubTaskRow(
    subTask: TodoSubTask,
    interactionEnabled: Boolean,
    onToggle: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .clickable(enabled = interactionEnabled, onClick = onToggle)
            .padding(vertical = 4.dp, horizontal = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = if (subTask.isCompleted) {
                Icons.Filled.CheckCircle
            } else {
                Icons.Outlined.RadioButtonUnchecked
            },
            contentDescription = null,
            tint = if (subTask.isCompleted) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
            },
            modifier = Modifier.size(17.dp)
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = subTask.title,
            style = MaterialTheme.typography.bodySmall,
            color = if (subTask.isCompleted) {
                MaterialTheme.colorScheme.onSurfaceVariant
            } else {
                MaterialTheme.colorScheme.onSurface
            },
            textDecoration = if (subTask.isCompleted) {
                TextDecoration.LineThrough
            } else {
                TextDecoration.None
            },
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
    }
}

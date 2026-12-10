package org.yangdai.kori.presentation.component

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitVerticalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.verticalDrag
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.fastRoundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.yangdai.kori.presentation.theme.LocalAppConfig
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.time.Duration.Companion.milliseconds

@Composable
expect fun VerticalScrollbar(modifier: Modifier, state: LazyGridState)

@Composable
expect fun HorizontalScrollbar(modifier: Modifier, state: LazyListState)

@Composable
expect fun VerticalScrollbar(modifier: Modifier, state: ScrollState)

private val BubbleShape = RoundedCornerShape(
    topStart = 18.dp,
    bottomStart = 18.dp,
    topEnd = 18.dp,
    bottomEnd = 4.dp
)

/**
 * 极简隐形细胶囊侧边垂直滚动条：
 * - 静止自动淡出隐藏，不遮挡内容
 * - 滚动时柔和淡入（3.5dp 细胶囊）
 * - 拖拽时微微加粗（6dp）并切换为主题色高亮，支持可选震动反馈与浮标气泡提示
 */
@Composable
fun MinimalistCapsuleScrollbar(
    scrollFraction: Float,
    thumbSizeFraction: Float,
    canScroll: Boolean,
    isScrolling: Boolean,
    onDragFraction: (Float) -> Unit,
    modifier: Modifier = Modifier,
    scrollActivityKey: Any = scrollFraction,
    bubbleLabelProvider: (Float) -> String? = { null },
    onDragStateChanged: (Boolean) -> Unit = {},
    idleWidth: Dp = 3.5.dp,
    draggingWidth: Dp = 6.dp,
    thumbMinHeight: Dp = 42.dp,
    hideDelayMillis: Long = 1100L
) {
    if (!canScroll) return

    val hapticEnabled = LocalAppConfig.current.scrollbarHapticEnabled
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current

    var isVisible by remember { mutableStateOf(false) }
    var isDragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(scrollFraction.coerceIn(0f, 1f)) }
    var hasSeenFirstActivity by remember { mutableStateOf(false) }
    var lastActivityKey by remember { mutableStateOf(scrollActivityKey) }
    var lastBubbleForHaptic by remember { mutableStateOf<String?>(null) }

    val latestCanScroll by rememberUpdatedState(canScroll)
    val latestIsVisible by rememberUpdatedState(isVisible)
    val latestHapticEnabled by rememberUpdatedState(hapticEnabled)
    val latestOnDragFraction by rememberUpdatedState(onDragFraction)
    val latestOnDragStateChanged by rememberUpdatedState(onDragStateChanged)
    val latestBubbleLabelProvider by rememberUpdatedState(bubbleLabelProvider)

    // Keep visibility alive during active scrolling or dragging, then fade out gracefully.
    LaunchedEffect(isScrolling, isDragging, scrollActivityKey) {
        val keyChanged = scrollActivityKey != lastActivityKey
        lastActivityKey = scrollActivityKey
        if (!hasSeenFirstActivity) {
            hasSeenFirstActivity = true
            if (!isScrolling && !isDragging) return@LaunchedEffect
        }
        if (isScrolling || isDragging || keyChanged) {
            isVisible = true
            if (!isScrolling && !isDragging) {
                delay(hideDelayMillis.milliseconds)
                isVisible = false
            }
        } else {
            delay(hideDelayMillis.milliseconds)
            isVisible = false
        }
    }

    val clampedFraction = (if (isDragging) dragFraction else scrollFraction).coerceIn(0f, 1f)
    val alpha by animateFloatAsState(
        targetValue = if (isVisible || isDragging) 1f else 0f,
        animationSpec = tween(
            durationMillis = if (isVisible || isDragging) 160 else 280,
            easing = FastOutSlowInEasing
        ),
        label = "capsuleScrollbarAlpha"
    )
    val thumbWidth by animateDpAsState(
        targetValue = if (isDragging) draggingWidth else idleWidth,
        animationSpec = tween(durationMillis = 150, easing = FastOutSlowInEasing),
        label = "capsuleScrollbarWidth"
    )
    val thumbColor by animateColorAsState(
        targetValue = if (isDragging) {
            MaterialTheme.colorScheme.primary.copy(alpha = 0.90f)
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.42f)
        },
        animationSpec = tween(durationMillis = 150),
        label = "capsuleScrollbarColor"
    )

    val bubbleText = remember(isDragging, dragFraction, clampedFraction) {
        if (isDragging) latestBubbleLabelProvider(clampedFraction)?.takeIf { it.isNotBlank() } else null
    }

    LaunchedEffect(isDragging, bubbleText, hapticEnabled) {
        if (!isDragging) {
            lastBubbleForHaptic = null
            return@LaunchedEffect
        }
        if (bubbleText != null && lastBubbleForHaptic != null && bubbleText != lastBubbleForHaptic) {
            if (hapticEnabled) {
                haptic.performHapticFeedback(HapticFeedbackType.SegmentFrequentTick)
            }
        }
        if (bubbleText != null) {
            lastBubbleForHaptic = bubbleText
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxHeight()
            .width(216.dp)
    ) {
        val trackHeightPx = with(density) { maxHeight.toPx() }.coerceAtLeast(1f)
        val thumbMinHeightPx = with(density) { thumbMinHeight.toPx() }
        val maxThumbHeightPx = (trackHeightPx * 0.42f).coerceAtLeast(thumbMinHeightPx)
        val thumbHeightPx = (trackHeightPx * thumbSizeFraction.coerceIn(0.06f, 0.45f))
            .coerceIn(thumbMinHeightPx, maxThumbHeightPx)
        val travelPx = (trackHeightPx - thumbHeightPx).coerceAtLeast(1f)
        val thumbTopPx = clampedFraction * travelPx

        val latestThumbHeightPx by rememberUpdatedState(thumbHeightPx)
        val latestTravelPx by rememberUpdatedState(travelPx)

        // Slim right-edge vertical drag strip: never intercepts taps or horizontal back gestures.
        Box(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .fillMaxHeight()
                .width(26.dp)
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        if (!latestCanScroll || !latestIsVisible) return@awaitEachGesture

                        val changeAfterSlop = awaitVerticalTouchSlopOrCancellation(down.id) { change, _ ->
                            // Only claim vertical drag when the drag is predominantly vertical
                            val delta = change.positionChange()
                            if (abs(delta.y) >= abs(delta.x)) {
                                change.consume()
                            }
                        } ?: return@awaitEachGesture

                        isDragging = true
                        isVisible = true
                        latestOnDragStateChanged(true)
                        if (latestHapticEnabled) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }

                        fun updateFromPointerY(y: Float) {
                            val nextFraction = ((y - latestThumbHeightPx / 2f) / latestTravelPx)
                                .coerceIn(0f, 1f)
                            dragFraction = nextFraction
                            latestOnDragFraction(nextFraction)
                        }

                        updateFromPointerY(changeAfterSlop.position.y)

                        try {
                            verticalDrag(changeAfterSlop.id) { dragChange ->
                                dragChange.consume()
                                updateFromPointerY(dragChange.position.y)
                            }
                        } finally {
                            isDragging = false
                            latestOnDragStateChanged(false)
                        }
                    }
                }
        ) {
            if (alpha > 0.005f) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(end = 3.dp)
                        .offset { IntOffset(x = 0, y = thumbTopPx.fastRoundToInt()) }
                        .width(thumbWidth)
                        .height(with(density) { thumbHeightPx.toDp() })
                        .background(
                            color = thumbColor.copy(alpha = thumbColor.alpha * alpha),
                            shape = CircleShape
                        )
                )
            }
        }

        // Optional drag indicator bubble floating cleanly to the left of the thumb
        val bubbleHeightPx = with(density) { 34.dp.toPx() }
        val bubbleY = (thumbTopPx + thumbHeightPx / 2f - bubbleHeightPx / 2f)
            .coerceIn(
                with(density) { 8.dp.toPx() },
                (trackHeightPx - bubbleHeightPx - with(density) { 8.dp.toPx() })
                    .coerceAtLeast(with(density) { 8.dp.toPx() })
            )

        AnimatedVisibility(
            visible = isDragging && !bubbleText.isNullOrBlank(),
            enter = fadeIn(tween(120)) + scaleIn(
                initialScale = 0.88f,
                transformOrigin = TransformOrigin(1f, 0.5f),
                animationSpec = tween(140)
            ),
            exit = fadeOut(tween(140)) + scaleOut(
                targetScale = 0.90f,
                transformOrigin = TransformOrigin(1f, 0.5f),
                animationSpec = tween(140)
            ),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(end = 18.dp)
                .offset { IntOffset(x = 0, y = bubbleY.fastRoundToInt()) }
        ) {
            Surface(
                shape = BubbleShape,
                color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.96f),
                tonalElevation = 4.dp,
                shadowElevation = 3.dp,
                border = BorderStroke(
                    width = 0.5.dp,
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
                )
            ) {
                Text(
                    text = bubbleText.orEmpty(),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .widthIn(max = 184.dp)
                        .padding(horizontal = 12.dp, vertical = 7.dp)
                )
            }
        }
    }
}

/**
 * 适用于普通 ScrollState 的极简隐形细胶囊垂直滚动条（带百分比浮标）。
 */
@Composable
fun Scrollbar(
    modifier: Modifier,
    state: ScrollState,
    hideDelayMillis: Long = 1100L
) {
    val maxVal = state.maxValue
    val canScroll = maxVal > 0 && maxVal != Int.MAX_VALUE
    if (!canScroll) return

    val scope = rememberCoroutineScope()
    val viewport = state.viewportSize.coerceAtLeast(1)
    val scrollFraction = (state.value.toFloat() / maxVal.toFloat()).coerceIn(0f, 1f)
    val thumbSizeFraction = (viewport.toFloat() / (viewport + maxVal).toFloat()).coerceIn(0.08f, 0.45f)

    MinimalistCapsuleScrollbar(
        modifier = modifier,
        scrollFraction = scrollFraction,
        thumbSizeFraction = thumbSizeFraction,
        canScroll = true,
        isScrolling = state.isScrollInProgress,
        scrollActivityKey = state.value,
        bubbleLabelProvider = { frac -> "${(frac * 100f).roundToInt()}%" },
        onDragFraction = { frac ->
            val target = (frac * maxVal).roundToInt().coerceIn(0, maxVal)
            scope.launch {
                state.scrollTo(target)
            }
        },
        hideDelayMillis = hideDelayMillis
    )
}

/**
 * 适用于首页 LazyVerticalStaggeredGrid 的极简隐形细胶囊垂直滚动条（带年月/置顶浮标）。
 */
@Composable
fun StaggeredGridScrollbar(
    state: LazyStaggeredGridState,
    totalItemCount: Int,
    modifier: Modifier = Modifier,
    bubbleLabelForIndex: (Int) -> String? = { null }
) {
    if (totalItemCount <= 0) return

    val scope = rememberCoroutineScope()
    var lastScrolledIndex by remember { mutableIntStateOf(-1) }

    val scrollInfo by remember(state, totalItemCount) {
        derivedStateOf {
            val layoutInfo = state.layoutInfo
            val visible = layoutInfo.visibleItemsInfo
            val canScroll = state.canScrollForward || state.canScrollBackward
            val visibleCount = visible.size.coerceAtLeast(1)
            val scrollableItems = (totalItemCount - visibleCount).coerceAtLeast(1)
            val fraction = when {
                !canScroll -> 0f
                !state.canScrollBackward -> 0f
                !state.canScrollForward -> 1f
                else -> {
                    val firstItem = visible.minByOrNull { it.index }
                    val itemHeight = firstItem?.size?.height?.coerceAtLeast(1) ?: 1
                    val partial = (state.firstVisibleItemScrollOffset.toFloat() / itemHeight.toFloat())
                        .coerceIn(0f, 1f)
                    ((state.firstVisibleItemIndex + partial) / scrollableItems.toFloat())
                        .coerceIn(0f, 1f)
                }
            }
            val thumbFrac = (visibleCount.toFloat() / totalItemCount.toFloat()).coerceIn(0.08f, 0.45f)
            Triple(canScroll, fraction, thumbFrac)
        }
    }

    val (canScroll, fraction, thumbFrac) = scrollInfo
    if (!canScroll) return

    val activityKey = (state.firstVisibleItemIndex * 1000) + (state.firstVisibleItemScrollOffset / 16)

    MinimalistCapsuleScrollbar(
        modifier = modifier,
        scrollFraction = fraction,
        thumbSizeFraction = thumbFrac,
        canScroll = true,
        isScrolling = state.isScrollInProgress,
        scrollActivityKey = activityKey,
        bubbleLabelProvider = { dragFrac ->
            val maxIndex = (totalItemCount - 1).coerceAtLeast(0)
            val targetIdx = (dragFrac * maxIndex).roundToInt().coerceIn(0, maxIndex)
            bubbleLabelForIndex(targetIdx)
        },
        onDragFraction = { dragFrac ->
            val maxIndex = (totalItemCount - 1).coerceAtLeast(0)
            val targetIdx = (dragFrac * maxIndex).roundToInt().coerceIn(0, maxIndex)
            if (targetIdx != lastScrolledIndex) {
                lastScrolledIndex = targetIdx
                scope.launch {
                    state.scrollToItem(targetIdx)
                }
            }
        },
        onDragStateChanged = { dragging ->
            if (!dragging) {
                lastScrolledIndex = -1
            }
        }
    )
}

/**
 * 适用于 LazyColumn（如文件夹管理页）的极简隐形细胶囊垂直滚动条。
 */
@Composable
fun LazyListCapsuleScrollbar(
    state: LazyListState,
    totalItemCount: Int,
    modifier: Modifier = Modifier,
    bubbleLabelForIndex: (Int) -> String? = { null }
) {
    if (totalItemCount <= 0) return

    val scope = rememberCoroutineScope()
    var lastScrolledIndex by remember { mutableIntStateOf(-1) }

    val scrollInfo by remember(state, totalItemCount) {
        derivedStateOf {
            val layoutInfo = state.layoutInfo
            val visible = layoutInfo.visibleItemsInfo
            val canScroll = state.canScrollForward || state.canScrollBackward
            val visibleCount = visible.size.coerceAtLeast(1)
            val scrollableItems = (totalItemCount - visibleCount).coerceAtLeast(1)
            val fraction = when {
                !canScroll -> 0f
                !state.canScrollBackward -> 0f
                !state.canScrollForward -> 1f
                else -> {
                    val firstItem = visible.firstOrNull()
                    val itemHeight = firstItem?.size?.coerceAtLeast(1) ?: 1
                    val partial = (state.firstVisibleItemScrollOffset.toFloat() / itemHeight.toFloat())
                        .coerceIn(0f, 1f)
                    ((state.firstVisibleItemIndex + partial) / scrollableItems.toFloat())
                        .coerceIn(0f, 1f)
                }
            }
            val thumbFrac = (visibleCount.toFloat() / totalItemCount.toFloat()).coerceIn(0.08f, 0.45f)
            Triple(canScroll, fraction, thumbFrac)
        }
    }

    val (canScroll, fraction, thumbFrac) = scrollInfo
    if (!canScroll) return

    val activityKey = (state.firstVisibleItemIndex * 1000) + (state.firstVisibleItemScrollOffset / 16)

    MinimalistCapsuleScrollbar(
        modifier = modifier,
        scrollFraction = fraction,
        thumbSizeFraction = thumbFrac,
        canScroll = true,
        isScrolling = state.isScrollInProgress,
        scrollActivityKey = activityKey,
        bubbleLabelProvider = { dragFrac ->
            val maxIndex = (totalItemCount - 1).coerceAtLeast(0)
            val targetIdx = (dragFrac * maxIndex).roundToInt().coerceIn(0, maxIndex)
            bubbleLabelForIndex(targetIdx)
        },
        onDragFraction = { dragFrac ->
            val maxIndex = (totalItemCount - 1).coerceAtLeast(0)
            val targetIdx = (dragFrac * maxIndex).roundToInt().coerceIn(0, maxIndex)
            if (targetIdx != lastScrolledIndex) {
                lastScrolledIndex = targetIdx
                scope.launch {
                    state.scrollToItem(targetIdx)
                }
            }
        },
        onDragStateChanged = { dragging ->
            if (!dragging) {
                lastScrolledIndex = -1
            }
        }
    )
}

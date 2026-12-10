package org.yangdai.kori.presentation.component

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@Composable
actual fun VerticalScrollbar(modifier: Modifier, state: LazyGridState) {
    val totalItemCount = state.layoutInfo.totalItemsCount
    if (totalItemCount <= 0) return

    val scope = rememberCoroutineScope()
    var lastScrolledIndex by remember { mutableIntStateOf(-1) }
    val scrollInfo by remember(state, totalItemCount) {
        derivedStateOf {
            val visible = state.layoutInfo.visibleItemsInfo
            val canScroll = state.canScrollForward || state.canScrollBackward
            val visibleCount = visible.size.coerceAtLeast(1)
            val scrollableItems = (totalItemCount - visibleCount).coerceAtLeast(1)
            val fraction = when {
                !canScroll || !state.canScrollBackward -> 0f
                !state.canScrollForward -> 1f
                else -> (state.firstVisibleItemIndex.toFloat() / scrollableItems.toFloat()).coerceIn(0f, 1f)
            }
            val thumbFrac = (visibleCount.toFloat() / totalItemCount.toFloat()).coerceIn(0.08f, 0.45f)
            Triple(canScroll, fraction, thumbFrac)
        }
    }
    val (canScroll, fraction, thumbFrac) = scrollInfo
    if (!canScroll) return

    MinimalistCapsuleScrollbar(
        modifier = modifier,
        scrollFraction = fraction,
        thumbSizeFraction = thumbFrac,
        canScroll = true,
        isScrolling = state.isScrollInProgress,
        scrollActivityKey = (state.firstVisibleItemIndex * 1000) + (state.firstVisibleItemScrollOffset / 16),
        onDragFraction = { dragFrac ->
            val maxIndex = (totalItemCount - 1).coerceAtLeast(0)
            val targetIdx = (dragFrac * maxIndex).roundToInt().coerceIn(0, maxIndex)
            if (targetIdx != lastScrolledIndex) {
                lastScrolledIndex = targetIdx
                scope.launch { state.scrollToItem(targetIdx) }
            }
        },
        onDragStateChanged = { dragging ->
            if (!dragging) lastScrolledIndex = -1
        }
    )
}

@Composable
actual fun HorizontalScrollbar(modifier: Modifier, state: LazyListState) {
}

@Composable
actual fun VerticalScrollbar(modifier: Modifier, state: ScrollState) = Scrollbar(modifier, state)
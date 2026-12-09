package org.yangdai.kori.presentation.component.main

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.foundation.MutatorMutex
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DrawerDefaults
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PermanentDrawerSheet
import androidx.compose.material3.PermanentNavigationDrawer
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.backhandler.BackHandler
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.util.fastRoundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import org.yangdai.kori.presentation.theme.LocalAppConfig
import kotlin.math.abs

private val DrawerSpringSpec = spring<Float>(
    dampingRatio = Spring.DampingRatioNoBouncy,
    stiffness = Spring.StiffnessMediumLow
)

@Stable
class InteractiveDrawerState(
    initialValue: DrawerValue = DrawerValue.Closed
) {
    private val mutatorMutex = MutatorMutex()
    private var hasInitializedWidth = false
    private var activeAnimationJob: Job? = null

    /** Total horizontal travel distance in px (drawer card width + start margin). */
    var drawerWidthPx: Float by mutableFloatStateOf(0f)
        private set

    /**
     * Current horizontal offset in px:
     * - `closedOffsetPx` (`-drawerWidthPx`) when fully closed
     * - `0f` when fully open
     */
    var offsetPx: Float by mutableFloatStateOf(0f)
        private set

    var currentValue: DrawerValue by mutableStateOf(initialValue)
        private set

    var targetValue: DrawerValue by mutableStateOf(initialValue)
        private set

    /** True while an active NestedScrollConnection drag (e.g. from HorizontalPager) drives the drawer. */
    var isNestedScrollDragging: Boolean by mutableStateOf(false)
        private set

    /** True while the user is directly dragging on the drawer card or scrim overlay. */
    var isDirectDragging: Boolean by mutableStateOf(false)
        private set

    val closedOffsetPx: Float
        get() = -drawerWidthPx

    /** Normalized open progress in [0f, 1f], where 0f = closed and 1f = open. */
    val progress: Float
        get() {
            val width = drawerWidthPx
            if (width <= 0f) return if (currentValue == DrawerValue.Open) 1f else 0f
            return ((offsetPx - closedOffsetPx) / width).coerceIn(0f, 1f)
        }

    /** True only when the drawer is completely closed and neither dragging nor animating open. */
    val isFullyClosed: Boolean by derivedStateOf {
        !isNestedScrollDragging &&
            !isDirectDragging &&
            progress <= 0.001f &&
            targetValue == DrawerValue.Closed
    }

    val isOpen: Boolean
        get() = currentValue == DrawerValue.Open

    val isClosed: Boolean
        get() = currentValue == DrawerValue.Closed

    internal fun updateDrawerWidth(newWidthPx: Float) {
        if (newWidthPx <= 0f) return
        if (!hasInitializedWidth) {
            drawerWidthPx = newWidthPx
            offsetPx = if (targetValue == DrawerValue.Open) 0f else -newWidthPx
            hasInitializedWidth = true
        } else if (abs(drawerWidthPx - newWidthPx) > 0.5f) {
            val oldProgress = progress
            drawerWidthPx = newWidthPx
            offsetPx = (-newWidthPx + oldProgress * newWidthPx).coerceIn(-newWidthPx, 0f)
        }
    }

    fun cancelActiveAnimation() {
        activeAnimationJob?.cancel()
        activeAnimationJob = null
    }

    fun beginNestedDrag() {
        cancelActiveAnimation()
        isNestedScrollDragging = true
    }

    /**
     * Synchronously applies a horizontal delta (in px) to the drawer offset and returns
     * the actual consumed delta. Cancels any running open/close/settle animation.
     */
    fun dispatchRawDelta(deltaPx: Float): Float {
        val width = drawerWidthPx
        if (width <= 0f) return 0f
        cancelActiveAnimation()
        val oldOffset = offsetPx
        val newOffset = (oldOffset + deltaPx).coerceIn(-width, 0f)
        offsetPx = newOffset
        return newOffset - oldOffset
    }

    fun finishNestedDrag(
        scope: CoroutineScope,
        velocityPx: Float,
        velocityThresholdPx: Float
    ) {
        val target = resolveTarget(velocityPx, velocityThresholdPx)
        targetValue = target
        isNestedScrollDragging = false
        scope.launch {
            animateTo(target, initialVelocity = velocityPx)
        }
    }

    internal fun onDirectDragStart() {
        cancelActiveAnimation()
        isDirectDragging = true
    }

    internal fun onDirectDragStop(
        scope: CoroutineScope,
        velocityPx: Float,
        velocityThresholdPx: Float
    ) {
        val target = resolveTarget(velocityPx, velocityThresholdPx)
        targetValue = target
        isDirectDragging = false
        scope.launch {
            animateTo(target, initialVelocity = velocityPx)
        }
    }

    internal fun clearDirectDrag() {
        isDirectDragging = false
    }

    suspend fun open() {
        animateTo(DrawerValue.Open, initialVelocity = 0f)
    }

    suspend fun close() {
        animateTo(DrawerValue.Closed, initialVelocity = 0f)
    }

    suspend fun settle(velocityPx: Float, velocityThresholdPx: Float) {
        val target = resolveTarget(velocityPx, velocityThresholdPx)
        animateTo(target, initialVelocity = velocityPx)
    }

    private fun resolveTarget(velocityPx: Float, velocityThresholdPx: Float): DrawerValue = when {
        velocityPx > velocityThresholdPx -> DrawerValue.Open
        velocityPx < -velocityThresholdPx -> DrawerValue.Closed
        currentValue == DrawerValue.Closed -> if (progress >= 0.35f) DrawerValue.Open else DrawerValue.Closed
        else -> if (progress >= 0.65f) DrawerValue.Open else DrawerValue.Closed
    }

    private suspend fun animateTo(target: DrawerValue, initialVelocity: Float) {
        val width = drawerWidthPx
        if (width <= 0f) {
            targetValue = target
            currentValue = target
            offsetPx = if (target == DrawerValue.Open) 0f else -width
            return
        }
        val targetOffset = if (target == DrawerValue.Open) 0f else -width
        targetValue = target
        coroutineScope {
            mutatorMutex.mutate {
                activeAnimationJob = coroutineContext[Job]
                try {
                    if (abs(offsetPx - targetOffset) > 0.5f) {
                        animate(
                            initialValue = offsetPx,
                            targetValue = targetOffset,
                            initialVelocity = initialVelocity,
                            animationSpec = DrawerSpringSpec
                        ) { value, _ ->
                            if (!isNestedScrollDragging && !isDirectDragging) {
                                offsetPx = value.coerceIn(-drawerWidthPx, 0f)
                            }
                        }
                    }
                    if (!isNestedScrollDragging && !isDirectDragging) {
                        offsetPx = targetOffset
                        currentValue = target
                    }
                } finally {
                    if (activeAnimationJob == coroutineContext[Job]) {
                        activeAnimationJob = null
                    }
                }
            }
        }
    }

    companion object {
        val Saver: Saver<InteractiveDrawerState, Boolean> = Saver(
            save = { it.currentValue == DrawerValue.Open },
            restore = { isOpen ->
                InteractiveDrawerState(if (isOpen) DrawerValue.Open else DrawerValue.Closed)
            }
        )
    }
}

@Composable
fun rememberInteractiveDrawerState(
    initialValue: DrawerValue = DrawerValue.Closed
): InteractiveDrawerState {
    return rememberSaveable(saver = InteractiveDrawerState.Saver) {
        InteractiveDrawerState(initialValue)
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun AdaptiveNavigationDrawerLayout(
    showPermanentDrawer: Boolean,
    drawerState: InteractiveDrawerState,
    drawerContent: @Composable ColumnScope.() -> Unit,
    content: @Composable () -> Unit
) {
    val isDark = LocalAppConfig.current.darkMode
    val cardColor = if (isDark) {
        MaterialTheme.colorScheme.surfaceContainerLow
    } else {
        MaterialTheme.colorScheme.surfaceContainerLowest
    }

    if (showPermanentDrawer) {
        PermanentNavigationDrawer(
            drawerContent = {
                PermanentDrawerSheet(
                    modifier = Modifier.widthIn(max = 304.dp),
                    windowInsets = WindowInsets.statusBars.only(WindowInsetsSides.Top)
                        .union(WindowInsets.navigationBars.only(WindowInsetsSides.Start))
                        .union(WindowInsets.displayCutout.only(WindowInsetsSides.Start)),
                    drawerContainerColor = cardColor
                ) {
                    drawerContent()
                }
            },
            content = content
        )
    } else {
        val scope = rememberCoroutineScope()
        val density = LocalDensity.current
        val layoutDirection = LocalLayoutDirection.current
        val scrimBaseColor = DrawerDefaults.scrimColor
        val velocityThresholdPx = with(density) { 400.dp.toPx() }
        val startMargin = 10.dp

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .clipToBounds()
        ) {
            val drawerCardWidth = remember(maxWidth) {
                min(304.dp, (maxWidth - 48.dp).coerceAtLeast(240.dp))
            }
            val travelWidthPx = with(density) { (drawerCardWidth + startMargin).toPx() }
            SideEffect {
                drawerState.updateDrawerWidth(travelWidthPx)
            }

            // Underlying main content
            content()

            // Floating drawer card + interactive scrim overlay (visible whenever not fully closed)
            if (!drawerState.isFullyClosed) {
                val interactiveOverlay = !drawerState.isNestedScrollDragging

                BackHandler(enabled = !drawerState.isFullyClosed) {
                    scope.launch { drawerState.close() }
                }

                DisposableEffect(drawerState) {
                    onDispose {
                        drawerState.clearDirectDrag()
                    }
                }

                val overlayDragState = rememberDraggableState { delta ->
                    drawerState.dispatchRawDelta(delta)
                }

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .then(
                            if (interactiveOverlay) {
                                Modifier.draggable(
                                    orientation = Orientation.Horizontal,
                                    state = overlayDragState,
                                    reverseDirection = layoutDirection == LayoutDirection.Rtl,
                                    onDragStarted = {
                                        drawerState.onDirectDragStart()
                                    },
                                    onDragStopped = { velocity ->
                                        drawerState.onDirectDragStop(
                                            scope = scope,
                                            velocityPx = velocity,
                                            velocityThresholdPx = velocityThresholdPx
                                        )
                                    }
                                )
                            } else {
                                Modifier
                            }
                        )
                ) {
                    // Scrim: blocks all touch pass-through to HorizontalPager/content; taps close drawer,
                    // horizontal drags are handled by parent overlay Modifier.draggable.
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .drawBehind {
                                drawRect(
                                    scrimBaseColor.copy(
                                        alpha = scrimBaseColor.alpha * drawerState.progress
                                    )
                                )
                            }
                            .then(
                                if (interactiveOverlay) {
                                    Modifier.pointerInput(drawerState) {
                                        detectTapGestures(
                                            onTap = {
                                                scope.launch { drawerState.close() }
                                            }
                                        )
                                    }
                                } else {
                                    Modifier
                                }
                            )
                    )

                    // Xiaomi-style floating rounded drawer card
                    Surface(
                        modifier = Modifier
                            .fillMaxHeight()
                            .offset { IntOffset(x = drawerState.offsetPx.fastRoundToInt(), y = 0) }
                            .padding(start = startMargin, top = 8.dp, bottom = 8.dp)
                            .width(drawerCardWidth),
                        shape = RoundedCornerShape(24.dp),
                        color = cardColor,
                        tonalElevation = 0.dp
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .windowInsetsPadding(
                                    WindowInsets.statusBars.only(WindowInsetsSides.Top)
                                        .union(WindowInsets.navigationBars.only(WindowInsetsSides.Start))
                                        .union(WindowInsets.displayCutout.only(WindowInsetsSides.Start))
                                )
                        ) {
                            drawerContent()
                        }
                    }
                }
            }
        }
    }
}

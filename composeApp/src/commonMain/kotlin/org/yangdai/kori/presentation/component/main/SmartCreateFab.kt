package org.yangdai.kori.presentation.component.main

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Article
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.Brush
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.TaskAlt
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kori.composeapp.generated.resources.Res
import kori.composeapp.generated.resources.drawing
import kori.composeapp.generated.resources.fab_slide_hint
import kori.composeapp.generated.resources.markdown
import kori.composeapp.generated.resources.new
import kori.composeapp.generated.resources.plain_text
import kori.composeapp.generated.resources.rich_text
import kori.composeapp.generated.resources.todo_list_title
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.stringResource
import org.yangdai.kori.data.local.entity.NoteType
import org.yangdai.kori.presentation.navigation.LocalCardTransitionRegistry
import org.yangdai.kori.presentation.theme.LocalAppConfig
import org.yangdai.kori.presentation.theme.scaledMotionDuration
import org.yangdai.kori.presentation.theme.scaledSpringStiffness

private const val LONG_PRESS_THRESHOLD_MS = 385L

private sealed interface FabQuickOption {
    val key: String
    val label: String
    val icon: ImageVector

    data class Note(
        val noteType: NoteType,
        override val label: String,
        override val icon: ImageVector
    ) : FabQuickOption {
        override val key: String get() = "note_${noteType.name}"
    }

    data class Todo(
        override val label: String,
        override val icon: ImageVector
    ) : FabQuickOption {
        override val key: String get() = "todo"
    }
}

/**
 * Smart `+` FAB:
 * - Single tap: immediately creates a note using [defaultNoteType].
 * - Long press (~385ms): expands quick-create bubbles above the FAB without lifting finger;
 *   slide onto a format or To-Do bubble (highlight + haptic) and release to trigger,
 *   or release on blank area to cancel.
 */
@Composable
fun SmartCreateFab(
    visible: Boolean,
    defaultNoteType: NoteType,
    onCreateNote: (NoteType) -> Unit,
    onCreateTodo: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val appConfig = LocalAppConfig.current
    val motionStyle = appConfig.motionStyle
    val motionSpeed = appConfig.motionSpeed
    val cardTransitionRegistry = LocalCardTransitionRegistry.current
    val hitPaddingPx = with(density) { 8.dp.toPx() }
    val touchSlopPx = with(density) { 18.dp.toPx() }

    val latestDefaultType by rememberUpdatedState(defaultNoteType)
    val latestOnCreateNote by rememberUpdatedState(onCreateNote)
    val latestOnCreateTodo by rememberUpdatedState(onCreateTodo)

    var isPressed by remember { mutableStateOf(false) }
    var isExpanded by remember { mutableStateOf(false) }
    var hoveredKey by remember { mutableStateOf<String?>(null) }
    var fabRootOffset by remember { mutableStateOf(Offset.Zero) }
    var fabRootBounds by remember { mutableStateOf<Rect?>(null) }
    val bubbleRects = remember { mutableStateMapOf<String, Rect>() }

    val drawingLabel = stringResource(Res.string.drawing)
    val markdownLabel = stringResource(Res.string.markdown)
    val plainTextLabel = stringResource(Res.string.plain_text)
    val richTextLabel = stringResource(Res.string.rich_text)
    val todoLabel = stringResource(Res.string.todo_list_title)

    val quickOptions = buildList {
        add(FabQuickOption.Note(NoteType.Drawing, drawingLabel, Icons.Outlined.Brush))
        add(FabQuickOption.Note(NoteType.MARKDOWN, markdownLabel, Icons.Outlined.Code))
        add(FabQuickOption.Note(NoteType.PLAIN_TEXT, plainTextLabel, Icons.Outlined.Description))
        add(FabQuickOption.Note(NoteType.RICH_TEXT, richTextLabel, Icons.AutoMirrored.Outlined.Article))
        if (onCreateTodo != null) {
            add(FabQuickOption.Todo(todoLabel, Icons.Outlined.TaskAlt))
        }
    }
    val latestOptions by rememberUpdatedState(quickOptions)

    val newLabel = stringResource(Res.string.new)

    Box(modifier = modifier.fillMaxSize()) {
        // Soft dim backdrop while holding & sliding
        AnimatedVisibility(
            visible = isExpanded,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.fillMaxSize()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.28f))
            )
        }

        Column(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(end = 20.dp, bottom = 20.dp),
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Format bubbles expanded above FAB during long-press
            AnimatedVisibility(
                visible = isExpanded,
                enter = fadeIn(tween(scaledMotionDuration(150, motionSpeed))),
                exit = fadeOut(tween(scaledMotionDuration(140, motionSpeed))) + scaleOut(
                    targetScale = 0.92f,
                    animationSpec = tween(scaledMotionDuration(140, motionSpeed)),
                    transformOrigin = TransformOrigin(1f, 1f)
                )
            ) {
                Column(
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(bottom = 4.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.inverseSurface.copy(alpha = 0.85f)
                    ) {
                        Text(
                            text = stringResource(Res.string.fab_slide_hint),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.inverseOnSurface,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }

                    quickOptions.forEachIndexed { index, option ->
                        val isHovered = hoveredKey == option.key
                        val isDefault = (option as? FabQuickOption.Note)?.noteType == latestDefaultType
                        val orderFromBottom = quickOptions.lastIndex - index
                        val staggerMs = scaledMotionDuration(motionStyle.fabStaggerMillis, motionSpeed, minMillis = 8)
                        val appearProgress = remember(option.key) {
                            Animatable(0f)
                        }
                        LaunchedEffect(isExpanded, staggerMs, motionSpeed) {
                            if (isExpanded) {
                                appearProgress.snapTo(0f)
                                delay(orderFromBottom * staggerMs.toLong())
                                appearProgress.animateTo(
                                    targetValue = 1f,
                                    animationSpec = spring(
                                        dampingRatio = motionStyle.springDampingRatio,
                                        stiffness = scaledSpringStiffness(680f, motionSpeed)
                                    )
                                )
                            }
                        }

                        val hoverScale by animateFloatAsState(
                            targetValue = if (isHovered) 1.08f else 1f,
                            animationSpec = spring(
                                dampingRatio = (motionStyle.springDampingRatio - 0.14f).coerceAtLeast(0.55f),
                                stiffness = scaledSpringStiffness(950f, motionSpeed)
                            ),
                            label = "FabBubbleScale"
                        )
                        val containerColor by animateColorAsState(
                            targetValue = if (isHovered) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerLowest
                            },
                            animationSpec = tween(120),
                            label = "FabBubbleContainer"
                        )
                        val contentColor by animateColorAsState(
                            targetValue = if (isHovered) {
                                MaterialTheme.colorScheme.onPrimary
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            },
                            animationSpec = tween(120),
                            label = "FabBubbleContent"
                        )

                        Surface(
                            shape = RoundedCornerShape(22.dp),
                            color = containerColor,
                            shadowElevation = if (isHovered) 8.dp else 3.dp,
                            modifier = Modifier
                                .onGloballyPositioned { coords ->
                                    bubbleRects[option.key] = coords.boundsInRoot()
                                }
                                .graphicsLayer {
                                    val p = appearProgress.value
                                    val baseScale = 0.82f + 0.18f * p
                                    val combinedScale = baseScale * hoverScale
                                    alpha = p.coerceIn(0f, 1f)
                                    translationY = (1f - p) * 16.dp.toPx()
                                    scaleX = combinedScale
                                    scaleY = combinedScale
                                    transformOrigin = TransformOrigin(1f, 0.5f)
                                }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 11.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = option.icon,
                                    contentDescription = null,
                                    tint = if (isHovered) contentColor else MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(19.dp)
                                )
                                Text(
                                    text = option.label,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = if (isHovered || isDefault) FontWeight.SemiBold else FontWeight.Medium,
                                    color = contentColor
                                )
                            }
                        }
                    }
                }
            }

            // Main `+` FAB with tap + 550ms long-press-slide gesture
            AnimatedVisibility(
                visible = visible,
                enter = fadeIn() + scaleIn(initialScale = 0.8f),
                exit = fadeOut() + scaleOut(targetScale = 0.8f)
            ) {
                val fabScale by animateFloatAsState(
                    targetValue = when {
                        isExpanded -> 0.90f
                        isPressed -> 0.93f
                        else -> 1f
                    },
                    animationSpec = spring(
                        dampingRatio = motionStyle.springDampingRatio,
                        stiffness = scaledSpringStiffness(900f, motionSpeed)
                    ),
                    label = "SmartFabScale"
                )
                val plusRotation by animateFloatAsState(
                    targetValue = if (isExpanded) 45f else 0f,
                    animationSpec = spring(
                        dampingRatio = motionStyle.springDampingRatio,
                        stiffness = scaledSpringStiffness(650f, motionSpeed)
                    ),
                    label = "SmartFabPlusRotation"
                )
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    shadowElevation = 6.dp,
                    modifier = Modifier
                        .size(56.dp)
                        .scale(fabScale)
                        .semantics {
                            contentDescription = newLabel
                            role = Role.Button
                        }
                        .onGloballyPositioned { coords ->
                            fabRootOffset = coords.positionInRoot()
                            fabRootBounds = coords.boundsInRoot()
                        }
                        .pointerInput(Unit) {
                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = true)
                                down.consume()
                                isPressed = true
                                val pointerId = down.id
                                val downPos = down.position

                                var liftedEarly = false
                                var movedTooMuchEarly = false

                                val earlyResult = try {
                                    withTimeoutOrNull(LONG_PRESS_THRESHOLD_MS) {
                                        while (true) {
                                            val event = awaitPointerEvent(PointerEventPass.Main)
                                            val change = event.changes.firstOrNull { it.id == pointerId }
                                            if (change == null || !change.pressed) {
                                                change?.consume()
                                                liftedEarly = true
                                                break
                                            }
                                            if ((change.position - downPos).getDistance() > touchSlopPx) {
                                                movedTooMuchEarly = true
                                                break
                                            }
                                        }
                                    }
                                } catch (e: Exception) {
                                    isPressed = false
                                    throw e
                                }

                                if (earlyResult != null) {
                                    isPressed = false
                                    // Completed before long-press threshold
                                    if (liftedEarly && !movedTooMuchEarly) {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        fabRootBounds?.let { cardTransitionRegistry.recordOrigin(null, it) }
                                        latestOnCreateNote(latestDefaultType)
                                    }
                                    return@awaitEachGesture
                                }

                                // Threshold elapsed while still holding -> expand quick-create bubbles
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                isExpanded = true
                                hoveredKey = null

                                try {
                                    while (true) {
                                        val event = awaitPointerEvent(PointerEventPass.Main)
                                        val change = event.changes.firstOrNull { it.id == pointerId }
                                        if (change == null || !change.pressed) {
                                            change?.consume()
                                            val chosenKey = hoveredKey
                                            isExpanded = false
                                            hoveredKey = null
                                            val chosenOption = chosenKey?.let { key ->
                                                latestOptions.firstOrNull { it.key == key }
                                            }
                                            if (chosenOption != null) {
                                                haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                                                when (chosenOption) {
                                                    is FabQuickOption.Note -> {
                                                        val originRect = bubbleRects[chosenOption.key] ?: fabRootBounds
                                                        originRect?.let { cardTransitionRegistry.recordOrigin(null, it) }
                                                        latestOnCreateNote(chosenOption.noteType)
                                                    }
                                                    is FabQuickOption.Todo -> latestOnCreateTodo?.invoke()
                                                }
                                            }
                                            break
                                        }
                                        change.consume()
                                        val pointerInRoot = fabRootOffset + change.position
                                        val activeKeys = latestOptions.mapTo(HashSet()) { it.key }
                                        val matched = bubbleRects.entries.firstOrNull { (key, rect) ->
                                            if (key !in activeKeys) return@firstOrNull false
                                            val expandedRect = Rect(
                                                left = rect.left - hitPaddingPx,
                                                top = rect.top - hitPaddingPx,
                                                right = rect.right + hitPaddingPx,
                                                bottom = rect.bottom + hitPaddingPx
                                            )
                                            expandedRect.contains(pointerInRoot)
                                        }?.key

                                        if (matched != hoveredKey) {
                                            hoveredKey = matched
                                            if (matched != null) {
                                                haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                                            }
                                        }
                                    }
                                } finally {
                                    isPressed = false
                                    isExpanded = false
                                    hoveredKey = null
                                }
                            }
                        }
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = newLabel,
                            modifier = Modifier
                                .size(28.dp)
                                .graphicsLayer { rotationZ = plusRotation }
                        )
                    }
                }
            }
        }
    }
}

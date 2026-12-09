package org.yangdai.kori.presentation.component.main

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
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
import androidx.compose.material.icons.outlined.CheckBox
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import kori.composeapp.generated.resources.todo_text
import org.jetbrains.compose.resources.stringResource
import org.yangdai.kori.data.local.entity.NoteType

private const val LONG_PRESS_THRESHOLD_MS = 550L

private data class FabFormatOption(
    val noteType: NoteType,
    val label: String,
    val icon: ImageVector
)

/**
 * Smart `+` FAB:
 * - Single tap: immediately creates a note using [defaultNoteType].
 * - Long press (~550ms): expands format bubbles above the FAB without lifting finger;
 *   slide onto a format bubble (highlight + haptic) and release to create,
 *   or release on blank area to cancel.
 */
@Composable
fun SmartCreateFab(
    visible: Boolean,
    defaultNoteType: NoteType,
    onCreateNote: (NoteType) -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val hitPaddingPx = with(density) { 8.dp.toPx() }
    val touchSlopPx = with(density) { 18.dp.toPx() }

    val latestDefaultType by rememberUpdatedState(defaultNoteType)
    val latestOnCreateNote by rememberUpdatedState(onCreateNote)

    var isExpanded by remember { mutableStateOf(false) }
    var hoveredType by remember { mutableStateOf<NoteType?>(null) }
    var fabRootOffset by remember { mutableStateOf(Offset.Zero) }
    val bubbleRects = remember { mutableStateMapOf<NoteType, Rect>() }

    val formatOptions = listOf(
        FabFormatOption(NoteType.Drawing, stringResource(Res.string.drawing), Icons.Outlined.Brush),
        FabFormatOption(NoteType.TODO, stringResource(Res.string.todo_text), Icons.Outlined.CheckBox),
        FabFormatOption(NoteType.MARKDOWN, stringResource(Res.string.markdown), Icons.Outlined.Code),
        FabFormatOption(NoteType.PLAIN_TEXT, stringResource(Res.string.plain_text), Icons.Outlined.Description),
        FabFormatOption(NoteType.RICH_TEXT, stringResource(Res.string.rich_text), Icons.AutoMirrored.Outlined.Article)
    )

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
                enter = fadeIn() + scaleIn(initialScale = 0.85f),
                exit = fadeOut() + scaleOut(targetScale = 0.9f)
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

                    formatOptions.forEach { option ->
                        val isHovered = hoveredType == option.noteType
                        val isDefault = option.noteType == latestDefaultType
                        val scale by animateFloatAsState(
                            targetValue = if (isHovered) 1.08f else 1f,
                            label = "FabBubbleScale"
                        )
                        val containerColor = when {
                            isHovered -> MaterialTheme.colorScheme.primary
                            else -> MaterialTheme.colorScheme.surfaceContainerLowest
                        }
                        val contentColor = when {
                            isHovered -> MaterialTheme.colorScheme.onPrimary
                            else -> MaterialTheme.colorScheme.onSurface
                        }

                        Surface(
                            shape = RoundedCornerShape(22.dp),
                            color = containerColor,
                            shadowElevation = if (isHovered) 8.dp else 3.dp,
                            modifier = Modifier
                                .scale(scale)
                                .onGloballyPositioned { coords ->
                                    bubbleRects[option.noteType] = coords.boundsInRoot()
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
                    targetValue = if (isExpanded) 0.92f else 1f,
                    label = "SmartFabScale"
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
                        }
                        .pointerInput(Unit) {
                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = true)
                                down.consume()
                                val pointerId = down.id
                                val downPos = down.position

                                var liftedEarly = false
                                var movedTooMuchEarly = false

                                val earlyResult = withTimeoutOrNull(LONG_PRESS_THRESHOLD_MS) {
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

                                if (earlyResult != null) {
                                    // Completed before long-press threshold
                                    if (liftedEarly && !movedTooMuchEarly) {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        latestOnCreateNote(latestDefaultType)
                                    }
                                    return@awaitEachGesture
                                }

                                // Threshold elapsed while still holding -> expand format bubbles
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                isExpanded = true
                                hoveredType = null

                                try {
                                    while (true) {
                                        val event = awaitPointerEvent(PointerEventPass.Main)
                                        val change = event.changes.firstOrNull { it.id == pointerId }
                                        if (change == null || !change.pressed) {
                                            change?.consume()
                                            val chosen = hoveredType
                                            isExpanded = false
                                            hoveredType = null
                                            if (chosen != null) {
                                                haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                                                latestOnCreateNote(chosen)
                                            }
                                            break
                                        }
                                        change.consume()
                                        val pointerInRoot = fabRootOffset + change.position
                                        val matched = bubbleRects.entries.firstOrNull { (_, rect) ->
                                            val expandedRect = Rect(
                                                left = rect.left - hitPaddingPx,
                                                top = rect.top - hitPaddingPx,
                                                right = rect.right + hitPaddingPx,
                                                bottom = rect.bottom + hitPaddingPx
                                            )
                                            expandedRect.contains(pointerInRoot)
                                        }?.key

                                        if (matched != hoveredType) {
                                            hoveredType = matched
                                            if (matched != null) {
                                                haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                                            }
                                        }
                                    }
                                } catch (e: Exception) {
                                    isExpanded = false
                                    hoveredType = null
                                    throw e
                                }
                            }
                        }
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = newLabel,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                }
            }
        }
    }
}

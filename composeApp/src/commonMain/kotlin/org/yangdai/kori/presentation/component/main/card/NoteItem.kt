package org.yangdai.kori.presentation.component.main.card

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridItemScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp as lerpDp
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kori.composeapp.generated.resources.Res
import kori.composeapp.generated.resources.drawing
import kori.composeapp.generated.resources.image_note
import kori.composeapp.generated.resources.markdown
import kori.composeapp.generated.resources.pinned
import kori.composeapp.generated.resources.todo_text
import kori.composeapp.generated.resources.untitled_note
import org.jetbrains.compose.resources.stringResource
import org.yangdai.kori.currentPlatformInfo
import org.yangdai.kori.data.local.entity.NoteEntity
import org.yangdai.kori.data.local.entity.NoteType
import org.yangdai.kori.isDesktop
import org.yangdai.kori.presentation.screen.settings.CardSize
import org.yangdai.kori.presentation.theme.LocalAppConfig
import org.yangdai.kori.presentation.theme.rememberPinAccentColor
import org.yangdai.kori.presentation.theme.scaledMotionDuration
import org.yangdai.kori.presentation.theme.scaledSpringStiffness

private val NoteCardShape = RoundedCornerShape(16.dp)
private val SelectionFloatAnimSpec = tween<Float>(durationMillis = 200, easing = FastOutSlowInEasing)

@Immutable
data class NoteItemProperties(
    val showCreatedTime: Boolean = false,
    val cardSize: CardSize = CardSize.DEFAULT,
    val clipOverflow: Boolean = false
)

@Composable
fun LazyStaggeredGridItemScope.NoteItem(
    keyword: String,
    note: NoteCardUiModel,
    noteItemProperties: NoteItemProperties,
    isSelected: Boolean,
    isSelectionMode: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onPressStart: (() -> Unit)? = null
) {
    val motionSpeed = LocalAppConfig.current.motionSpeed
    val fadeInSpec = remember(motionSpeed) {
        tween<Float>(
            durationMillis = scaledMotionDuration(220, motionSpeed),
            easing = FastOutSlowInEasing
        )
    }
    val placementSpec = remember(motionSpeed) {
        spring<IntOffset>(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = scaledSpringStiffness(480f, motionSpeed)
        )
    }
    val fadeOutSpec = remember(motionSpeed) {
        tween<Float>(
            durationMillis = scaledMotionDuration(160, motionSpeed),
            easing = FastOutSlowInEasing
        )
    }
    NoteCard(
        modifier = Modifier.animateItem(
            fadeInSpec = fadeInSpec,
            placementSpec = placementSpec,
            fadeOutSpec = fadeOutSpec
        ),
        keyword = keyword,
        note = note,
        noteItemProperties = noteItemProperties,
        isSelected = isSelected,
        isSelectionMode = isSelectionMode,
        onClick = onClick,
        onLongClick = onLongClick,
        onPressStart = onPressStart
    )
}

@Composable
fun NoteCard(
    note: NoteEntity,
    noteItemProperties: NoteItemProperties,
    modifier: Modifier = Modifier,
    keyword: String = "",
    isSelected: Boolean = false,
    isSelectionMode: Boolean = false,
    onClick: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null
) {
    val uiModel = remember(note) { note.toCardUiModel() }
    NoteCard(
        note = uiModel,
        noteItemProperties = noteItemProperties,
        modifier = modifier,
        keyword = keyword,
        isSelected = isSelected,
        isSelectionMode = isSelectionMode,
        onClick = onClick,
        onLongClick = onLongClick
    )
}

@Composable
fun NoteCard(
    note: NoteCardUiModel,
    noteItemProperties: NoteItemProperties,
    modifier: Modifier = Modifier,
    keyword: String = "",
    isSelected: Boolean = false,
    isSelectionMode: Boolean = false,
    onClick: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
    onPressStart: (() -> Unit)? = null
) {
    val appConfig = LocalAppConfig.current
    val isDark = appConfig.darkMode
    val motionStyle = appConfig.motionStyle
    val motionSpeed = appConfig.motionSpeed

    val isInteractive = onClick != null || onLongClick != null
    val interactionSource = remember(isInteractive) {
        if (isInteractive) MutableInteractionSource() else null
    }
    val pressScaleAnim = remember(isInteractive) {
        if (isInteractive) Animatable(1f) else null
    }
    val latestMotionStyle by rememberUpdatedState(motionStyle)
    val latestMotionSpeed by rememberUpdatedState(motionSpeed)
    val latestOnPressStart by rememberUpdatedState(onPressStart)

    if (interactionSource != null && pressScaleAnim != null) {
        LaunchedEffect(interactionSource, pressScaleAnim) {
            var activePresses = 0
            var isCurrentlyPressed = false
            var animJob: Job? = null
            interactionSource.interactions.collect { interaction ->
                when (interaction) {
                    is PressInteraction.Press -> {
                        activePresses++
                        latestOnPressStart?.invoke()
                    }
                    is PressInteraction.Release, is PressInteraction.Cancel -> {
                        activePresses = (activePresses - 1).coerceAtLeast(0)
                    }
                }
                val nowPressed = activePresses > 0
                if (nowPressed != isCurrentlyPressed) {
                    isCurrentlyPressed = nowPressed
                    val style = latestMotionStyle
                    val speed = latestMotionSpeed
                    val target = if (nowPressed) style.cardPressScale else 1f
                    animJob?.cancel()
                    if (pressScaleAnim.value != target || pressScaleAnim.isRunning) {
                        animJob = launch {
                            pressScaleAnim.animateTo(
                                targetValue = target,
                                animationSpec = spring(
                                    dampingRatio = if (nowPressed) 0.88f else style.springDampingRatio,
                                    stiffness = scaledSpringStiffness(if (nowPressed) 1400f else 850f, speed)
                                )
                            )
                        }
                    }
                }
            }
        }
    }

    // Lazy selection animation state: zero Animatable/LaunchedEffect allocation on idle cards during scrolling.
    // Activates automatically when entering/exiting multi-select so checkbox & highlight/border transitions remain smooth.
    val initialInSelectionMode = remember { isSelectionMode }
    val initialIsSelected = remember { isSelected }
    var selectionAnimActivated by remember { mutableStateOf(initialInSelectionMode || initialIsSelected) }
    if ((isSelectionMode || isSelected) && !selectionAnimActivated) {
        selectionAnimActivated = true
    }

    val selectionProgress: Float
    val selectedProgress: Float
    val displayChecked: Boolean
    if (selectionAnimActivated) {
        val selectionAnim = remember { Animatable(if (initialInSelectionMode) 1f else 0f) }
        val selectedAnim = remember { Animatable(if (initialIsSelected) 1f else 0f) }
        // Preserve last checked state during exit fade-out so the selected card doesn't flash-uncheck mid-animation
        var retainedChecked by remember { mutableStateOf(isSelected) }
        if (isSelectionMode) {
            retainedChecked = isSelected
        }

        LaunchedEffect(isSelectionMode) {
            val target = if (isSelectionMode) 1f else 0f
            if (selectionAnim.value != target) {
                selectionAnim.animateTo(
                    targetValue = target,
                    animationSpec = SelectionFloatAnimSpec
                )
            }
        }
        LaunchedEffect(isSelected) {
            val target = if (isSelected) 1f else 0f
            if (selectedAnim.value != target) {
                selectedAnim.animateTo(
                    targetValue = target,
                    animationSpec = SelectionFloatAnimSpec
                )
            }
        }

        selectionProgress = selectionAnim.value
        selectedProgress = selectedAnim.value
        displayChecked = retainedChecked
    } else {
        selectionProgress = 0f
        selectedProgress = 0f
        displayChecked = false
    }

    val baseCardContainerColor = if (isDark) {
        MaterialTheme.colorScheme.surfaceContainerLow
    } else {
        MaterialTheme.colorScheme.surfaceContainerLowest
    }
    val selectedContainerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
    val defaultBorderColor = if (isDark) {
        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f)
    } else {
        MaterialTheme.colorScheme.primary.copy(alpha = 0f)
    }
    val selectedBorderColor = MaterialTheme.colorScheme.primary
    val defaultBorderWidth = if (isDark) 0.5.dp else 0.dp

    val displayTitle = when {
        note.resolvedTitle.isNotBlank() -> note.resolvedTitle
        note.noteType == NoteType.Drawing -> stringResource(Res.string.drawing)
        note.hasImage -> stringResource(Res.string.image_note)
        else -> stringResource(Res.string.untitled_note)
    }
    val titleColor = if (note.resolvedTitle.isNotBlank()) {
        MaterialTheme.colorScheme.onSurface
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    val previewColor = MaterialTheme.colorScheme.onSurfaceVariant
    val secondaryMetaColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f)
    val timeLabel = if (noteItemProperties.showCreatedTime) {
        note.createdTimeLabel
    } else {
        note.updatedTimeLabel
    }
    val specialTypeLabel = when (note.noteType) {
        NoteType.MARKDOWN -> stringResource(Res.string.markdown)
        NoteType.TODO -> stringResource(Res.string.todo_text)
        NoteType.Drawing -> stringResource(Res.string.drawing)
        NoteType.RICH_TEXT, NoteType.PLAIN_TEXT -> null
    }
    val maxPreviewLines = if (noteItemProperties.cardSize == CardSize.DEFAULT) 2 else 1
    val activePreviewText = if (keyword.isNotBlank() && !note.searchSnippet.isNullOrBlank()) {
        note.searchSnippet
    } else {
        note.resolvedPreview
    }
    val showPreviewLine = noteItemProperties.cardSize != CardSize.TITLE_ONLY &&
        note.noteType != NoteType.Drawing &&
        activePreviewText.isNotBlank()

    val containerColor = when {
        selectedProgress <= 0.001f -> baseCardContainerColor
        selectedProgress >= 0.999f -> selectedContainerColor
        else -> lerp(baseCardContainerColor, selectedContainerColor, selectedProgress)
    }
    val borderColor = when {
        selectedProgress <= 0.001f -> defaultBorderColor
        selectedProgress >= 0.999f -> selectedBorderColor
        else -> lerp(defaultBorderColor, selectedBorderColor, selectedProgress)
    }
    val borderWidth = when {
        selectedProgress <= 0.001f -> defaultBorderWidth
        selectedProgress >= 0.999f -> 1.5.dp
        else -> lerpDp(defaultBorderWidth, 1.5.dp, selectedProgress)
    }
    val border = if (borderWidth > 0.05.dp) BorderStroke(borderWidth, borderColor) else null

    val interactiveModifier = if (interactionSource != null) {
        val baseClickable = Modifier.combinedClickable(
            interactionSource = interactionSource,
            indication = LocalIndication.current,
            onClick = { onClick?.invoke() },
            onLongClick = { onLongClick?.invoke() }
        )
        if (currentPlatformInfo.isDesktop() && onLongClick != null) {
            baseClickable.pointerInput(onLongClick) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent()
                        if (event.type == PointerEventType.Press && event.buttons.isSecondaryPressed) {
                            onLongClick()
                            event.changes.forEach { it.consume() }
                        }
                    }
                }
            }
        } else {
            baseClickable
        }
    } else {
        Modifier
    }

    val cardModifier = if (pressScaleAnim != null) {
        modifier
            .fillMaxWidth()
            .graphicsLayer {
                val scale = pressScaleAnim.value
                scaleX = scale
                scaleY = scale
            }
    } else {
        modifier.fillMaxWidth()
    }

    Card(
        modifier = cardModifier,
        shape = NoteCardShape,
        colors = CardDefaults.cardColors(containerColor = containerColor),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        border = border
    ) {
        Row(
            modifier = interactiveModifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (selectionProgress > 0.001f) {
                Box(
                    modifier = Modifier
                        .width(34.dp * selectionProgress)
                        .height(22.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    Checkbox(
                        checked = displayChecked,
                        onCheckedChange = null,
                        modifier = Modifier
                            .requiredSize(22.dp)
                            .graphicsLayer {
                                alpha = ((selectionProgress - 0.15f) / 0.85f).coerceIn(0f, 1f)
                                val scale = 0.78f + 0.22f * selectionProgress
                                scaleX = scale
                                scaleY = scale
                                translationX = -(1f - selectionProgress) * 6.dp.toPx()
                            }
                    )
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                val highlightColor = MaterialTheme.colorScheme.primaryContainer

                if (keyword.isBlank()) {
                    Text(
                        text = displayTitle,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = titleColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                } else {
                    val highlightedTitle = remember(displayTitle, keyword, highlightColor) {
                        buildHighlightedAnnotatedString(displayTitle, keyword, highlightColor)
                    }
                    Text(
                        text = highlightedTitle,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = titleColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (showPreviewLine) {
                    val overflow = if (noteItemProperties.clipOverflow) TextOverflow.Clip else TextOverflow.Ellipsis

                    if (keyword.isBlank() && note.noteType != NoteType.MARKDOWN && note.noteType != NoteType.TODO) {
                        Text(
                            text = note.resolvedPreview,
                            style = MaterialTheme.typography.bodyMedium,
                            color = previewColor,
                            maxLines = maxPreviewLines,
                            overflow = overflow
                        )
                    } else {
                        val previewText = when (note.noteType) {
                            NoteType.MARKDOWN -> {
                                if (keyword.isNotBlank()) {
                                    remember(activePreviewText, keyword, highlightColor) {
                                        buildHighlightedAnnotatedString(activePreviewText, keyword, highlightColor)
                                    }
                                } else {
                                    remember(note.rawFormattedLines) {
                                        buildMarkdownAnnotatedString(note.rawFormattedLines)
                                    }
                                }
                            }

                            NoteType.TODO -> {
                                if (keyword.isNotBlank()) {
                                    remember(activePreviewText, keyword, highlightColor) {
                                        buildHighlightedAnnotatedString(activePreviewText, keyword, highlightColor)
                                    }
                                } else {
                                    remember(note.rawFormattedLines) {
                                        buildTodoAnnotatedString(note.rawFormattedLines)
                                    }
                                }
                            }

                            else -> remember(activePreviewText, keyword, highlightColor) {
                                buildHighlightedAnnotatedString(activePreviewText, keyword, highlightColor)
                            }
                        }

                        Text(
                            text = previewText,
                            style = MaterialTheme.typography.bodyMedium,
                            color = previewColor,
                            maxLines = maxPreviewLines,
                            overflow = overflow
                        )
                    }
                }

                // Bottom metadata line: "置顶" badge + relative Chinese time (+ subtle badge only for special note types)
                Row(
                    modifier = Modifier.padding(top = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val dotColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.48f)

                    if (note.isPinned) {
                        val pinColor = rememberPinAccentColor()
                        Icon(
                            imageVector = Icons.Default.PushPin,
                            contentDescription = null,
                            tint = pinColor,
                            modifier = Modifier.size(12.dp).rotate(42f)
                        )
                        Text(
                            text = stringResource(Res.string.pinned),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Medium,
                            color = pinColor,
                            maxLines = 1
                        )
                        Text(
                            text = "·",
                            style = MaterialTheme.typography.labelSmall,
                            color = dotColor
                        )
                    }

                    if (timeLabel.isNotEmpty()) {
                        Text(
                            text = timeLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = secondaryMetaColor,
                            maxLines = 1
                        )
                    }

                    if (specialTypeLabel != null) {
                        if (timeLabel.isNotEmpty()) {
                            Text(
                                text = "·",
                                style = MaterialTheme.typography.labelSmall,
                                color = dotColor
                            )
                        }
                        Text(
                            text = specialTypeLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = secondaryMetaColor,
                            maxLines = 1
                        )
                    }
                }
            }

            if (noteItemProperties.cardSize != CardSize.TITLE_ONLY) {
                NoteCardThumbnail(
                    noteId = note.id,
                    noteType = note.noteType,
                    updatedAt = note.updatedAt,
                    firstImageUrl = note.firstImageUrl,
                    size = if (noteItemProperties.cardSize == CardSize.COMPACT) 60.dp else 72.dp,
                    modifier = Modifier.padding(start = 12.dp)
                )
            }
        }
    }
}

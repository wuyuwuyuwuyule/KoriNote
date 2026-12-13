package org.yangdai.kori.presentation.component.main.card

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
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
import org.yangdai.kori.presentation.navigation.CardTransitionSnapshot
import org.yangdai.kori.presentation.navigation.LocalCardTransitionRegistry
import org.yangdai.kori.presentation.screen.settings.CardSize
import org.yangdai.kori.presentation.theme.LocalAppConfig
import org.yangdai.kori.presentation.theme.scaledMotionDuration
import org.yangdai.kori.presentation.theme.scaledSpringStiffness

private val NoteCardShape = RoundedCornerShape(16.dp)
private val PinGoldColor = Color(0xFFF5A623)
private val SelectionFloatAnimSpec = tween<Float>(durationMillis = 200, easing = FastOutSlowInEasing)
private val SelectionColorAnimSpec = tween<Color>(durationMillis = 200, easing = FastOutSlowInEasing)
private val SelectionDpAnimSpec = tween<Dp>(durationMillis = 200, easing = FastOutSlowInEasing)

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
    onLongClick: () -> Unit
) {
    val motionSpeed = LocalAppConfig.current.motionSpeed
    NoteCard(
        modifier = Modifier.animateItem(
            fadeInSpec = tween(
                durationMillis = scaledMotionDuration(220, motionSpeed),
                easing = FastOutSlowInEasing
            ),
            placementSpec = spring(
                dampingRatio = Spring.DampingRatioNoBouncy,
                stiffness = scaledSpringStiffness(480f, motionSpeed)
            ),
            fadeOutSpec = tween(
                durationMillis = scaledMotionDuration(160, motionSpeed),
                easing = FastOutSlowInEasing
            )
        ),
        keyword = keyword,
        note = note,
        noteItemProperties = noteItemProperties,
        isSelected = isSelected,
        isSelectionMode = isSelectionMode,
        onClick = onClick,
        onLongClick = onLongClick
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
    onLongClick: (() -> Unit)? = null
) {
    val appConfig = LocalAppConfig.current
    val isDark = appConfig.darkMode
    val motionStyle = appConfig.motionStyle
    val motionSpeed = appConfig.motionSpeed
    val cardTransitionRegistry = LocalCardTransitionRegistry.current
    var cardBounds by remember { mutableStateOf<Rect?>(null) }

    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val targetPressScale = if (isPressed && (onClick != null || onLongClick != null)) {
        motionStyle.cardPressScale
    } else {
        1f
    }
    val pressScale by animateFloatAsState(
        targetValue = targetPressScale,
        animationSpec = spring(
            dampingRatio = if (isPressed) 0.88f else motionStyle.springDampingRatio,
            stiffness = scaledSpringStiffness(if (isPressed) 1400f else 850f, motionSpeed)
        ),
        label = "noteCardPressScale"
    )

    val selectionProgress by animateFloatAsState(
        targetValue = if (isSelectionMode) 1f else 0f,
        animationSpec = SelectionFloatAnimSpec,
        label = "noteSelectionProgress"
    )
    // Preserve last checked state during exit fade-out so the selected card doesn't flash-uncheck mid-animation
    var displayChecked by remember { mutableStateOf(isSelected) }
    if (isSelectionMode) {
        displayChecked = isSelected
    }

    val baseCardContainerColor = if (isDark) {
        MaterialTheme.colorScheme.surfaceContainerLow
    } else {
        MaterialTheme.colorScheme.surfaceContainerLowest
    }
    val targetContainerColor = when {
        isSelected -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
        else -> baseCardContainerColor
    }
    val targetBorderColor = when {
        isSelected -> MaterialTheme.colorScheme.primary
        isDark -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f)
        else -> Color.Transparent
    }
    val targetBorderWidth = when {
        isSelected -> 1.5.dp
        isDark -> 0.5.dp
        else -> 0.dp
    }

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
    val showPreviewLine = noteItemProperties.cardSize != CardSize.TITLE_ONLY &&
        note.noteType != NoteType.Drawing &&
        note.resolvedPreview.isNotBlank()

    val containerColor by animateColorAsState(
        targetValue = targetContainerColor,
        animationSpec = SelectionColorAnimSpec,
        label = "noteContainerColor"
    )
    val borderColor by animateColorAsState(
        targetValue = targetBorderColor,
        animationSpec = SelectionColorAnimSpec,
        label = "noteBorderColor"
    )
    val borderWidth by animateDpAsState(
        targetValue = targetBorderWidth,
        animationSpec = SelectionDpAnimSpec,
        label = "noteBorderWidth"
    )
    val border = if (borderWidth > 0.05.dp) BorderStroke(borderWidth, borderColor) else null

    val interactiveModifier = if (onClick != null || onLongClick != null) {
        val baseClickable = Modifier.combinedClickable(
            interactionSource = interactionSource,
            indication = LocalIndication.current,
            onClick = {
                if (!isSelectionMode) {
                    cardBounds?.let { bounds ->
                        cardTransitionRegistry.recordOrigin(
                            noteId = note.id,
                            boundsInRoot = bounds,
                            cornerRadiusDp = 16f,
                            snapshot = CardTransitionSnapshot(
                                title = displayTitle,
                                preview = note.resolvedPreview,
                                timeLabel = timeLabel,
                                isPinned = note.isPinned,
                                specialTypeLabel = specialTypeLabel,
                                containerColor = baseCardContainerColor,
                                titleColor = titleColor,
                                previewColor = previewColor,
                                metaColor = secondaryMetaColor,
                                maxPreviewLines = maxPreviewLines,
                                showPreview = showPreviewLine
                            )
                        )
                    }
                }
                onClick?.invoke()
            },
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

    Card(
        modifier = modifier
            .fillMaxWidth()
            .onGloballyPositioned { coords ->
                val bounds = coords.boundsInRoot()
                cardBounds = bounds
                cardTransitionRegistry.updateLiveBounds(note.id, bounds)
            }
            .graphicsLayer {
                if (pressScale != 1f) {
                    scaleX = pressScale
                    scaleY = pressScale
                }
            },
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
                                    remember(note.resolvedPreview, keyword, highlightColor) {
                                        buildHighlightedAnnotatedString(note.resolvedPreview, keyword, highlightColor)
                                    }
                                } else {
                                    buildMarkdownAnnotatedString(note.rawFormattedLines)
                                }
                            }

                            NoteType.TODO -> {
                                if (keyword.isNotBlank()) {
                                    remember(note.resolvedPreview, keyword, highlightColor) {
                                        buildHighlightedAnnotatedString(note.resolvedPreview, keyword, highlightColor)
                                    }
                                } else {
                                    buildTodoAnnotatedString(note.rawFormattedLines)
                                }
                            }

                            else -> remember(note.resolvedPreview, keyword, highlightColor) {
                                buildHighlightedAnnotatedString(note.resolvedPreview, keyword, highlightColor)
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
                        Icon(
                            imageVector = Icons.Default.PushPin,
                            contentDescription = null,
                            tint = PinGoldColor,
                            modifier = Modifier.size(12.dp).rotate(42f)
                        )
                        Text(
                            text = stringResource(Res.string.pinned),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Medium,
                            color = PinGoldColor,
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

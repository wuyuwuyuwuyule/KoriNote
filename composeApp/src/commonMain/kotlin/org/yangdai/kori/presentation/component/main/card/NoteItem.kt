package org.yangdai.kori.presentation.component.main.card

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kori.composeapp.generated.resources.Res
import kori.composeapp.generated.resources.drawing
import kori.composeapp.generated.resources.image_note
import kori.composeapp.generated.resources.markdown
import kori.composeapp.generated.resources.pinned
import kori.composeapp.generated.resources.todo_text
import kori.composeapp.generated.resources.untitled_note
import org.jetbrains.compose.resources.stringResource
import org.yangdai.kori.data.local.entity.NoteEntity
import org.yangdai.kori.data.local.entity.NoteType
import org.yangdai.kori.presentation.screen.settings.CardSize
import org.yangdai.kori.presentation.theme.LocalAppConfig

data class NoteItemProperties(
    val showCreatedTime: Boolean = false,
    val cardSize: CardSize = CardSize.DEFAULT,
    val clipOverflow: Boolean = false
)

@Composable
fun LazyStaggeredGridItemScope.NoteItem(
    keyword: String,
    note: NoteEntity,
    noteItemProperties: NoteItemProperties,
    isSelected: Boolean,
    isSelectionMode: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    NoteCard(
        modifier = Modifier.animateItem(),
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
    val isDark = LocalAppConfig.current.darkMode
    val cardShape = RoundedCornerShape(16.dp)
    val selectionAnimSpec = remember { tween<Float>(durationMillis = 200, easing = FastOutSlowInEasing) }
    val colorAnimSpec = remember { tween<Color>(durationMillis = 200, easing = FastOutSlowInEasing) }
    val dpAnimSpec = remember { tween<androidx.compose.ui.unit.Dp>(durationMillis = 200, easing = FastOutSlowInEasing) }

    val selectionProgress by animateFloatAsState(
        targetValue = if (isSelectionMode) 1f else 0f,
        animationSpec = selectionAnimSpec,
        label = "noteSelectionProgress"
    )
    // Preserve last checked state during exit fade-out so the selected card doesn't flash-uncheck mid-animation
    var displayChecked by remember { mutableStateOf(isSelected) }
    if (isSelectionMode) {
        displayChecked = isSelected
    }

    val targetContainerColor = when {
        isSelected -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
        isDark -> MaterialTheme.colorScheme.surfaceContainerLow
        else -> MaterialTheme.colorScheme.surfaceContainerLowest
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

    val containerColor by animateColorAsState(
        targetValue = targetContainerColor,
        animationSpec = colorAnimSpec,
        label = "noteContainerColor"
    )
    val borderColor by animateColorAsState(
        targetValue = targetBorderColor,
        animationSpec = colorAnimSpec,
        label = "noteBorderColor"
    )
    val borderWidth by animateDpAsState(
        targetValue = targetBorderWidth,
        animationSpec = dpAnimSpec,
        label = "noteBorderWidth"
    )
    val border = if (borderWidth > 0.05.dp) BorderStroke(borderWidth, borderColor) else null

    val interactiveModifier = if (onClick != null || onLongClick != null) {
        Modifier
            .combinedClickable(
                onClick = { onClick?.invoke() },
                onLongClick = { onLongClick?.invoke() }
            )
            .pointerInput(onLongClick) {
                if (onLongClick == null) return@pointerInput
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
        Modifier
    }

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = cardShape,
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
                val (resolvedTitle, resolvedPreview) = remember(
                    note.id,
                    note.title,
                    note.content,
                    note.noteType
                ) {
                    resolveCardTitleAndPreview(note)
                }
                val hasImage = remember(note.id, note.noteType, note.content) {
                    extractFirstNoteImageUrl(note) != null
                }
                val highlightColor = MaterialTheme.colorScheme.primaryContainer

                val displayTitle = when {
                    resolvedTitle.isNotBlank() -> resolvedTitle
                    note.noteType == NoteType.Drawing -> stringResource(Res.string.drawing)
                    hasImage -> stringResource(Res.string.image_note)
                    else -> stringResource(Res.string.untitled_note)
                }
                val titleColor = if (resolvedTitle.isNotBlank()) {
                    MaterialTheme.colorScheme.onSurface
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                }

                Text(
                    text = buildHighlightedAnnotatedString(displayTitle, keyword, highlightColor),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = titleColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                if (noteItemProperties.cardSize != CardSize.TITLE_ONLY && note.noteType != NoteType.Drawing) {
                    val maxPreviewLines = if (noteItemProperties.cardSize == CardSize.DEFAULT) 2 else 1
                    val overflow = if (noteItemProperties.clipOverflow) TextOverflow.Clip else TextOverflow.Ellipsis

                    if (resolvedPreview.isNotBlank()) {
                        val previewText = when (note.noteType) {
                            NoteType.MARKDOWN -> {
                                val rawLines = remember(note.id, note.title, note.content) {
                                    val lines = note.content.lineSequence()
                                        .map { it.trim() }
                                        .filter { it.isNotEmpty() }
                                    val trimmed = if (note.title.isBlank()) lines.drop(1) else lines
                                    trimmed.take(4).joinToString("\n")
                                }
                                if (keyword.isNotBlank()) {
                                    buildHighlightedAnnotatedString(resolvedPreview, keyword, highlightColor)
                                } else {
                                    buildMarkdownAnnotatedString(rawLines)
                                }
                            }

                            NoteType.TODO -> {
                                val rawLines = remember(note.id, note.title, note.content) {
                                    val lines = note.content.lineSequence()
                                        .map { it.trim() }
                                        .filter { it.isNotEmpty() }
                                    val trimmed = if (note.title.isBlank()) lines.drop(1) else lines
                                    trimmed.take(4).joinToString("\n")
                                }
                                if (keyword.isNotBlank()) {
                                    buildHighlightedAnnotatedString(resolvedPreview, keyword, highlightColor)
                                } else {
                                    buildTodoAnnotatedString(rawLines)
                                }
                            }

                            else -> buildHighlightedAnnotatedString(resolvedPreview, keyword, highlightColor)
                        }

                        Text(
                            text = previewText,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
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
                    val secondaryMetaColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f)
                    val dotColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.48f)

                    if (note.isPinned) {
                        val pinGold = Color(0xFFF5A623)
                        Icon(
                            imageVector = Icons.Default.PushPin,
                            contentDescription = null,
                            tint = pinGold,
                            modifier = Modifier.size(12.dp).rotate(42f)
                        )
                        Text(
                            text = stringResource(Res.string.pinned),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Medium,
                            color = pinGold,
                            maxLines = 1
                        )
                        Text(
                            text = "·",
                            style = MaterialTheme.typography.labelSmall,
                            color = dotColor
                        )
                    }

                    val instant = parseInstantOrNull(
                        if (noteItemProperties.showCreatedTime) note.createdAt else note.updatedAt
                    )
                    val timeLabel = instant?.let { formatRelativeInstant(it) }.orEmpty()
                    if (timeLabel.isNotEmpty()) {
                        Text(
                            text = timeLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = secondaryMetaColor,
                            maxLines = 1
                        )
                    }

                    val specialTypeLabel = when (note.noteType) {
                        NoteType.MARKDOWN -> stringResource(Res.string.markdown)
                        NoteType.TODO -> stringResource(Res.string.todo_text)
                        NoteType.Drawing -> stringResource(Res.string.drawing)
                        NoteType.RICH_TEXT, NoteType.PLAIN_TEXT -> null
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
                    note = note,
                    size = if (noteItemProperties.cardSize == CardSize.COMPACT) 60.dp else 72.dp,
                    modifier = Modifier.padding(start = 12.dp)
                )
            }
        }
    }
}

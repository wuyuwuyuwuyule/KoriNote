package org.yangdai.kori.presentation.component.note.richtext

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.FormatListBulleted
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kori.composeapp.generated.resources.Res
import kori.composeapp.generated.resources.note_toc
import kori.composeapp.generated.resources.outline_headings_count
import org.jetbrains.compose.resources.stringResource
import org.yangdai.kori.presentation.component.LazyListCapsuleScrollbar
import org.yangdai.kori.presentation.theme.LocalAppConfig
import kotlin.math.roundToInt

private val OutlineFabShape = RoundedCornerShape(24.dp)
private val OutlineDrawerShape = RoundedCornerShape(topStart = 22.dp, bottomStart = 22.dp)
private val OutlineItemShape = RoundedCornerShape(12.dp)

/**
 * 阅读模式右下角悬浮「目录」触发按钮（方案 A）。
 */
@Composable
fun OutlineFloatingButton(
    visible: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(180)) + scaleIn(initialScale = 0.86f, animationSpec = tween(200, easing = FastOutSlowInEasing)),
        exit = fadeOut(tween(150)) + scaleOut(targetScale = 0.88f, animationSpec = tween(160)),
        modifier = modifier
    ) {
        Surface(
            onClick = onClick,
            shape = OutlineFabShape,
            color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.92f),
            tonalElevation = 4.dp,
            shadowElevation = 4.dp,
            border = BorderStroke(
                width = 0.5.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
            )
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.FormatListBulleted,
                    contentDescription = stringResource(Res.string.note_toc),
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = stringResource(Res.string.note_toc),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}

/**
 * 阅读模式右侧滑出目录抽屉（支持层级缩进、当前章节高亮、点击平滑跳转、右滑关闭）。
 */
@Composable
fun NoteOutlineDrawerOverlay(
    visible: Boolean,
    headings: List<OutlineHeadingItem>,
    activeHeadingIndex: Int,
    onSelectHeading: (OutlineHeadingItem) -> Unit,
    onDismiss: () -> Unit
) {
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val hapticEnabled = LocalAppConfig.current.scrollbarHapticEnabled
    val listState = rememberLazyListState()
    var dragOffsetX by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(visible) {
        dragOffsetX = 0f
        if (visible && activeHeadingIndex in headings.indices) {
            listState.scrollToItem((activeHeadingIndex - 2).coerceAtLeast(0))
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        // Dimmed backdrop scrim
        AnimatedVisibility(
            visible = visible,
            enter = fadeIn(tween(220)),
            exit = fadeOut(tween(180))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.36f))
                    .pointerInput(onDismiss) {
                        detectTapGestures { onDismiss() }
                    }
            )
        }

        // Right slide-out drawer
        AnimatedVisibility(
            visible = visible,
            enter = slideInHorizontally(
                initialOffsetX = { fullWidth -> fullWidth },
                animationSpec = tween(durationMillis = 250, easing = FastOutSlowInEasing)
            ),
            exit = slideOutHorizontally(
                targetOffsetX = { fullWidth -> fullWidth },
                animationSpec = tween(durationMillis = 200, easing = FastOutSlowInEasing)
            ),
            modifier = Modifier.align(Alignment.CenterEnd)
        ) {
            val dismissThresholdPx = with(density) { 80.dp.toPx() }
            Surface(
                modifier = Modifier
                    .fillMaxHeight()
                    .widthIn(min = 248.dp, max = 296.dp)
                    .fillMaxWidth(0.76f)
                    .offset { IntOffset(x = dragOffsetX.roundToInt().coerceAtLeast(0), y = 0) }
                    .draggable(
                        orientation = Orientation.Horizontal,
                        state = rememberDraggableState { delta ->
                            dragOffsetX = (dragOffsetX + delta).coerceAtLeast(0f)
                        },
                        onDragStopped = { velocity ->
                            if (dragOffsetX > dismissThresholdPx || velocity > 900f) {
                                onDismiss()
                            }
                            dragOffsetX = 0f
                        }
                    ),
                shape = OutlineDrawerShape,
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                tonalElevation = 6.dp,
                shadowElevation = 10.dp
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .statusBarsPadding()
                        .navigationBarsPadding()
                ) {
                    // Drawer header
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 18.dp, end = 8.dp, top = 14.dp, bottom = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(Res.string.note_toc),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = stringResource(Res.string.outline_headings_count, headings.size),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f)
                            )
                        }
                        IconButton(onClick = onDismiss) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                    )

                    // Headings list + minimalist scrollbar
                    Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        LazyColumn(
                            state = listState,
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(
                                start = 10.dp,
                                end = 12.dp,
                                top = 10.dp,
                                bottom = 24.dp
                            ),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            items(
                                items = headings,
                                key = { "${it.index}_${it.level}_${it.text}" }
                            ) { item ->
                                val isActive = item.index == activeHeadingIndex
                                OutlineHeadingRow(
                                    item = item,
                                    isActive = isActive,
                                    onClick = {
                                        if (hapticEnabled) {
                                            haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                                        }
                                        onSelectHeading(item)
                                    }
                                )
                            }
                        }

                        LazyListCapsuleScrollbar(
                            state = listState,
                            totalItemCount = headings.size,
                            modifier = Modifier
                                .align(Alignment.CenterEnd)
                                .padding(vertical = 8.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun OutlineHeadingRow(
    item: OutlineHeadingItem,
    isActive: Boolean,
    onClick: () -> Unit
) {
    val indentDp = when (item.level) {
        1 -> 0.dp
        2 -> 14.dp
        else -> 28.dp
    }
    val textStyle = when (item.level) {
        1 -> MaterialTheme.typography.bodyMedium
        2 -> MaterialTheme.typography.bodySmall
        else -> MaterialTheme.typography.bodySmall
    }
    val fontWeight = when {
        isActive -> FontWeight.SemiBold
        item.level == 1 -> FontWeight.SemiBold
        item.level == 2 -> FontWeight.Medium
        else -> FontWeight.Normal
    }
    val textColor = when {
        isActive -> MaterialTheme.colorScheme.primary
        item.level == 1 -> MaterialTheme.colorScheme.onSurface
        item.level == 2 -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.86f)
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    val rowBg = if (isActive) {
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.48f)
    } else {
        Color.Transparent
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(OutlineItemShape)
            .background(rowBg)
            .clickable(onClick = onClick)
            .padding(start = 8.dp + indentDp, end = 10.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (isActive) {
            Box(
                modifier = Modifier
                    .width(3.dp)
                    .height(16.dp)
                    .background(MaterialTheme.colorScheme.primary, CircleShape)
            )
            Spacer(Modifier.width(8.dp))
        } else if (item.level >= 2) {
            Box(
                modifier = Modifier
                    .size(if (item.level == 2) 4.5.dp else 3.5.dp)
                    .background(
                        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.42f),
                        CircleShape
                    )
            )
            Spacer(Modifier.width(8.dp))
        }

        Text(
            text = item.text,
            style = textStyle,
            fontWeight = fontWeight,
            color = textColor,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
    }
}

package org.yangdai.kori.presentation.component.note.markdown

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MarkdownToolbarCustomizerSheet(
    config: MarkdownToolbarConfig,
    isTemplate: Boolean,
    hasTemplatesAction: Boolean,
    onConfigChanged: (MarkdownToolbarConfig) -> Unit,
    onDismissRequest: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val listState = rememberLazyListState()
    val haptic = LocalHapticFeedback.current
    val latestConfig by rememberUpdatedState(config)
    val latestOnConfigChanged by rememberUpdatedState(onConfigChanged)
    var statusMessage by remember { mutableStateOf<String?>(null) }

    val persistedPinned = remember(config, isTemplate, hasTemplatesAction) {
        config.visiblePinned(isTemplate, hasTemplatesAction)
    }
    val persistedSecondary = remember(config, isTemplate, hasTemplatesAction) {
        config.visibleSecondary(isTemplate, hasTemplatesAction)
    }

    var localPinned by remember { mutableStateOf(persistedPinned) }
    var localSecondary by remember { mutableStateOf(persistedSecondary) }
    var draggingTool by remember { mutableStateOf<MarkdownToolId?>(null) }
    var draggingInPinned by remember { mutableStateOf(true) }
    var dragOffsetY by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(persistedPinned, persistedSecondary, draggingTool) {
        if (draggingTool == null) {
            localPinned = persistedPinned
            localSecondary = persistedSecondary
        }
    }

    LaunchedEffect(statusMessage) {
        if (statusMessage != null) {
            delay(1800L)
            statusMessage = null
        }
    }

    fun trySwapDuringDrag() {
        val activeTool = draggingTool ?: return
        val group = if (draggingInPinned) localPinned else localSecondary
        val currentIndex = group.indexOf(activeTool)
        if (currentIndex == -1) return

        val visibleItems = listState.layoutInfo.visibleItemsInfo
        val currentInfo = visibleItems.firstOrNull { it.key == activeTool.id } ?: return
        val draggedCenterY = currentInfo.offset + currentInfo.size / 2f + dragOffsetY

        if (dragOffsetY > 0f && currentIndex < group.lastIndex) {
            val nextTool = group[currentIndex + 1]
            val nextInfo = visibleItems.firstOrNull { it.key == nextTool.id } ?: return
            val nextCenterY = nextInfo.offset + nextInfo.size / 2f
            if (draggedCenterY > nextCenterY) {
                val updated = group.toMutableList()
                updated[currentIndex] = nextTool
                updated[currentIndex + 1] = activeTool
                if (draggingInPinned) localPinned = updated else localSecondary = updated
                dragOffsetY -= (nextInfo.offset - currentInfo.offset).toFloat()
                haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
            }
        } else if (dragOffsetY < 0f && currentIndex > 0) {
            val prevTool = group[currentIndex - 1]
            val prevInfo = visibleItems.firstOrNull { it.key == prevTool.id } ?: return
            val prevCenterY = prevInfo.offset + prevInfo.size / 2f
            if (draggedCenterY < prevCenterY) {
                val updated = group.toMutableList()
                updated[currentIndex] = prevTool
                updated[currentIndex - 1] = activeTool
                if (draggingInPinned) localPinned = updated else localSecondary = updated
                dragOffsetY += (currentInfo.offset - prevInfo.offset).toFloat()
                haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
            }
        }
    }

    fun finishDrag() {
        if (draggingTool != null) {
            val currentConfig = latestConfig
            val updatedConfig = if (draggingInPinned) {
                currentConfig.reorderPinnedVisible(localPinned)
            } else {
                currentConfig.reorderSecondaryVisible(localSecondary)
            }
            if (updatedConfig != currentConfig) {
                latestOnConfigChanged(updatedConfig)
            }
        }
        draggingTool = null
        dragOffsetY = 0f
    }

    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        sheetState = sheetState,
        dragHandle = null,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.84f)
        ) {
            // Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "自定义工具栏",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "挑选常用功能常驻底部栏，长按拖动或点击箭头排序，其余自动收进二级菜单",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = onDismissRequest) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "关闭"
                    )
                }
            }

            HorizontalDivider(
                thickness = 0.5.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
            )

            AnimatedVisibility(
                visible = statusMessage != null,
                enter = fadeIn(),
                exit = fadeOut()
            ) {
                statusMessage?.let { msg ->
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 6.dp),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text(
                            text = msg,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                        )
                    }
                }
            }

            LazyColumn(
                state = listState,
                userScrollEnabled = draggingTool == null,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                item(key = "header_pinned") {
                    MarkdownSectionHeaderRow(
                        title = "常驻底部工具栏",
                        count = localPinned.size,
                        modifier = Modifier.padding(top = 2.dp, bottom = 4.dp)
                    )
                }

                if (localPinned.isEmpty()) {
                    item(key = "empty_pinned") {
                        MarkdownEmptySectionHint("至少保留 1 个常驻按钮")
                    }
                } else {
                    itemsIndexed(
                        items = localPinned,
                        key = { _, tool -> tool.id }
                    ) { index, tool ->
                        val isDragging = draggingTool == tool
                        MarkdownCustomizerRow(
                            tool = tool,
                            isPinned = true,
                            isDragging = isDragging,
                            canMoveUp = index > 0,
                            canMoveDown = index < localPinned.lastIndex,
                            onMoveUp = {
                                if (index > 0) {
                                    val updated = localPinned.toMutableList()
                                    val item = updated[index]
                                    updated[index] = updated[index - 1]
                                    updated[index - 1] = item
                                    haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                                    onConfigChanged(config.reorderPinnedVisible(updated))
                                }
                            },
                            onMoveDown = {
                                if (index < localPinned.lastIndex) {
                                    val updated = localPinned.toMutableList()
                                    val item = updated[index]
                                    updated[index] = updated[index + 1]
                                    updated[index + 1] = item
                                    haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                                    onConfigChanged(config.reorderPinnedVisible(updated))
                                }
                            },
                            onToggleSection = {
                                if (localPinned.size <= 1) {
                                    statusMessage = "常驻工具栏至少保留 1 个按钮"
                                } else {
                                    haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                                    onConfigChanged(config.moveToSecondary(tool))
                                }
                            },
                            modifier = Modifier
                                .then(if (isDragging) Modifier else Modifier.animateItem())
                                .zIndex(if (isDragging) 10f else 0f)
                                .graphicsLayer {
                                    if (isDragging) {
                                        translationY = dragOffsetY
                                        scaleX = 1.02f
                                        scaleY = 1.02f
                                    }
                                }
                                .pointerInput(tool.id) {
                                    detectDragGesturesAfterLongPress(
                                        onDragStart = {
                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                            draggingTool = tool
                                            draggingInPinned = true
                                            dragOffsetY = 0f
                                        },
                                        onDrag = { change, dragAmount ->
                                            if (draggingTool == tool) {
                                                change.consume()
                                                dragOffsetY += dragAmount.y
                                                trySwapDuringDrag()
                                            }
                                        },
                                        onDragEnd = { finishDrag() },
                                        onDragCancel = { finishDrag() }
                                    )
                                }
                        )
                    }
                }

                item(key = "header_secondary") {
                    MarkdownSectionHeaderRow(
                        title = "二级菜单（点击 ··· 展开）",
                        count = localSecondary.size,
                        modifier = Modifier.padding(top = 12.dp, bottom = 4.dp)
                    )
                }

                if (localSecondary.isEmpty()) {
                    item(key = "empty_secondary") {
                        MarkdownEmptySectionHint("暂无收进二级菜单的功能")
                    }
                } else {
                    itemsIndexed(
                        items = localSecondary,
                        key = { _, tool -> tool.id }
                    ) { index, tool ->
                        val isDragging = draggingTool == tool
                        MarkdownCustomizerRow(
                            tool = tool,
                            isPinned = false,
                            isDragging = isDragging,
                            canMoveUp = index > 0,
                            canMoveDown = index < localSecondary.lastIndex,
                            onMoveUp = {
                                if (index > 0) {
                                    val updated = localSecondary.toMutableList()
                                    val item = updated[index]
                                    updated[index] = updated[index - 1]
                                    updated[index - 1] = item
                                    haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                                    onConfigChanged(config.reorderSecondaryVisible(updated))
                                }
                            },
                            onMoveDown = {
                                if (index < localSecondary.lastIndex) {
                                    val updated = localSecondary.toMutableList()
                                    val item = updated[index]
                                    updated[index] = updated[index + 1]
                                    updated[index + 1] = item
                                    haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                                    onConfigChanged(config.reorderSecondaryVisible(updated))
                                }
                            },
                            onToggleSection = {
                                haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                                onConfigChanged(config.moveToPinned(tool))
                            },
                            modifier = Modifier
                                .then(if (isDragging) Modifier else Modifier.animateItem())
                                .zIndex(if (isDragging) 10f else 0f)
                                .graphicsLayer {
                                    if (isDragging) {
                                        translationY = dragOffsetY
                                        scaleX = 1.02f
                                        scaleY = 1.02f
                                    }
                                }
                                .pointerInput(tool.id) {
                                    detectDragGesturesAfterLongPress(
                                        onDragStart = {
                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                            draggingTool = tool
                                            draggingInPinned = false
                                            dragOffsetY = 0f
                                        },
                                        onDrag = { change, dragAmount ->
                                            if (draggingTool == tool) {
                                                change.consume()
                                                dragOffsetY += dragAmount.y
                                                trySwapDuringDrag()
                                            }
                                        },
                                        onDragEnd = { finishDrag() },
                                        onDragCancel = { finishDrag() }
                                    )
                                }
                        )
                    }
                }
            }

            HorizontalDivider(
                thickness = 0.5.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
            )

            // Footer
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                TextButton(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                        onConfigChanged(MarkdownToolbarConfig.DEFAULT)
                        statusMessage = "已恢复默认工具栏布局"
                    }
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Refresh,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(5.dp))
                    Text("恢复默认", fontWeight = FontWeight.SemiBold)
                }

                Button(
                    onClick = onDismissRequest,
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp)
                ) {
                    Text("完成", fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
private fun MarkdownSectionHeaderRow(
    title: String,
    count: Int,
    modifier: Modifier = Modifier
) {
    Text(
        text = "$title（$count）",
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier.padding(horizontal = 2.dp)
    )
}

@Composable
private fun MarkdownEmptySectionHint(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 14.dp)
    )
}

@Composable
private fun MarkdownCustomizerRow(
    tool: MarkdownToolId,
    isPinned: Boolean,
    isDragging: Boolean,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onToggleSection: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (isDragging) {
            MaterialTheme.colorScheme.surfaceContainerHigh
        } else {
            MaterialTheme.colorScheme.surfaceContainer
        },
        shadowElevation = if (isDragging) 6.dp else 0.dp,
        border = BorderStroke(
            width = if (isDragging) 1.dp else 0.5.dp,
            color = if (isDragging) {
                MaterialTheme.colorScheme.primary.copy(alpha = 0.7f)
            } else {
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
            }
        ),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                contentAlignment = Alignment.Center
            ) {
                MarkdownToolIcon(
                    tool = tool,
                    headingLevel = 0,
                    tint = MaterialTheme.colorScheme.onSurface
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = tool.label,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = tool.group,
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                MarkdownMiniOrderButton(
                    icon = Icons.Default.KeyboardArrowUp,
                    contentDescription = "上移",
                    enabled = canMoveUp,
                    onClick = onMoveUp
                )
                MarkdownMiniOrderButton(
                    icon = Icons.Default.KeyboardArrowDown,
                    contentDescription = "下移",
                    enabled = canMoveDown,
                    onClick = onMoveDown
                )
                Spacer(Modifier.width(2.dp))
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (isPinned) {
                        MaterialTheme.colorScheme.surfaceContainerHighest
                    } else {
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                    },
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(role = Role.Button, onClick = onToggleSection)
                ) {
                    Text(
                        text = if (isPinned) "移入二级" else "设为常驻",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (isPinned) {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        } else {
                            MaterialTheme.colorScheme.primary
                        },
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun MarkdownMiniOrderButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    enabled: Boolean,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
        modifier = Modifier
            .size(30.dp)
            .clip(RoundedCornerShape(8.dp))
            .alpha(if (enabled) 1f else 0.28f)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

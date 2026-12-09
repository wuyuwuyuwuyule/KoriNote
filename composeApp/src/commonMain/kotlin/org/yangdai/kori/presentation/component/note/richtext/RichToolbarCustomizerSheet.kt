package org.yangdai.kori.presentation.component.note.richtext

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RichToolbarCustomizerSheet(
    config: RichToolbarConfig,
    onConfigChanged: (RichToolbarConfig) -> Unit,
    onDismissRequest: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val haptic = LocalHapticFeedback.current
    var statusMessage by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(statusMessage) {
        if (statusMessage != null) {
            delay(1800L)
            statusMessage = null
        }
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
                        text = "挑选常用功能常驻底部栏，调整排列顺序，其余自动收进二级菜单",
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

            // Smooth, flicker-free list with stable item keys and native animateItem() transitions
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                item(key = "header_pinned") {
                    SectionHeaderRow(
                        title = "常驻底部工具栏",
                        count = config.pinned.size,
                        modifier = Modifier.padding(top = 2.dp, bottom = 4.dp)
                    )
                }

                if (config.pinned.isEmpty()) {
                    item(key = "empty_pinned") {
                        EmptySectionHint("至少保留 1 个常驻按钮")
                    }
                } else {
                    itemsIndexed(
                        items = config.pinned,
                        key = { _, tool -> tool.id }
                    ) { index, tool ->
                        ToolbarCustomizerRow(
                            tool = tool,
                            isPinned = true,
                            canMoveUp = index > 0,
                            canMoveDown = index < config.pinned.lastIndex,
                            onMoveUp = {
                                if (index > 0) {
                                    val updated = config.pinned.toMutableList()
                                    val item = updated[index]
                                    updated[index] = updated[index - 1]
                                    updated[index - 1] = item
                                    haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                                    onConfigChanged(config.copy(pinned = updated))
                                }
                            },
                            onMoveDown = {
                                if (index < config.pinned.lastIndex) {
                                    val updated = config.pinned.toMutableList()
                                    val item = updated[index]
                                    updated[index] = updated[index + 1]
                                    updated[index + 1] = item
                                    haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                                    onConfigChanged(config.copy(pinned = updated))
                                }
                            },
                            onToggleSection = {
                                if (config.pinned.size <= 1) {
                                    statusMessage = "常驻工具栏至少保留 1 个按钮"
                                } else {
                                    haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                                    onConfigChanged(
                                        RichToolbarConfig(
                                            pinned = config.pinned.filterNot { it == tool },
                                            secondary = listOf(tool) + config.secondary
                                        )
                                    )
                                }
                            },
                            modifier = Modifier.animateItem()
                        )
                    }
                }

                item(key = "header_secondary") {
                    SectionHeaderRow(
                        title = "二级菜单（点击 ··· 展开）",
                        count = config.secondary.size,
                        modifier = Modifier.padding(top = 12.dp, bottom = 4.dp)
                    )
                }

                if (config.secondary.isEmpty()) {
                    item(key = "empty_secondary") {
                        EmptySectionHint("暂无收进二级菜单的功能")
                    }
                } else {
                    itemsIndexed(
                        items = config.secondary,
                        key = { _, tool -> tool.id }
                    ) { index, tool ->
                        ToolbarCustomizerRow(
                            tool = tool,
                            isPinned = false,
                            canMoveUp = index > 0,
                            canMoveDown = index < config.secondary.lastIndex,
                            onMoveUp = {
                                if (index > 0) {
                                    val updated = config.secondary.toMutableList()
                                    val item = updated[index]
                                    updated[index] = updated[index - 1]
                                    updated[index - 1] = item
                                    haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                                    onConfigChanged(config.copy(secondary = updated))
                                }
                            },
                            onMoveDown = {
                                if (index < config.secondary.lastIndex) {
                                    val updated = config.secondary.toMutableList()
                                    val item = updated[index]
                                    updated[index] = updated[index + 1]
                                    updated[index + 1] = item
                                    haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                                    onConfigChanged(config.copy(secondary = updated))
                                }
                            },
                            onToggleSection = {
                                haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                                onConfigChanged(
                                    RichToolbarConfig(
                                        pinned = config.pinned + tool,
                                        secondary = config.secondary.filterNot { it == tool }
                                    )
                                )
                            },
                            modifier = Modifier.animateItem()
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
                        onConfigChanged(RichToolbarConfig.DEFAULT)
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
private fun SectionHeaderRow(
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
private fun EmptySectionHint(text: String) {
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
private fun ToolbarCustomizerRow(
    tool: RichToolId,
    isPinned: Boolean,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onToggleSection: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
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
                RichToolIcon(
                    tool = tool,
                    state = null,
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
                MiniOrderButton(
                    icon = Icons.Default.KeyboardArrowUp,
                    contentDescription = "上移",
                    enabled = canMoveUp,
                    onClick = onMoveUp
                )
                MiniOrderButton(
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
private fun MiniOrderButton(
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

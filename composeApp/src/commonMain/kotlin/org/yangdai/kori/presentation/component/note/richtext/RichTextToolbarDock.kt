package org.yangdai.kori.presentation.component.note.richtext

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.FormatListBulleted
import androidx.compose.material.icons.automirrored.outlined.Redo
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material.icons.outlined.AttachFile
import androidx.compose.material.icons.outlined.BorderColor
import androidx.compose.material.icons.outlined.Checklist
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.FormatAlignCenter
import androidx.compose.material.icons.outlined.FormatAlignLeft
import androidx.compose.material.icons.outlined.FormatAlignRight
import androidx.compose.material.icons.outlined.FormatBold
import androidx.compose.material.icons.outlined.FormatItalic
import androidx.compose.material.icons.outlined.FormatListNumbered
import androidx.compose.material.icons.outlined.FormatQuote
import androidx.compose.material.icons.outlined.FormatUnderlined
import androidx.compose.material.icons.outlined.HorizontalRule
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material.icons.outlined.StrikethroughS
import androidx.compose.material.icons.outlined.TableChart
import androidx.compose.material.icons.outlined.Title
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun RichTextToolbarDock(
    visible: Boolean,
    readOnly: Boolean,
    config: RichToolbarConfig,
    controller: RichTextEditorController,
    onOpenCustomizer: () -> Unit,
    modifier: Modifier = Modifier
) {
    LaunchedEffect(visible, readOnly) {
        if (!visible || readOnly) {
            controller.bottomBarOcclusionPx = 0
        }
    }

    val state = controller.toolbarState
    val activePanel = controller.activePanel
    var displayedPanel by remember { mutableStateOf(activePanel) }
    if (activePanel != null) {
        displayedPanel = activePanel
    }

    AnimatedVisibility(
        visible = visible && !readOnly,
        enter = fadeIn(tween(110)),
        exit = fadeOut(tween(100)),
        modifier = modifier
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .onSizeChanged { controller.bottomBarOcclusionPx = it.height }
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {}
                ),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            tonalElevation = 2.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .windowInsetsPadding(
                        WindowInsets.ime
                            .union(WindowInsets.navigationBars)
                            .only(WindowInsetsSides.Bottom)
                    )
                    .windowInsetsPadding(
                        WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal)
                    )
            ) {
                HorizontalDivider(
                    thickness = 0.5.dp,
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
                )

                // 1. Contextual bar (image / attachment / HR / table / link)
                RichContextBarSection(
                    state = state,
                    activePanel = activePanel,
                    controller = controller
                )

                // 2. Expandable sub-panel (secondary / heading / textColor / highlight / align / link)
                AnimatedVisibility(
                    visible = activePanel != null,
                    enter = expandVertically(tween(160)) + fadeIn(tween(130)),
                    exit = shrinkVertically(tween(130)) + fadeOut(tween(100))
                ) {
                    val panelToShow = displayedPanel
                    if (panelToShow != null) {
                        AnimatedContent(
                            targetState = panelToShow,
                            modifier = Modifier.fillMaxWidth(),
                            transitionSpec = {
                                (fadeIn(tween(120)) togetherWith fadeOut(tween(90)))
                                    .using(SizeTransform(clip = true) { _, _ -> tween(150) })
                            },
                            label = "richSubPanelContent"
                        ) { panel ->
                            RichSubPanelContent(
                                panel = panel,
                                config = config,
                                state = state,
                                readOnly = readOnly,
                                controller = controller,
                                onOpenCustomizer = onOpenCustomizer
                            )
                        }
                    }
                }

                // 3. Main pinned toolbar strip (hidden when only an image is selected so the bar stays clean)
                val showMainToolbarRow = state.selectedImage == null || activePanel != null
                AnimatedVisibility(
                    visible = showMainToolbarRow,
                    enter = expandVertically(tween(140)) + fadeIn(tween(110)),
                    exit = shrinkVertically(tween(120)) + fadeOut(tween(90))
                ) {
                    RichMainToolbarRow(
                        pinnedTools = config.pinned,
                        state = state,
                        activePanel = activePanel,
                        readOnly = readOnly,
                        onToolClick = { tool -> handleToolTap(tool, fromSecondary = false, controller = controller) },
                        onMoreClick = { controller.togglePanel(RichToolbarPanel.SECONDARY) }
                    )
                }
            }
        }
    }
}

private fun handleToolTap(
    tool: RichToolId,
    fromSecondary: Boolean,
    controller: RichTextEditorController
) {
    when (tool) {
        RichToolId.HEADING -> controller.togglePanel(RichToolbarPanel.HEADING)
        RichToolId.TEXT_COLOR -> controller.togglePanel(RichToolbarPanel.TEXT_COLOR)
        RichToolId.HIGHLIGHT -> controller.togglePanel(RichToolbarPanel.HIGHLIGHT)
        RichToolId.ALIGN -> controller.togglePanel(RichToolbarPanel.ALIGN)
        RichToolId.LINK -> controller.togglePanel(RichToolbarPanel.LINK)
        RichToolId.IMAGE -> {
            controller.closePanel()
            controller.dispatch(RichEditorCommand.PickImage)
        }
        RichToolId.ATTACHMENT -> {
            controller.closePanel()
            controller.dispatch(RichEditorCommand.PickAttachment)
        }
        else -> {
            controller.dispatch(RichEditorCommand.ExecTool(tool))
            if (fromSecondary) {
                controller.closePanel()
            }
        }
    }
}

@Composable
private fun RichMainToolbarRow(
    pinnedTools: List<RichToolId>,
    state: RichEditorToolbarState,
    activePanel: RichToolbarPanel?,
    readOnly: Boolean,
    onToolClick: (RichToolId) -> Unit,
    onMoreClick: () -> Unit
) {
    val scrollState = rememberScrollState()

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(50.dp)
            .padding(horizontal = 6.dp)
            .focusProperties { canFocus = false },
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .horizontalScroll(scrollState)
                .padding(horizontal = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            pinnedTools.forEach { tool ->
                val isActive = state.isToolActive(tool, activePanel)
                val isDisabled = state.isToolDisabled(tool, readOnly)
                RichToolButton(
                    tool = tool,
                    state = state,
                    active = isActive,
                    enabled = !isDisabled,
                    onClick = { onToolClick(tool) }
                )
            }
        }

        Box(
            modifier = Modifier
                .padding(horizontal = 4.dp)
                .width(1.dp)
                .height(24.dp)
                .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f))
        )

        val isMoreActive = activePanel == RichToolbarPanel.SECONDARY
        val moreBg by animateColorAsState(
            targetValue = if (isMoreActive) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.surfaceContainerHighest
            },
            animationSpec = tween(120),
            label = "moreBtnBg"
        )
        val moreFg by animateColorAsState(
            targetValue = if (isMoreActive) {
                MaterialTheme.colorScheme.onPrimary
            } else {
                MaterialTheme.colorScheme.onSurface
            },
            animationSpec = tween(120),
            label = "moreBtnFg"
        )

        Box(
            modifier = Modifier
                .widthIn(min = 42.dp)
                .height(38.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(moreBg)
                .focusProperties { canFocus = false }
                .clickable(
                    role = Role.Button,
                    onClick = onMoreClick
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Outlined.MoreHoriz,
                contentDescription = "更多工具",
                tint = moreFg,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
private fun RichToolButton(
    tool: RichToolId,
    state: RichEditorToolbarState,
    active: Boolean,
    enabled: Boolean,
    onClick: () -> Unit
) {
    val bgColor by animateColorAsState(
        targetValue = if (active) {
            MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)
        } else {
            Color.Transparent
        },
        animationSpec = tween(120),
        label = "toolBg_${tool.id}"
    )
    val contentColor by animateColorAsState(
        targetValue = if (active) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.onSurface
        },
        animationSpec = tween(120),
        label = "toolFg_${tool.id}"
    )

    Box(
        modifier = Modifier
            .widthIn(min = 40.dp)
            .height(38.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(bgColor)
            .alpha(if (enabled) 1f else 0.32f)
            .focusProperties { canFocus = false }
            .clickable(
                enabled = enabled,
                role = Role.Button,
                onClick = onClick
            )
            .padding(horizontal = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        RichToolIcon(
            tool = tool,
            state = state,
            tint = contentColor
        )
    }
}

@Composable
fun RichToolIcon(
    tool: RichToolId,
    state: RichEditorToolbarState?,
    tint: Color,
    modifier: Modifier = Modifier
) {
    when (tool) {
        RichToolId.HEADING -> {
            val level = state?.headingLevel ?: 0
            if (level in 1..3) {
                Text(
                    text = "H$level",
                    color = tint,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                )
            } else {
                Icon(
                    imageVector = Icons.Outlined.Title,
                    contentDescription = tool.label,
                    tint = tint,
                    modifier = modifier.size(20.dp)
                )
            }
        }

        RichToolId.TEXT_COLOR -> {
            val indicatorColor = parseCssColorOrNull(state?.textColor) ?: tint
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
                modifier = modifier
            ) {
                Text(
                    text = "A",
                    color = tint,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    lineHeight = 14.sp
                )
                Spacer(Modifier.height(1.dp))
                Box(
                    modifier = Modifier
                        .width(15.dp)
                        .height(3.dp)
                        .clip(RoundedCornerShape(1.5.dp))
                        .background(indicatorColor)
                )
            }
        }

        RichToolId.HIGHLIGHT -> {
            val indicatorColor = parseCssColorOrNull(state?.highlightColor)
                ?: MaterialTheme.colorScheme.primary
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
                modifier = modifier
            ) {
                Icon(
                    imageVector = Icons.Outlined.BorderColor,
                    contentDescription = tool.label,
                    tint = tint,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(Modifier.height(1.dp))
                Box(
                    modifier = Modifier
                        .width(15.dp)
                        .height(3.dp)
                        .clip(RoundedCornerShape(1.5.dp))
                        .background(indicatorColor)
                )
            }
        }

        RichToolId.ALIGN -> {
            val icon = when (state?.textAlign) {
                "center" -> Icons.Outlined.FormatAlignCenter
                "right" -> Icons.Outlined.FormatAlignRight
                else -> Icons.Outlined.FormatAlignLeft
            }
            Icon(
                imageVector = icon,
                contentDescription = tool.label,
                tint = tint,
                modifier = modifier.size(20.dp)
            )
        }

        else -> {
            Icon(
                imageVector = tool.defaultIconVector(),
                contentDescription = tool.label,
                tint = tint,
                modifier = modifier.size(20.dp)
            )
        }
    }
}

fun RichToolId.defaultIconVector(): ImageVector = when (this) {
    RichToolId.UNDO -> Icons.AutoMirrored.Outlined.Undo
    RichToolId.REDO -> Icons.AutoMirrored.Outlined.Redo
    RichToolId.HEADING -> Icons.Outlined.Title
    RichToolId.BOLD -> Icons.Outlined.FormatBold
    RichToolId.ITALIC -> Icons.Outlined.FormatItalic
    RichToolId.UNDERLINE -> Icons.Outlined.FormatUnderlined
    RichToolId.STRIKE -> Icons.Outlined.StrikethroughS
    RichToolId.TEXT_COLOR -> Icons.Outlined.Title
    RichToolId.HIGHLIGHT -> Icons.Outlined.BorderColor
    RichToolId.ALIGN -> Icons.Outlined.FormatAlignLeft
    RichToolId.BLOCKQUOTE -> Icons.Outlined.FormatQuote
    RichToolId.HORIZONTAL_RULE -> Icons.Outlined.HorizontalRule
    RichToolId.TASK_LIST -> Icons.Outlined.Checklist
    RichToolId.BULLET_LIST -> Icons.AutoMirrored.Outlined.FormatListBulleted
    RichToolId.ORDERED_LIST -> Icons.Outlined.FormatListNumbered
    RichToolId.CODE_BLOCK -> Icons.Outlined.Code
    RichToolId.IMAGE -> Icons.Outlined.Image
    RichToolId.ATTACHMENT -> Icons.Outlined.AttachFile
    RichToolId.TABLE -> Icons.Outlined.TableChart
    RichToolId.LINK -> Icons.Outlined.Link
}

@Composable
private fun RichContextBarSection(
    state: RichEditorToolbarState,
    activePanel: RichToolbarPanel?,
    controller: RichTextEditorController
) {
    val hasContext = state.selectedImage != null ||
        state.selectedAttachment != null ||
        state.isHrSelected ||
        state.inTable ||
        (state.inLink && activePanel != RichToolbarPanel.LINK)

    AnimatedVisibility(
        visible = hasContext,
        enter = expandVertically(tween(140)) + fadeIn(tween(110)),
        exit = shrinkVertically(tween(120)) + fadeOut(tween(90))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surfaceContainer)
                .focusProperties { canFocus = false }
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 10.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                when {
                    state.selectedImage != null -> {
                        val img = state.selectedImage
                        ContextLabel("缩放")
                        val scales = listOf(50 to "50%", 75 to "75%", 100 to "原图", 125 to "125%")
                        scales.forEach { (scale, label) ->
                            ContextChip(
                                text = label,
                                active = img.scale == scale,
                                onClick = { controller.dispatch(RichEditorCommand.SetImageScale(scale)) }
                            )
                        }
                        ContextChip(
                            text = "查看大图",
                            onClick = {
                                if (img.url.isNotBlank()) {
                                    controller.dispatch(RichEditorCommand.OpenImageViewer(img.url))
                                }
                            }
                        )
                        ContextChip(
                            text = "删除",
                            danger = true,
                            onClick = { controller.dispatch(RichEditorCommand.DeleteSelection) }
                        )
                    }

                    state.selectedAttachment != null -> {
                        val att = state.selectedAttachment
                        val shortName = if (att.name.length > 18) att.name.take(18) + "…" else att.name
                        ContextLabel(shortName)
                        ContextChip(
                            text = "打开",
                            active = true,
                            onClick = {
                                if (att.src.isNotBlank()) {
                                    controller.dispatch(
                                        RichEditorCommand.OpenAttachment(att.src, att.name, att.mime)
                                    )
                                }
                            }
                        )
                        ContextChip(
                            text = "另存为",
                            onClick = {
                                if (att.src.isNotBlank()) {
                                    controller.dispatch(
                                        RichEditorCommand.SaveAttachmentAs(att.src, att.name, att.mime)
                                    )
                                }
                            }
                        )
                        ContextChip(
                            text = "删除",
                            danger = true,
                            onClick = { controller.dispatch(RichEditorCommand.DeleteSelection) }
                        )
                    }

                    state.isHrSelected -> {
                        ContextLabel("已选中分割线")
                        ContextChip(
                            text = "删除分割线",
                            danger = true,
                            onClick = { controller.dispatch(RichEditorCommand.DeleteSelection) }
                        )
                    }

                    state.inTable -> {
                        ContextLabel("表格")
                        val actions = listOf(
                            Triple("+ 行", "addRowAfter", false),
                            Triple("- 行", "deleteRow", false),
                            Triple("+ 列", "addColumnAfter", false),
                            Triple("- 列", "deleteColumn", false),
                            Triple("切换表头", "toggleHeaderRow", false),
                            Triple("删除表格", "deleteTable", true)
                        )
                        actions.forEach { (label, action, danger) ->
                            ContextChip(
                                text = label,
                                danger = danger,
                                onClick = { controller.dispatch(RichEditorCommand.TableAction(action)) }
                            )
                        }
                    }

                    state.inLink && activePanel != RichToolbarPanel.LINK -> {
                        val href = state.linkHref
                        val shortHref = when {
                            href.isBlank() -> "超链接"
                            href.length > 26 -> href.take(26) + "…"
                            else -> href
                        }
                        ContextLabel(shortHref)
                        ContextChip(
                            text = "打开",
                            onClick = {
                                if (href.isNotBlank()) {
                                    controller.dispatch(RichEditorCommand.OpenLink(href))
                                }
                            }
                        )
                        ContextChip(
                            text = "编辑",
                            onClick = { controller.activePanel = RichToolbarPanel.LINK }
                        )
                        ContextChip(
                            text = "取消链接",
                            danger = true,
                            onClick = { controller.dispatch(RichEditorCommand.UnsetLink) }
                        )
                    }
                }
            }
            HorizontalDivider(
                thickness = 0.5.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
            )
        }
    }
}

@Composable
private fun ContextLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.padding(end = 2.dp)
    )
}

@Composable
private fun ContextChip(
    text: String,
    active: Boolean = false,
    danger: Boolean = false,
    onClick: () -> Unit
) {
    val bgColor = when {
        danger -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.7f)
        active -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.surfaceContainerLow
    }
    val fgColor = when {
        danger -> MaterialTheme.colorScheme.error
        active -> MaterialTheme.colorScheme.onPrimary
        else -> MaterialTheme.colorScheme.onSurface
    }
    val border = when {
        danger || active -> null
        else -> BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))
    }

    Surface(
        shape = RoundedCornerShape(8.dp),
        color = bgColor,
        border = border,
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .focusProperties { canFocus = false }
            .clickable(
                role = Role.Button,
                onClick = onClick
            )
    ) {
        Text(
            text = text,
            color = fgColor,
            fontSize = 12.sp,
            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
        )
    }
}

@Composable
private fun RichSubPanelContent(
    panel: RichToolbarPanel,
    config: RichToolbarConfig,
    state: RichEditorToolbarState,
    readOnly: Boolean,
    controller: RichTextEditorController,
    onOpenCustomizer: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceContainer)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp)
        ) {
            when (panel) {
                RichToolbarPanel.SECONDARY -> SecondaryToolsSubPanel(
                    secondaryTools = config.secondary,
                    state = state,
                    activePanel = panel,
                    readOnly = readOnly,
                    onToolClick = { handleToolTap(it, fromSecondary = true, controller = controller) },
                    onOpenCustomizer = {
                        controller.closePanel()
                        onOpenCustomizer()
                    }
                )

                RichToolbarPanel.HEADING -> HeadingSubPanel(
                    currentLevel = state.headingLevel,
                    onSelect = { level ->
                        controller.dispatch(RichEditorCommand.SetHeading(level))
                        controller.closePanel()
                    }
                )

                RichToolbarPanel.TEXT_COLOR -> ColorSubPanel(
                    title = "字体颜色",
                    options = RICH_TEXT_COLORS,
                    currentValue = state.textColor,
                    isHighlight = false,
                    onSelect = { css ->
                        controller.dispatch(RichEditorCommand.SetTextColor(css))
                        controller.closePanel()
                    }
                )

                RichToolbarPanel.HIGHLIGHT -> ColorSubPanel(
                    title = "文字背景高亮",
                    options = RICH_HIGHLIGHT_COLORS,
                    currentValue = state.highlightColor,
                    isHighlight = true,
                    onSelect = { css ->
                        controller.dispatch(RichEditorCommand.SetHighlightColor(css))
                        controller.closePanel()
                    }
                )

                RichToolbarPanel.ALIGN -> AlignSubPanel(
                    currentAlign = state.textAlign,
                    onSelect = { align ->
                        controller.dispatch(RichEditorCommand.SetAlign(align))
                        controller.closePanel()
                    }
                )

                RichToolbarPanel.LINK -> LinkSubPanel(
                    initialHref = state.linkHref,
                    initialText = state.selectedText,
                    onApply = { url, label ->
                        controller.dispatch(RichEditorCommand.ApplyLink(url, label))
                        controller.closePanel()
                    },
                    onRemove = {
                        controller.dispatch(RichEditorCommand.UnsetLink)
                        controller.closePanel()
                    },
                    onCancel = {
                        controller.closePanel()
                        controller.dispatch(RichEditorCommand.FocusEditor)
                    }
                )
            }
        }
        HorizontalDivider(
            thickness = 0.5.dp,
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
        )
    }
}

@Composable
private fun SecondaryToolsSubPanel(
    secondaryTools: List<RichToolId>,
    state: RichEditorToolbarState,
    activePanel: RichToolbarPanel?,
    readOnly: Boolean,
    onToolClick: (RichToolId) -> Unit,
    onOpenCustomizer: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "更多工具",
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
            modifier = Modifier
                .clip(CircleShape)
                .focusProperties { canFocus = false }
                .clickable(
                    role = Role.Button,
                    onClick = onOpenCustomizer
                )
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 11.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.Tune,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = "自定义工具栏",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }

    if (secondaryTools.isEmpty()) {
        Text(
            text = "全部按钮都已设为常驻，可在右上角「自定义工具栏」中调整。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 12.dp)
        )
    } else {
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            secondaryTools.chunked(4).forEach { rowTools ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    rowTools.forEach { tool ->
                        val active = state.isToolActive(tool, activePanel)
                        val enabled = !state.isToolDisabled(tool, readOnly)
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (active) {
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerLow
                            },
                            border = BorderStroke(
                                width = if (active) 1.dp else 0.5.dp,
                                color = if (active) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
                                }
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(12.dp))
                                .alpha(if (enabled) 1f else 0.35f)
                                .focusProperties { canFocus = false }
                                .clickable(
                                    enabled = enabled,
                                    role = Role.Button,
                                    onClick = { onToolClick(tool) }
                                )
                        ) {
                            Column(
                                modifier = Modifier.padding(vertical = 10.dp, horizontal = 4.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                RichToolIcon(
                                    tool = tool,
                                    state = state,
                                    tint = if (active) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
                                    }
                                )
                                Text(
                                    text = tool.shortLabel,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                    repeat(4 - rowTools.size) {
                        Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
private fun HeadingSubPanel(
    currentLevel: Int,
    onSelect: (Int) -> Unit
) {
    Text(
        text = "段落与标题",
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(bottom = 10.dp)
    )
    val options = listOf(0 to "正文", 1 to "一级标题", 2 to "二级标题", 3 to "三级标题")
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        options.forEach { (level, label) ->
            val active = currentLevel == level
            OptionChipButton(
                label = label,
                active = active,
                modifier = Modifier.weight(1f),
                onClick = { onSelect(level) }
            )
        }
    }
}

@Composable
private fun AlignSubPanel(
    currentAlign: String,
    onSelect: (String) -> Unit
) {
    Text(
        text = "对齐方式",
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(bottom = 10.dp)
    )
    val options = listOf(
        Triple("left", "左对齐", Icons.Outlined.FormatAlignLeft),
        Triple("center", "居中", Icons.Outlined.FormatAlignCenter),
        Triple("right", "右对齐", Icons.Outlined.FormatAlignRight)
    )
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        options.forEach { (key, label, icon) ->
            val active = currentAlign == key
            OptionChipButton(
                label = label,
                icon = icon,
                active = active,
                modifier = Modifier.weight(1f),
                onClick = { onSelect(key) }
            )
        }
    }
}

@Composable
private fun OptionChipButton(
    label: String,
    active: Boolean,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerLow,
        border = if (active) null else BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)),
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .focusProperties { canFocus = false }
            .clickable(role = Role.Button, onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 9.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            val fg = if (active) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = fg,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(Modifier.width(5.dp))
            }
            Text(
                text = label,
                fontSize = 13.sp,
                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                color = fg,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun ColorSubPanel(
    title: String,
    options: List<RichColorOption>,
    currentValue: String?,
    isHighlight: Boolean,
    onSelect: (String?) -> Unit
) {
    Text(
        text = title,
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(bottom = 10.dp)
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        val normalizedCurrent = currentValue?.trim()?.lowercase()?.ifEmpty { null }
        options.forEach { option ->
            val optNormalized = option.cssValue?.trim()?.lowercase()
            val active = normalizedCurrent == optNormalized ||
                (normalizedCurrent != null && option.swatchColor != null &&
                    parseCssColorOrNull(normalizedCurrent) == option.swatchColor)

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .focusProperties { canFocus = false }
                    .clickable(role = Role.Button, onClick = { onSelect(option.cssValue) })
                    .padding(2.dp)
            ) {
                val dotBg = option.swatchColor ?: MaterialTheme.colorScheme.surfaceContainerLow
                val ringColor = if (active) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)
                }
                Box(
                    modifier = Modifier
                        .size(if (active) 34.dp else 32.dp)
                        .clip(CircleShape)
                        .background(dotBg)
                        .border(width = if (active) 2.5.dp else 1.5.dp, color = ringColor, shape = CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    if (!isHighlight) {
                        Text(
                            text = "A",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (option.swatchColor != null) Color.White else MaterialTheme.colorScheme.onSurface
                        )
                    } else if (option.swatchColor == null) {
                        Text(
                            text = "×",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
                Text(
                    text = option.name,
                    fontSize = 11.sp,
                    color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal
                )
            }
        }
    }
}

@Composable
private fun LinkSubPanel(
    initialHref: String,
    initialText: String,
    onApply: (url: String, text: String) -> Unit,
    onRemove: () -> Unit,
    onCancel: () -> Unit
) {
    var displayText by remember(initialHref, initialText) { mutableStateOf(initialText) }
    var urlText by remember(initialHref) { mutableStateOf(initialHref) }
    var showError by remember { mutableStateOf(false) }
    val urlFocusRequester = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current

    LaunchedEffect(Unit) {
        runCatching { urlFocusRequester.requestFocus() }
    }

    val submit = {
        val trimmed = urlText.trim()
        if (trimmed.isEmpty()) {
            showError = true
        } else {
            focusManager.clearFocus()
            onApply(trimmed, displayText.trim())
        }
    }

    Text(
        text = if (initialHref.isNotBlank()) "编辑超链接" else "插入超链接",
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(bottom = 8.dp)
    )

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value = displayText,
            onValueChange = { displayText = it },
            placeholder = { Text("显示文字（可选）", fontSize = 14.sp) },
            singleLine = true,
            shape = RoundedCornerShape(10.dp),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = urlText,
            onValueChange = {
                urlText = it
                if (showError) showError = false
            },
            placeholder = { Text("输入网址，例如 https://example.com", fontSize = 14.sp) },
            isError = showError,
            supportingText = if (showError) {
                { Text("请输入有效网址") }
            } else null,
            singleLine = true,
            shape = RoundedCornerShape(10.dp),
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Uri,
                imeAction = ImeAction.Done
            ),
            keyboardActions = KeyboardActions(onDone = { submit() }),
            modifier = Modifier
                .fillMaxWidth()
                .focusRequester(urlFocusRequester)
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (initialHref.isNotBlank()) {
                TextButton(
                    onClick = {
                        focusManager.clearFocus()
                        onRemove()
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("移除链接")
                }
            }
            Spacer(Modifier.weight(1f))
            FilledTonalButton(
                onClick = {
                    focusManager.clearFocus()
                    onCancel()
                },
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
            ) {
                Text("取消")
            }
            Button(
                onClick = submit,
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)
            ) {
                Text("确定")
            }
        }
    }
}

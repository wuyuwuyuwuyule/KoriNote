package org.yangdai.kori.presentation.component.note.markdown

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Announcement
import androidx.compose.material.icons.automirrored.outlined.FormatIndentDecrease
import androidx.compose.material.icons.automirrored.outlined.FormatIndentIncrease
import androidx.compose.material.icons.automirrored.outlined.FormatListBulleted
import androidx.compose.material.icons.automirrored.outlined.Label
import androidx.compose.material.icons.automirrored.outlined.Redo
import androidx.compose.material.icons.automirrored.outlined.TextSnippet
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material.icons.outlined.AccessTime
import androidx.compose.material.icons.outlined.AddChart
import androidx.compose.material.icons.outlined.BorderColor
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.Checklist
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.FormatBold
import androidx.compose.material.icons.outlined.FormatItalic
import androidx.compose.material.icons.outlined.FormatListNumbered
import androidx.compose.material.icons.outlined.FormatQuote
import androidx.compose.material.icons.outlined.FormatUnderlined
import androidx.compose.material.icons.outlined.Functions
import androidx.compose.material.icons.outlined.HorizontalRule
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material.icons.outlined.ReportGmailerrorred
import androidx.compose.material.icons.outlined.StrikethroughS
import androidx.compose.material.icons.outlined.TableChart
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material.icons.outlined.Title
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.backhandler.BackHandler
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kori.composeapp.generated.resources.Res
import kori.composeapp.generated.resources.library_music_24px
import kori.composeapp.generated.resources.video_library_24px
import org.jetbrains.compose.resources.painterResource
import org.yangdai.kori.presentation.component.note.Action
import org.yangdai.kori.presentation.component.note.addAfter
import org.yangdai.kori.presentation.component.note.alert
import org.yangdai.kori.presentation.component.note.bold
import org.yangdai.kori.presentation.component.note.bulletList
import org.yangdai.kori.presentation.component.note.clearHeader
import org.yangdai.kori.presentation.component.note.code
import org.yangdai.kori.presentation.component.note.codeBlock
import org.yangdai.kori.presentation.component.note.header
import org.yangdai.kori.presentation.component.note.highlight
import org.yangdai.kori.presentation.component.note.horizontalRule
import org.yangdai.kori.presentation.component.note.italic
import org.yangdai.kori.presentation.component.note.link
import org.yangdai.kori.presentation.component.note.math
import org.yangdai.kori.presentation.component.note.mermaidDiagram
import org.yangdai.kori.presentation.component.note.numberedList
import org.yangdai.kori.presentation.component.note.quote
import org.yangdai.kori.presentation.component.note.strikeThrough
import org.yangdai.kori.presentation.component.note.tab
import org.yangdai.kori.presentation.component.note.taskList
import org.yangdai.kori.presentation.component.note.unTab
import org.yangdai.kori.presentation.component.note.underline

private data class MarkdownAlertOption(
    val type: String,
    val label: String,
    val icon: ImageVector,
    val tint: Color
)

private val MARKDOWN_ALERT_OPTIONS = listOf(
    MarkdownAlertOption("NOTE", "笔记", Icons.Outlined.Info, Color(0xFF3B82F6)),
    MarkdownAlertOption("TIP", "提示", Icons.Outlined.Lightbulb, Color(0xFF22C55E)),
    MarkdownAlertOption("IMPORTANT", "重要", Icons.AutoMirrored.Outlined.Announcement, Color(0xFFA855F7)),
    MarkdownAlertOption("WARNING", "警告", Icons.Outlined.WarningAmber, Color(0xFFF59E0B)),
    MarkdownAlertOption("CAUTION", "注意", Icons.Outlined.ReportGmailerrorred, Color(0xFFEF4444))
)

@OptIn(ExperimentalFoundationApi::class, ExperimentalComposeUiApi::class)
@Composable
fun MarkdownToolbarDock(
    visible: Boolean,
    textFieldState: TextFieldState,
    config: MarkdownToolbarConfig,
    isTemplate: Boolean,
    hasTemplatesAction: Boolean,
    onRowAction: (Action) -> Unit,
    onOpenCustomizer: () -> Unit,
    modifier: Modifier = Modifier
) {
    var activePanel by remember { mutableStateOf<MarkdownToolbarPanel?>(null) }
    var displayedPanel by remember { mutableStateOf<MarkdownToolbarPanel?>(null) }
    if (activePanel != null) {
        displayedPanel = activePanel
    }

    LaunchedEffect(visible) {
        if (!visible) {
            activePanel = null
        }
    }

    BackHandler(enabled = visible && activePanel != null) {
        activePanel = null
    }

    val currentHeadingLevel by remember(textFieldState) {
        derivedStateOf {
            detectCurrentHeadingLevel(
                text = textFieldState.text,
                selectionStart = textFieldState.selection.min
            )
        }
    }

    val pinnedTools = remember(config, isTemplate, hasTemplatesAction) {
        config.visiblePinned(isTemplate, hasTemplatesAction)
    }
    val secondaryTools = remember(config, isTemplate, hasTemplatesAction) {
        config.visibleSecondary(isTemplate, hasTemplatesAction)
    }

    fun togglePanel(panel: MarkdownToolbarPanel) {
        activePanel = if (activePanel == panel) null else panel
    }

    fun handleToolClick(tool: MarkdownToolId, fromSecondary: Boolean) {
        when (tool) {
            MarkdownToolId.HEADING -> togglePanel(MarkdownToolbarPanel.HEADING)
            MarkdownToolId.ALERT -> togglePanel(MarkdownToolbarPanel.ALERT)
            MarkdownToolId.UNDO -> {
                textFieldState.undoState.undo()
                if (fromSecondary) activePanel = null
            }
            MarkdownToolId.REDO -> {
                textFieldState.undoState.redo()
                if (fromSecondary) activePanel = null
            }
            MarkdownToolId.BOLD -> {
                textFieldState.edit { bold() }
                if (fromSecondary) activePanel = null
            }
            MarkdownToolId.ITALIC -> {
                textFieldState.edit { italic() }
                if (fromSecondary) activePanel = null
            }
            MarkdownToolId.UNDERLINE -> {
                textFieldState.edit { underline() }
                if (fromSecondary) activePanel = null
            }
            MarkdownToolId.STRIKE -> {
                textFieldState.edit { strikeThrough() }
                if (fromSecondary) activePanel = null
            }
            MarkdownToolId.HIGHLIGHT -> {
                textFieldState.edit { highlight() }
                if (fromSecondary) activePanel = null
            }
            MarkdownToolId.TASK_LIST -> {
                textFieldState.edit { taskList() }
                if (fromSecondary) activePanel = null
            }
            MarkdownToolId.BULLET_LIST -> {
                textFieldState.edit { bulletList() }
                if (fromSecondary) activePanel = null
            }
            MarkdownToolId.ORDERED_LIST -> {
                textFieldState.edit { numberedList() }
                if (fromSecondary) activePanel = null
            }
            MarkdownToolId.INDENT -> {
                textFieldState.edit { tab() }
                if (fromSecondary) activePanel = null
            }
            MarkdownToolId.OUTDENT -> {
                textFieldState.edit { unTab() }
                if (fromSecondary) activePanel = null
            }
            MarkdownToolId.QUOTE -> {
                textFieldState.edit { quote() }
                if (fromSecondary) activePanel = null
            }
            MarkdownToolId.INLINE_CODE -> {
                textFieldState.edit { code() }
                if (fromSecondary) activePanel = null
            }
            MarkdownToolId.CODE_BLOCK -> {
                textFieldState.edit { codeBlock() }
                if (fromSecondary) activePanel = null
            }
            MarkdownToolId.LINK -> {
                textFieldState.edit { link() }
                if (fromSecondary) activePanel = null
            }
            MarkdownToolId.HORIZONTAL_RULE -> {
                textFieldState.edit { horizontalRule() }
                if (fromSecondary) activePanel = null
            }
            MarkdownToolId.TABLE -> {
                activePanel = null
                onRowAction(Action.Table)
            }
            MarkdownToolId.MATH -> {
                textFieldState.edit { math() }
                if (fromSecondary) activePanel = null
            }
            MarkdownToolId.MERMAID -> {
                textFieldState.edit { mermaidDiagram() }
                if (fromSecondary) activePanel = null
            }
            MarkdownToolId.IMAGE -> {
                activePanel = null
                onRowAction(Action.Images)
            }
            MarkdownToolId.VIDEO -> {
                activePanel = null
                onRowAction(Action.Video)
            }
            MarkdownToolId.AUDIO -> {
                activePanel = null
                onRowAction(Action.Audio)
            }
            MarkdownToolId.TEMPLATES -> {
                activePanel = null
                onRowAction(Action.Templates)
            }
            MarkdownToolId.DATE_PLACEHOLDER -> {
                textFieldState.edit { addAfter("{{date}}") }
                if (fromSecondary) activePanel = null
            }
            MarkdownToolId.TIME_PLACEHOLDER -> {
                textFieldState.edit { addAfter("{{time}}") }
                if (fromSecondary) activePanel = null
            }
        }
    }

    val dockEasing = CubicBezierEasing(0.22f, 1.0f, 0.36f, 1.0f)
    AnimatedVisibility(
        visible = visible,
        enter = slideInVertically(
            animationSpec = tween(durationMillis = 240, easing = dockEasing),
            initialOffsetY = { it }
        ) + fadeIn(animationSpec = tween(durationMillis = 180, easing = dockEasing)),
        exit = slideOutVertically(
            animationSpec = tween(durationMillis = 210, easing = dockEasing),
            targetOffsetY = { it }
        ) + fadeOut(animationSpec = tween(durationMillis = 150)),
        modifier = modifier
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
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
                    .navigationBarsPadding()
                    .windowInsetsPadding(
                        WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal)
                    )
            ) {
                HorizontalDivider(
                    thickness = 0.5.dp,
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
                )

                // 1. Expandable sub-panel (secondary grid / heading H1-H6 / GitHub alerts)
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
                            label = "markdownSubPanelContent"
                        ) { panel ->
                            MarkdownSubPanelContent(
                                panel = panel,
                                secondaryTools = secondaryTools,
                                currentHeadingLevel = currentHeadingLevel,
                                canUndo = textFieldState.undoState.canUndo,
                                canRedo = textFieldState.undoState.canRedo,
                                onToolClick = { handleToolClick(it, fromSecondary = true) },
                                onSelectHeading = { level ->
                                    textFieldState.edit {
                                        if (level == 0) clearHeader() else header(level)
                                    }
                                    activePanel = null
                                },
                                onSelectAlert = { alertType ->
                                    textFieldState.edit { alert(alertType) }
                                    activePanel = null
                                },
                                onOpenCustomizer = {
                                    activePanel = null
                                    onOpenCustomizer()
                                }
                            )
                        }
                    }
                }

                // 2. Main pinned toolbar strip
                MarkdownMainToolbarRow(
                    pinnedTools = pinnedTools,
                    currentHeadingLevel = currentHeadingLevel,
                    canUndo = textFieldState.undoState.canUndo,
                    canRedo = textFieldState.undoState.canRedo,
                    activePanel = activePanel,
                    onToolClick = { handleToolClick(it, fromSecondary = false) },
                    onMoreClick = { togglePanel(MarkdownToolbarPanel.SECONDARY) }
                )
            }
        }
    }
}

@Composable
private fun MarkdownMainToolbarRow(
    pinnedTools: List<MarkdownToolId>,
    currentHeadingLevel: Int,
    canUndo: Boolean,
    canRedo: Boolean,
    activePanel: MarkdownToolbarPanel?,
    onToolClick: (MarkdownToolId) -> Unit,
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
                val isActive = isMarkdownToolActive(tool, currentHeadingLevel, activePanel)
                val isEnabled = isMarkdownToolEnabled(tool, canUndo, canRedo)
                MarkdownToolButton(
                    tool = tool,
                    headingLevel = currentHeadingLevel,
                    active = isActive,
                    enabled = isEnabled,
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

        val isMoreActive = activePanel == MarkdownToolbarPanel.SECONDARY
        val moreBg by animateColorAsState(
            targetValue = if (isMoreActive) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.surfaceContainerHighest
            },
            animationSpec = tween(120),
            label = "mdMoreBtnBg"
        )
        val moreFg by animateColorAsState(
            targetValue = if (isMoreActive) {
                MaterialTheme.colorScheme.onPrimary
            } else {
                MaterialTheme.colorScheme.onSurface
            },
            animationSpec = tween(120),
            label = "mdMoreBtnFg"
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

private fun isMarkdownToolActive(
    tool: MarkdownToolId,
    currentHeadingLevel: Int,
    activePanel: MarkdownToolbarPanel?
): Boolean = when (tool) {
    MarkdownToolId.HEADING -> currentHeadingLevel > 0 || activePanel == MarkdownToolbarPanel.HEADING
    MarkdownToolId.ALERT -> activePanel == MarkdownToolbarPanel.ALERT
    else -> false
}

private fun isMarkdownToolEnabled(
    tool: MarkdownToolId,
    canUndo: Boolean,
    canRedo: Boolean
): Boolean = when (tool) {
    MarkdownToolId.UNDO -> canUndo
    MarkdownToolId.REDO -> canRedo
    else -> true
}

@Composable
private fun MarkdownToolButton(
    tool: MarkdownToolId,
    headingLevel: Int,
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
        label = "mdToolBg_${tool.id}"
    )
    val contentColor by animateColorAsState(
        targetValue = if (active) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.onSurface
        },
        animationSpec = tween(120),
        label = "mdToolFg_${tool.id}"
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
        MarkdownToolIcon(
            tool = tool,
            headingLevel = headingLevel,
            tint = contentColor
        )
    }
}

@Composable
fun MarkdownToolIcon(
    tool: MarkdownToolId,
    headingLevel: Int,
    tint: Color,
    modifier: Modifier = Modifier
) {
    when (tool) {
        MarkdownToolId.HEADING -> {
            if (headingLevel in 1..6) {
                Text(
                    text = "H$headingLevel",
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

        MarkdownToolId.VIDEO -> {
            Icon(
                painter = painterResource(Res.drawable.video_library_24px),
                contentDescription = tool.label,
                tint = tint,
                modifier = modifier.size(20.dp)
            )
        }

        MarkdownToolId.AUDIO -> {
            Icon(
                painter = painterResource(Res.drawable.library_music_24px),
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

private fun MarkdownToolId.defaultIconVector(): ImageVector = when (this) {
    MarkdownToolId.UNDO -> Icons.AutoMirrored.Outlined.Undo
    MarkdownToolId.REDO -> Icons.AutoMirrored.Outlined.Redo
    MarkdownToolId.HEADING -> Icons.Outlined.Title
    MarkdownToolId.BOLD -> Icons.Outlined.FormatBold
    MarkdownToolId.ITALIC -> Icons.Outlined.FormatItalic
    MarkdownToolId.UNDERLINE -> Icons.Outlined.FormatUnderlined
    MarkdownToolId.STRIKE -> Icons.Outlined.StrikethroughS
    MarkdownToolId.HIGHLIGHT -> Icons.Outlined.BorderColor
    MarkdownToolId.TASK_LIST -> Icons.Outlined.Checklist
    MarkdownToolId.BULLET_LIST -> Icons.AutoMirrored.Outlined.FormatListBulleted
    MarkdownToolId.ORDERED_LIST -> Icons.Outlined.FormatListNumbered
    MarkdownToolId.INDENT -> Icons.AutoMirrored.Outlined.FormatIndentIncrease
    MarkdownToolId.OUTDENT -> Icons.AutoMirrored.Outlined.FormatIndentDecrease
    MarkdownToolId.QUOTE -> Icons.Outlined.FormatQuote
    MarkdownToolId.INLINE_CODE -> Icons.Outlined.Code
    MarkdownToolId.CODE_BLOCK -> Icons.Outlined.Terminal
    MarkdownToolId.LINK -> Icons.Outlined.Link
    MarkdownToolId.HORIZONTAL_RULE -> Icons.Outlined.HorizontalRule
    MarkdownToolId.TABLE -> Icons.Outlined.TableChart
    MarkdownToolId.ALERT -> Icons.AutoMirrored.Outlined.Label
    MarkdownToolId.MATH -> Icons.Outlined.Functions
    MarkdownToolId.MERMAID -> Icons.Outlined.AddChart
    MarkdownToolId.IMAGE -> Icons.Outlined.Image
    MarkdownToolId.VIDEO -> Icons.Outlined.Image
    MarkdownToolId.AUDIO -> Icons.Outlined.Image
    MarkdownToolId.TEMPLATES -> Icons.AutoMirrored.Outlined.TextSnippet
    MarkdownToolId.DATE_PLACEHOLDER -> Icons.Outlined.CalendarToday
    MarkdownToolId.TIME_PLACEHOLDER -> Icons.Outlined.AccessTime
}

@Composable
private fun MarkdownSubPanelContent(
    panel: MarkdownToolbarPanel,
    secondaryTools: List<MarkdownToolId>,
    currentHeadingLevel: Int,
    canUndo: Boolean,
    canRedo: Boolean,
    onToolClick: (MarkdownToolId) -> Unit,
    onSelectHeading: (Int) -> Unit,
    onSelectAlert: (String) -> Unit,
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
                MarkdownToolbarPanel.SECONDARY -> MarkdownSecondarySubPanel(
                    secondaryTools = secondaryTools,
                    currentHeadingLevel = currentHeadingLevel,
                    canUndo = canUndo,
                    canRedo = canRedo,
                    onToolClick = onToolClick,
                    onOpenCustomizer = onOpenCustomizer
                )

                MarkdownToolbarPanel.HEADING -> MarkdownHeadingSubPanel(
                    currentLevel = currentHeadingLevel,
                    onSelect = onSelectHeading
                )

                MarkdownToolbarPanel.ALERT -> MarkdownAlertSubPanel(
                    onSelect = onSelectAlert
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
private fun MarkdownSecondarySubPanel(
    secondaryTools: List<MarkdownToolId>,
    currentHeadingLevel: Int,
    canUndo: Boolean,
    canRedo: Boolean,
    onToolClick: (MarkdownToolId) -> Unit,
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
                        val active = isMarkdownToolActive(
                            tool = tool,
                            currentHeadingLevel = currentHeadingLevel,
                            activePanel = MarkdownToolbarPanel.SECONDARY
                        )
                        val enabled = isMarkdownToolEnabled(tool, canUndo, canRedo)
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
                                MarkdownToolIcon(
                                    tool = tool,
                                    headingLevel = currentHeadingLevel,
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
private fun MarkdownHeadingSubPanel(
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
    val row1 = listOf(0 to "正文", 1 to "H1", 2 to "H2", 3 to "H3")
    val row2 = listOf(4 to "H4", 5 to "H5", 6 to "H6")
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            row1.forEach { (level, label) ->
                MarkdownOptionChip(
                    label = label,
                    active = currentLevel == level,
                    modifier = Modifier.weight(1f),
                    onClick = { onSelect(level) }
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            row2.forEach { (level, label) ->
                MarkdownOptionChip(
                    label = label,
                    active = currentLevel == level,
                    modifier = Modifier.weight(1f),
                    onClick = { onSelect(level) }
                )
            }
            Spacer(Modifier.weight(1f))
        }
    }
}

@Composable
private fun MarkdownAlertSubPanel(
    onSelect: (String) -> Unit
) {
    Text(
        text = "GitHub 提示块",
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(bottom = 10.dp)
    )
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        MARKDOWN_ALERT_OPTIONS.chunked(3).forEach { rowOptions ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                rowOptions.forEach { option ->
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(
                            0.5.dp,
                            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .focusProperties { canFocus = false }
                            .clickable(role = Role.Button, onClick = { onSelect(option.type) })
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 9.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = option.icon,
                                contentDescription = null,
                                tint = option.tint,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(5.dp))
                            Text(
                                text = option.label,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1
                            )
                        }
                    }
                }
                repeat(3 - rowOptions.size) {
                    Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun MarkdownOptionChip(
    label: String,
    active: Boolean,
    modifier: Modifier = Modifier,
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
        Box(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 9.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label,
                fontSize = 13.sp,
                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                color = if (active) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                maxLines = 1
            )
        }
    }
}

package org.yangdai.kori.presentation.component.note.richtext

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

enum class RichToolId(
    val id: String,
    val label: String,
    val shortLabel: String,
    val group: String
) {
    UNDO("undo", "撤销", "撤销", "基础排版"),
    REDO("redo", "重做", "重做", "基础排版"),
    HEADING("heading", "标题层级", "标题", "基础排版"),
    BOLD("bold", "加粗", "加粗", "基础排版"),
    ITALIC("italic", "斜体", "斜体", "基础排版"),
    UNDERLINE("underline", "下划线", "下划线", "基础排版"),
    STRIKE("strike", "删除线", "删除线", "基础排版"),
    TEXT_COLOR("textColor", "字体颜色", "字色", "颜色与段落"),
    HIGHLIGHT("highlight", "背景高亮", "高亮", "颜色与段落"),
    ALIGN("align", "对齐方式", "对齐", "颜色与段落"),
    BLOCKQUOTE("blockquote", "引用块", "引用", "颜色与段落"),
    HORIZONTAL_RULE("horizontalRule", "分割线", "分割线", "颜色与段落"),
    TASK_LIST("taskList", "待办清单", "待办", "列表与代码"),
    BULLET_LIST("bulletList", "无序列表", "无序", "列表与代码"),
    ORDERED_LIST("orderedList", "有序列表", "有序", "列表与代码"),
    CODE_BLOCK("codeBlock", "代码块", "代码", "列表与代码"),
    IMAGE("image", "插入图片", "图片", "图片与附件"),
    ATTACHMENT("attachment", "导入附件", "附件", "图片与附件"),
    TABLE("table", "插入表格", "表格", "图片与附件"),
    LINK("link", "超链接", "链接", "图片与附件");

    companion object {
        private val byId = entries.associateBy { it.id }
        fun fromId(id: String): RichToolId? = byId[id]
    }
}

@Immutable
data class RichToolbarConfig(
    val pinned: List<RichToolId>,
    val secondary: List<RichToolId>
) {
    fun toJson(): String = toolbarConfigJson.encodeToString(
        RichToolbarConfigDto(
            pinned = pinned.map { it.id },
            secondary = secondary.map { it.id }
        )
    )

    companion object {
        val DEFAULT = RichToolbarConfig(
            pinned = listOf(
                RichToolId.UNDO,
                RichToolId.REDO,
                RichToolId.HEADING,
                RichToolId.BOLD,
                RichToolId.ITALIC,
                RichToolId.UNDERLINE,
                RichToolId.TEXT_COLOR,
                RichToolId.HIGHLIGHT,
                RichToolId.TASK_LIST,
                RichToolId.BULLET_LIST,
                RichToolId.IMAGE
            ),
            secondary = listOf(
                RichToolId.STRIKE,
                RichToolId.ORDERED_LIST,
                RichToolId.ALIGN,
                RichToolId.BLOCKQUOTE,
                RichToolId.HORIZONTAL_RULE,
                RichToolId.CODE_BLOCK,
                RichToolId.ATTACHMENT,
                RichToolId.TABLE,
                RichToolId.LINK
            )
        )

        fun normalize(pinnedInput: List<RichToolId>, secondaryInput: List<RichToolId>): RichToolbarConfig {
            val seen = LinkedHashSet<RichToolId>()
            val pinned = ArrayList<RichToolId>()
            val secondary = ArrayList<RichToolId>()

            for (tool in pinnedInput) {
                if (seen.add(tool)) pinned.add(tool)
            }
            for (tool in secondaryInput) {
                if (seen.add(tool)) secondary.add(tool)
            }
            for (tool in DEFAULT.pinned) {
                if (seen.add(tool)) pinned.add(tool)
            }
            for (tool in DEFAULT.secondary) {
                if (seen.add(tool)) secondary.add(tool)
            }

            if (pinned.isEmpty() && secondary.isNotEmpty()) {
                pinned.add(secondary.removeAt(0))
            }

            return RichToolbarConfig(pinned = pinned, secondary = secondary)
        }

        fun parse(rawJson: String): RichToolbarConfig {
            if (rawJson.isBlank()) return DEFAULT
            return runCatching {
                val dto = toolbarConfigJson.decodeFromString<RichToolbarConfigDto>(rawJson)
                normalize(
                    pinnedInput = dto.pinned.mapNotNull { RichToolId.fromId(it) },
                    secondaryInput = dto.secondary.mapNotNull { RichToolId.fromId(it) }
                )
            }.getOrElse { DEFAULT }
        }
    }
}

@Serializable
private data class RichToolbarConfigDto(
    val pinned: List<String> = emptyList(),
    val secondary: List<String> = emptyList()
)

private val toolbarConfigJson = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
}

@Immutable
data class RichColorOption(
    val name: String,
    val cssValue: String?,
    val swatchColor: Color?
)

val RICH_TEXT_COLORS: List<RichColorOption> = listOf(
    RichColorOption("默认", null, null),
    RichColorOption("红色", "#ef4444", Color(0xFFEF4444)),
    RichColorOption("橙色", "#f97316", Color(0xFFF97316)),
    RichColorOption("琥珀", "#eab308", Color(0xFFEAB308)),
    RichColorOption("绿色", "#22c55e", Color(0xFF22C55E)),
    RichColorOption("青色", "#06b6d4", Color(0xFF06B6D4)),
    RichColorOption("蓝色", "#3b82f6", Color(0xFF3B82F6)),
    RichColorOption("紫色", "#a855f7", Color(0xFFA855F7)),
    RichColorOption("灰色", "#9ca3af", Color(0xFF9CA3AF))
)

val RICH_HIGHLIGHT_COLORS: List<RichColorOption> = listOf(
    RichColorOption("无高亮", null, null),
    RichColorOption("暖黄", "rgba(250, 204, 21, 0.34)", Color(0xFFFACC15)),
    RichColorOption("薄荷", "rgba(52, 211, 153, 0.30)", Color(0xFF34D399)),
    RichColorOption("天蓝", "rgba(56, 189, 248, 0.30)", Color(0xFF38BDF8)),
    RichColorOption("浅紫", "rgba(192, 132, 252, 0.30)", Color(0xFFC084FC)),
    RichColorOption("柔粉", "rgba(251, 113, 133, 0.30)", Color(0xFFFB7185)),
    RichColorOption("柔橙", "rgba(251, 146, 60, 0.30)", Color(0xFFFB923C)),
    RichColorOption("浅灰", "rgba(156, 163, 175, 0.28)", Color(0xFF9CA3AF))
)

fun parseCssColorOrNull(css: String?): Color? {
    val raw = css?.trim().orEmpty()
    if (raw.isEmpty()) return null
    if (raw.startsWith("#")) {
        val hex = raw.removePrefix("#")
        return when (hex.length) {
            6 -> hex.toLongOrNull(16)?.let { Color((0xFF000000L or it).toInt()) }
            8 -> hex.toLongOrNull(16)?.let { Color(it.toInt()) }
            3 -> {
                val r = hex[0].digitToIntOrNull(16) ?: return null
                val g = hex[1].digitToIntOrNull(16) ?: return null
                val b = hex[2].digitToIntOrNull(16) ?: return null
                Color(red = (r * 17) / 255f, green = (g * 17) / 255f, blue = (b * 17) / 255f)
            }
            else -> null
        }
    }
    if (raw.startsWith("rgb")) {
        val inner = raw.substringAfter("(", "").substringBefore(")", "")
        val parts = inner.split(",").map { it.trim() }
        if (parts.size >= 3) {
            val r = parts[0].toFloatOrNull()?.coerceIn(0f, 255f) ?: return null
            val g = parts[1].toFloatOrNull()?.coerceIn(0f, 255f) ?: return null
            val b = parts[2].toFloatOrNull()?.coerceIn(0f, 255f) ?: return null
            return Color(red = r / 255f, green = g / 255f, blue = b / 255f)
        }
    }
    return null
}

@Immutable
@Serializable
data class SelectedImageState(
    val url: String = "",
    val scale: Int = 100
)

@Immutable
@Serializable
data class SelectedAttachmentState(
    val src: String = "",
    val name: String = "",
    val size: Long = 0L,
    val mime: String = ""
)

@Immutable
@Serializable
data class RichEditorToolbarState(
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
    val headingLevel: Int = 0,
    val bold: Boolean = false,
    val italic: Boolean = false,
    val underline: Boolean = false,
    val strike: Boolean = false,
    val textColor: String? = null,
    val highlightColor: String? = null,
    val textAlign: String = "left",
    val blockquote: Boolean = false,
    val taskList: Boolean = false,
    val bulletList: Boolean = false,
    val orderedList: Boolean = false,
    val codeBlock: Boolean = false,
    val inTable: Boolean = false,
    val inLink: Boolean = false,
    val linkHref: String = "",
    val selectedText: String = "",
    val selectedImage: SelectedImageState? = null,
    val selectedAttachment: SelectedAttachmentState? = null,
    val isHrSelected: Boolean = false
) {
    fun isToolActive(tool: RichToolId, activePanel: RichToolbarPanel?): Boolean = when (tool) {
        RichToolId.HEADING -> headingLevel > 0 || activePanel == RichToolbarPanel.HEADING
        RichToolId.BOLD -> bold
        RichToolId.ITALIC -> italic
        RichToolId.UNDERLINE -> underline
        RichToolId.STRIKE -> strike
        RichToolId.TEXT_COLOR -> !textColor.isNullOrBlank() || activePanel == RichToolbarPanel.TEXT_COLOR
        RichToolId.HIGHLIGHT -> !highlightColor.isNullOrBlank() || activePanel == RichToolbarPanel.HIGHLIGHT
        RichToolId.ALIGN -> textAlign == "center" || textAlign == "right" || activePanel == RichToolbarPanel.ALIGN
        RichToolId.BLOCKQUOTE -> blockquote
        RichToolId.TASK_LIST -> taskList
        RichToolId.BULLET_LIST -> bulletList
        RichToolId.ORDERED_LIST -> orderedList
        RichToolId.CODE_BLOCK -> codeBlock
        RichToolId.TABLE -> inTable
        RichToolId.LINK -> inLink || activePanel == RichToolbarPanel.LINK
        else -> false
    }

    fun isToolDisabled(tool: RichToolId, readOnly: Boolean): Boolean {
        if (readOnly) return true
        return when (tool) {
            RichToolId.UNDO -> !canUndo
            RichToolId.REDO -> !canRedo
            else -> false
        }
    }

    val hasContextSelection: Boolean
        get() = selectedImage != null || selectedAttachment != null || isHrSelected
}

enum class RichToolbarPanel {
    SECONDARY,
    HEADING,
    TEXT_COLOR,
    HIGHLIGHT,
    ALIGN,
    LINK
}

@Immutable
@Serializable
data class OutlineHeadingItem(
    val index: Int = 0,
    val level: Int = 1,
    val text: String = "",
    val scrollRatio: Float = 0f
)

@Immutable
@Serializable
data class RichEditorScrollMetrics(
    val scrollTop: Float = 0f,
    val maxScroll: Float = 0f,
    val viewportHeight: Float = 0f,
    val scrollHeight: Float = 0f,
    val activeHeadingIndex: Int = -1
)

sealed interface RichEditorCommand {
    data class ExecTool(val tool: RichToolId) : RichEditorCommand
    data class SetHeading(val level: Int) : RichEditorCommand
    data class SetTextColor(val cssColor: String?) : RichEditorCommand
    data class SetHighlightColor(val cssColor: String?) : RichEditorCommand
    data class SetAlign(val align: String) : RichEditorCommand
    data class ApplyLink(val url: String, val text: String) : RichEditorCommand
    data object UnsetLink : RichEditorCommand
    data class SetImageScale(val scale: Int) : RichEditorCommand
    data object DeleteSelection : RichEditorCommand
    data class TableAction(val action: String) : RichEditorCommand
    data object PickImage : RichEditorCommand
    data object PickAttachment : RichEditorCommand
    data class OpenImageViewer(val url: String) : RichEditorCommand
    data class OpenLink(val url: String) : RichEditorCommand
    data class OpenAttachment(val src: String, val name: String, val mime: String) : RichEditorCommand
    data class SaveAttachmentAs(val src: String, val name: String, val mime: String) : RichEditorCommand
    data object FocusEditor : RichEditorCommand
    data object BlurEditor : RichEditorCommand
    data object ScrollToTop : RichEditorCommand
    data class ScrollToHeading(val index: Int) : RichEditorCommand
    data class ScrollToFraction(val fraction: Float) : RichEditorCommand
    data object PrintPdf : RichEditorCommand
}

@Stable
class RichTextEditorController {
    var toolbarState by mutableStateOf(RichEditorToolbarState())
        internal set

    var isEditing by mutableStateOf(false)
        internal set

    var activePanel by mutableStateOf<RichToolbarPanel?>(null)

    var bottomBarOcclusionPx by mutableIntStateOf(0)

    var outlineHeadings by mutableStateOf<List<OutlineHeadingItem>>(emptyList())
        internal set

    var scrollMetrics by mutableStateOf(RichEditorScrollMetrics())
        internal set

    internal var commandHandler: ((RichEditorCommand) -> Unit)? = null

    fun dispatch(command: RichEditorCommand) {
        commandHandler?.invoke(command)
    }

    fun togglePanel(panel: RichToolbarPanel) {
        activePanel = if (activePanel == panel) null else panel
    }

    fun closePanel() {
        activePanel = null
    }

    fun resetSessionState() {
        toolbarState = RichEditorToolbarState()
        isEditing = false
        activePanel = null
        outlineHeadings = emptyList()
        scrollMetrics = RichEditorScrollMetrics()
    }

    internal fun updateStateFromJson(json: String) {
        runCatching {
            toolbarState = toolbarConfigJson.decodeFromString<RichEditorToolbarState>(json)
        }
    }

    internal fun updateOutlineFromJson(json: String) {
        runCatching {
            outlineHeadings = toolbarConfigJson.decodeFromString<List<OutlineHeadingItem>>(json)
        }
    }

    internal fun updateScrollMetricsFromJson(json: String) {
        runCatching {
            scrollMetrics = toolbarConfigJson.decodeFromString<RichEditorScrollMetrics>(json)
        }
    }

    internal fun onContentTapped() {
        if (activePanel != null && activePanel != RichToolbarPanel.LINK) {
            activePanel = null
        }
    }
}

@Composable
fun rememberRichTextEditorController(): RichTextEditorController =
    remember { RichTextEditorController() }

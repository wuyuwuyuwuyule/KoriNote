package org.yangdai.kori.presentation.component.note.markdown

import androidx.compose.runtime.Immutable
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

enum class MarkdownToolId(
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
    HIGHLIGHT("highlight", "文本高亮", "高亮", "基础排版"),
    TASK_LIST("taskList", "待办清单", "待办", "列表与缩进"),
    BULLET_LIST("bulletList", "无序列表", "无序", "列表与缩进"),
    ORDERED_LIST("orderedList", "有序列表", "有序", "列表与缩进"),
    INDENT("indent", "增加缩进", "缩进", "列表与缩进"),
    OUTDENT("outdent", "减少缩进", "反缩进", "列表与缩进"),
    QUOTE("quote", "引用块", "引用", "语法与块元素"),
    INLINE_CODE("inlineCode", "行内代码", "代码", "语法与块元素"),
    CODE_BLOCK("codeBlock", "代码块", "代码块", "语法与块元素"),
    LINK("link", "超链接", "链接", "语法与块元素"),
    HORIZONTAL_RULE("horizontalRule", "分割线", "分割线", "语法与块元素"),
    TABLE("table", "插入表格", "表格", "语法与块元素"),
    ALERT("alert", "提示块", "提示块", "语法与块元素"),
    MATH("math", "数学公式", "公式", "语法与块元素"),
    MERMAID("mermaid", "Mermaid 图表", "图表", "语法与块元素"),
    IMAGE("image", "插入图片", "图片", "媒体与扩展"),
    VIDEO("video", "插入视频", "视频", "媒体与扩展"),
    AUDIO("audio", "插入音频", "音频", "媒体与扩展"),
    TEMPLATES("templates", "插入模板", "模板", "媒体与扩展"),
    DATE_PLACEHOLDER("datePlaceholder", "日期占位符", "日期", "媒体与扩展"),
    TIME_PLACEHOLDER("timePlaceholder", "时间占位符", "时间", "媒体与扩展");

    fun isAvailable(isTemplate: Boolean, hasTemplatesAction: Boolean): Boolean = when (this) {
        IMAGE, VIDEO, AUDIO -> !isTemplate
        TEMPLATES -> !isTemplate && hasTemplatesAction
        DATE_PLACEHOLDER, TIME_PLACEHOLDER -> isTemplate
        else -> true
    }

    companion object {
        private val byId = entries.associateBy { it.id }
        fun fromId(id: String): MarkdownToolId? = byId[id]
    }
}

enum class MarkdownToolbarPanel {
    SECONDARY,
    HEADING,
    ALERT
}

@Immutable
data class MarkdownToolbarConfig(
    val pinned: List<MarkdownToolId>,
    val secondary: List<MarkdownToolId>
) {
    fun visiblePinned(isTemplate: Boolean, hasTemplatesAction: Boolean): List<MarkdownToolId> =
        pinned.filter { it.isAvailable(isTemplate, hasTemplatesAction) }

    fun visibleSecondary(isTemplate: Boolean, hasTemplatesAction: Boolean): List<MarkdownToolId> =
        secondary.filter { it.isAvailable(isTemplate, hasTemplatesAction) }

    fun reorderPinnedVisible(newVisibleOrder: List<MarkdownToolId>): MarkdownToolbarConfig {
        val visibleSet = newVisibleOrder.toSet()
        val iterator = newVisibleOrder.iterator()
        val rebuilt = pinned.map { existing ->
            if (existing in visibleSet && iterator.hasNext()) iterator.next() else existing
        }
        return copy(pinned = rebuilt)
    }

    fun reorderSecondaryVisible(newVisibleOrder: List<MarkdownToolId>): MarkdownToolbarConfig {
        val visibleSet = newVisibleOrder.toSet()
        val iterator = newVisibleOrder.iterator()
        val rebuilt = secondary.map { existing ->
            if (existing in visibleSet && iterator.hasNext()) iterator.next() else existing
        }
        return copy(secondary = rebuilt)
    }

    fun moveToSecondary(tool: MarkdownToolId): MarkdownToolbarConfig {
        if (tool !in pinned) return this
        return MarkdownToolbarConfig(
            pinned = pinned.filterNot { it == tool },
            secondary = listOf(tool) + secondary.filterNot { it == tool }
        )
    }

    fun moveToPinned(tool: MarkdownToolId): MarkdownToolbarConfig {
        if (tool !in secondary) return this
        return MarkdownToolbarConfig(
            pinned = pinned.filterNot { it == tool } + tool,
            secondary = secondary.filterNot { it == tool }
        )
    }

    fun toJson(): String = markdownToolbarJson.encodeToString(
        MarkdownToolbarConfigDto(
            pinned = pinned.map { it.id },
            secondary = secondary.map { it.id }
        )
    )

    companion object {
        val DEFAULT = MarkdownToolbarConfig(
            pinned = listOf(
                MarkdownToolId.UNDO,
                MarkdownToolId.REDO,
                MarkdownToolId.HEADING,
                MarkdownToolId.BOLD,
                MarkdownToolId.ITALIC,
                MarkdownToolId.STRIKE,
                MarkdownToolId.TASK_LIST,
                MarkdownToolId.BULLET_LIST,
                MarkdownToolId.INLINE_CODE,
                MarkdownToolId.LINK,
                MarkdownToolId.IMAGE
            ),
            secondary = listOf(
                MarkdownToolId.UNDERLINE,
                MarkdownToolId.HIGHLIGHT,
                MarkdownToolId.ORDERED_LIST,
                MarkdownToolId.QUOTE,
                MarkdownToolId.CODE_BLOCK,
                MarkdownToolId.TABLE,
                MarkdownToolId.HORIZONTAL_RULE,
                MarkdownToolId.INDENT,
                MarkdownToolId.OUTDENT,
                MarkdownToolId.ALERT,
                MarkdownToolId.MATH,
                MarkdownToolId.MERMAID,
                MarkdownToolId.VIDEO,
                MarkdownToolId.AUDIO,
                MarkdownToolId.TEMPLATES,
                MarkdownToolId.DATE_PLACEHOLDER,
                MarkdownToolId.TIME_PLACEHOLDER
            )
        )

        fun normalize(
            pinnedInput: List<MarkdownToolId>,
            secondaryInput: List<MarkdownToolId>
        ): MarkdownToolbarConfig {
            val seen = LinkedHashSet<MarkdownToolId>()
            val pinned = ArrayList<MarkdownToolId>()
            val secondary = ArrayList<MarkdownToolId>()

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
            for (tool in MarkdownToolId.entries) {
                if (seen.add(tool)) secondary.add(tool)
            }

            if (pinned.isEmpty() && secondary.isNotEmpty()) {
                pinned.add(secondary.removeAt(0))
            }

            return MarkdownToolbarConfig(pinned = pinned, secondary = secondary)
        }

        fun parse(rawJson: String): MarkdownToolbarConfig {
            if (rawJson.isBlank()) return DEFAULT
            return runCatching {
                val dto = markdownToolbarJson.decodeFromString<MarkdownToolbarConfigDto>(rawJson)
                normalize(
                    pinnedInput = dto.pinned.mapNotNull { MarkdownToolId.fromId(it) },
                    secondaryInput = dto.secondary.mapNotNull { MarkdownToolId.fromId(it) }
                )
            }.getOrElse { DEFAULT }
        }
    }
}

@Serializable
private data class MarkdownToolbarConfigDto(
    val pinned: List<String> = emptyList(),
    val secondary: List<String> = emptyList()
)

private val markdownToolbarJson = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
}

/**
 * Detects the ATX heading level (`1..6`) of the line containing [selectionStart],
 * or `0` if the line is regular body text.
 */
fun detectCurrentHeadingLevel(text: CharSequence, selectionStart: Int): Int {
    if (text.isEmpty()) return 0
    val safeCursor = selectionStart.coerceIn(0, text.length)
    var lineStart = safeCursor
    while (lineStart > 0 && text[lineStart - 1] != '\n') {
        lineStart--
    }
    var hashes = 0
    var index = lineStart
    while (index < text.length && text[index] == '#' && hashes <= 6) {
        hashes++
        index++
    }
    return if (hashes in 1..6 && index < text.length && text[index] == ' ') {
        hashes
    } else {
        0
    }
}

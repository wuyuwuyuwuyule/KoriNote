package org.yangdai.kori

import androidx.compose.ui.graphics.Color
import org.yangdai.kori.data.local.entity.NoteType
import org.yangdai.kori.data.local.entity.extractSearchPlainText
import org.yangdai.kori.data.local.search.escapeFts5Phrase
import org.yangdai.kori.data.local.search.escapeSqlLike
import org.yangdai.kori.data.local.search.normalizeSnippetForCard
import org.yangdai.kori.data.local.search.shouldUseSearchSnippet
import org.yangdai.kori.data.local.search.tokenizeSearchQuery
import org.yangdai.kori.presentation.component.main.card.buildHighlightedAnnotatedString
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class NoteSearchQueryBuilderTest {

    @Test
    fun tokenizeSearchQuerySplitsSpacesDedupesAndCaps() {
        assertEquals(emptyList(), tokenizeSearchQuery("   \u3000  "))
        assertEquals(listOf("会议", "周报"), tokenizeSearchQuery("  会议\u3000 周报  会议 "))
        assertEquals(listOf("Kotlin", "FTS5"), tokenizeSearchQuery("Kotlin kotlin FTS5"))
        assertEquals(8, tokenizeSearchQuery("a b c d e f g h i j").size)
    }

    @Test
    fun escapeFts5AndLikeHandleSpecialCharacters() {
        assertEquals("\"foo\"\"bar\"", escapeFts5Phrase("foo\"bar"))
        assertEquals("\"AND OR NOT\"", escapeFts5Phrase("AND OR NOT"))
        assertEquals("50\\%\\_a\\\\b", escapeSqlLike("50%_a\\b"))
    }

    @Test
    fun extractSearchPlainTextStripsHtmlBase64AndDrawingJson() {
        val fakeBase64 = "A".repeat(256)
        val html = """
            <div style="color:red"><p>第一段<strong>核心内容</strong></p>
            <img src="data:image/png;base64,$fakeBase64" />
            <p>第二段 &amp; 结束</p></div>
        """.trimIndent()
        val extracted = extractSearchPlainText(html, NoteType.RICH_TEXT)
        assertTrue(extracted.contains("第一段核心内容"))
        assertTrue(extracted.contains("第二段 & 结束"))
        assertFalse(extracted.contains("div"))
        assertFalse(extracted.contains("style"))
        assertFalse(extracted.contains("base64"))
        assertFalse(extracted.contains(fakeBase64))

        assertEquals("", extractSearchPlainText("""{"strokes":[{"x":1,"y":2}]}""", NoteType.Drawing))

        val mdWithDataUrl = "Hello ![](data:image/jpeg;base64,$fakeBase64) World"
        val mdExtracted = extractSearchPlainText(mdWithDataUrl, NoteType.MARKDOWN)
        assertTrue(mdExtracted.contains("Hello"))
        assertTrue(mdExtracted.contains("World"))
        assertFalse(mdExtracted.contains(fakeBase64))
    }

    @Test
    fun shouldUseSearchSnippetOnlyWhenBodyTermNotInCardHead() {
        assertFalse(shouldUseSearchSnippet("2026周报", "普通预览内容", listOf("周报")))
        assertFalse(shouldUseSearchSnippet("工作记录", "今天完成了周报汇总", listOf("工作", "周报")))
        assertTrue(shouldUseSearchSnippet("工作记录", "今天完成了常规同步", listOf("工作", "预算")))
        assertTrue(shouldUseSearchSnippet("无标题", "前面几行只是背景介绍", listOf("关键结论")))
    }

    @Test
    fun normalizeSnippetCollapsesWhitespace() {
        assertNull(normalizeSnippetForCard(null))
        assertNull(normalizeSnippetForCard("   \n\t  "))
        assertEquals("…第一行 第二行 第三行…", normalizeSnippetForCard("  …第一行\n\n  第二行\t第三行… "))
    }

    @Test
    fun multiTermHighlightMergesOverlappingSpans() {
        val highlight = Color.Yellow
        val annotated = buildHighlightedAnnotatedString(
            text = "KoriNote 项目组周报汇总",
            keyword = "项目 项目组 周报",
            highlightColor = highlight
        )
        assertEquals("KoriNote 项目组周报汇总", annotated.text)
        assertEquals(1, annotated.spanStyles.size)
        val span = annotated.spanStyles.single()
        assertEquals("项目组周报", annotated.text.substring(span.start, span.end))
    }
}

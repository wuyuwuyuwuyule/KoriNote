package org.yangdai.kori

import org.yangdai.kori.presentation.component.note.markdown.MarkdownToolId
import org.yangdai.kori.presentation.component.note.markdown.MarkdownToolbarConfig
import org.yangdai.kori.presentation.component.note.markdown.detectCurrentHeadingLevel
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class MarkdownToolbarConfigTest {

    @Test
    fun defaultConfigContainsEveryToolExactlyOnce() {
        val defaultConfig = MarkdownToolbarConfig.DEFAULT
        val combined = defaultConfig.pinned + defaultConfig.secondary
        assertEquals(MarkdownToolId.entries.size, combined.size)
        assertEquals(MarkdownToolId.entries.toSet(), combined.toSet())
        assertTrue(defaultConfig.pinned.isNotEmpty())
    }

    @Test
    fun roundTripJsonPreservesOrderAndSections() {
        val custom = MarkdownToolbarConfig.DEFAULT
            .moveToSecondary(MarkdownToolId.ITALIC)
            .moveToPinned(MarkdownToolId.CODE_BLOCK)

        val serialized = custom.toJson()
        val parsed = MarkdownToolbarConfig.parse(serialized)
        assertEquals(custom, parsed)
    }

    @Test
    fun parseHandlesBlankCorruptedAndPartialConfigs() {
        assertEquals(MarkdownToolbarConfig.DEFAULT, MarkdownToolbarConfig.parse(""))
        assertEquals(MarkdownToolbarConfig.DEFAULT, MarkdownToolbarConfig.parse("{not valid json"))

        // Partial config with duplicates and unknown IDs should normalize cleanly and fill missing tools
        val partialJson = """{"pinned":["bold","bold","unknown"],"secondary":["italic","bold"]}"""
        val parsed = MarkdownToolbarConfig.parse(partialJson)
        val combined = parsed.pinned + parsed.secondary

        assertEquals(MarkdownToolId.entries.size, combined.size)
        assertEquals(MarkdownToolId.entries.toSet(), combined.toSet())
        assertEquals(MarkdownToolId.BOLD, parsed.pinned.first())
        assertTrue(MarkdownToolId.ITALIC in parsed.secondary)
        assertFalse(MarkdownToolId.BOLD in parsed.secondary)
    }

    @Test
    fun normalizeGuaranteesAtLeastOnePinnedTool() {
        val normalized = MarkdownToolbarConfig.normalize(
            pinnedInput = emptyList(),
            secondaryInput = MarkdownToolId.entries
        )
        assertTrue(normalized.pinned.isNotEmpty())
        assertEquals(MarkdownToolId.entries.size, (normalized.pinned + normalized.secondary).size)
    }

    @Test
    fun contextFilteringHidesUnavailableToolsWhileReorderingPreservesHiddenOnes() {
        val config = MarkdownToolbarConfig.DEFAULT

        val notePinned = config.visiblePinned(isTemplate = false, hasTemplatesAction = false)
        val noteSecondary = config.visibleSecondary(isTemplate = false, hasTemplatesAction = false)
        assertTrue(MarkdownToolId.IMAGE in notePinned)
        assertFalse(MarkdownToolId.TEMPLATES in noteSecondary)
        assertFalse(MarkdownToolId.DATE_PLACEHOLDER in noteSecondary)

        val templatePinned = config.visiblePinned(isTemplate = true, hasTemplatesAction = false)
        val templateSecondary = config.visibleSecondary(isTemplate = true, hasTemplatesAction = false)
        assertFalse(MarkdownToolId.IMAGE in templatePinned)
        assertTrue(MarkdownToolId.DATE_PLACEHOLDER in templateSecondary)
        assertTrue(MarkdownToolId.TIME_PLACEHOLDER in templateSecondary)

        val fileSecondary = config.visibleSecondary(isTemplate = false, hasTemplatesAction = true)
        assertTrue(MarkdownToolId.TEMPLATES in fileSecondary)

        // Reorder visible secondary tools in Note mode (where DATE_PLACEHOLDER/TIME_PLACEHOLDER are hidden)
        val reversedNoteSecondary = noteSecondary.reversed()
        val reordered = config.reorderSecondaryVisible(reversedNoteSecondary)
        assertEquals(reversedNoteSecondary, reordered.visibleSecondary(isTemplate = false, hasTemplatesAction = false))
        // Hidden template tools must still be preserved in the full config
        assertTrue(MarkdownToolId.DATE_PLACEHOLDER in reordered.secondary)
        assertTrue(MarkdownToolId.TIME_PLACEHOLDER in reordered.secondary)
        assertTrue(MarkdownToolId.TEMPLATES in reordered.secondary)
    }

    @Test
    fun detectCurrentHeadingLevelRecognizesValidAtxHeadings() {
        val doc = """
            # Title 1
            ## Title 2
            ###### Title 6
            ####### Not a heading
            #NoSpace
            Plain line
        """.trimIndent()

        assertEquals(1, detectCurrentHeadingLevel(doc, 0))
        assertEquals(1, detectCurrentHeadingLevel(doc, 5))

        val line2Start = doc.indexOf("## Title 2")
        assertEquals(2, detectCurrentHeadingLevel(doc, line2Start))
        assertEquals(2, detectCurrentHeadingLevel(doc, line2Start + 7))

        val line3Start = doc.indexOf("###### Title 6")
        assertEquals(6, detectCurrentHeadingLevel(doc, line3Start + 3))

        val line4Start = doc.indexOf("####### Not a heading")
        assertEquals(0, detectCurrentHeadingLevel(doc, line4Start + 5))

        val line5Start = doc.indexOf("#NoSpace")
        assertEquals(0, detectCurrentHeadingLevel(doc, line5Start + 2))

        val line6Start = doc.indexOf("Plain line")
        assertEquals(0, detectCurrentHeadingLevel(doc, line6Start + 4))
    }
}

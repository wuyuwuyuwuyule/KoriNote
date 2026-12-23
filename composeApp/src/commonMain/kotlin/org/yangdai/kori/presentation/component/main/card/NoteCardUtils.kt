package org.yangdai.kori.presentation.component.main.card

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.minus
import kotlinx.datetime.toLocalDateTime
import org.yangdai.kori.data.local.entity.NOTE_SUMMARY_VERSION
import org.yangdai.kori.data.local.entity.NoteEntity
import org.yangdai.kori.data.local.entity.NoteSummary
import org.yangdai.kori.data.local.entity.NoteType
import org.yangdai.kori.data.local.entity.computeNoteSummary
import org.yangdai.kori.data.local.search.tokenizeSearchQuery
import org.yangdai.kori.presentation.component.note.richtext.extractFirstImageUrl
import org.yangdai.kori.presentation.component.note.richtext.htmlToCardPreviewText
import kotlin.time.Clock
import kotlin.time.Instant

private val MARKDOWN_IMAGE_REGEX = Regex("""!\[[^\]]*]\(([^)\s]+)(?:\s+["'][^"']*["'])?\)""")

/**
 * Immutable, pre-computed display model for a note card on the home / search / trash list.
 * All HTML stripping, image URL extraction, and relative timestamp formatting happen once
 * off the main thread so LazyVerticalStaggeredGrid scrolling performs zero regex/parsing work.
 */
@Immutable
data class NoteCardUiModel(
    val id: String,
    val noteType: NoteType,
    val isPinned: Boolean,
    val folderId: String?,
    val createdAt: String,
    val updatedAt: String,
    val resolvedTitle: String,
    val resolvedPreview: String,
    val rawFormattedLines: String,
    val firstImageUrl: String?,
    val hasImage: Boolean,
    val createdTimeLabel: String,
    val updatedTimeLabel: String,
    val createdYearMonthLabel: String = "",
    val updatedYearMonthLabel: String = "",
    val searchSnippet: String? = null
)

/**
 * Extracts the first image URL from a note's content (HTML `<img>` or Markdown `![]()`).
 */
fun extractFirstNoteImageUrl(note: NoteEntity): String? {
    return when (note.noteType) {
        NoteType.RICH_TEXT -> extractFirstImageUrl(note.content)
        NoteType.MARKDOWN -> {
            MARKDOWN_IMAGE_REGEX.find(note.content)?.groupValues?.getOrNull(1)?.takeIf { it.isNotBlank() }
                ?: extractFirstImageUrl(note.content)
        }
        else -> null
    }
}

/**
 * Extracts clean plain-text lines for card preview (HTML stripped for rich text).
 */
fun extractCardPlainLines(note: NoteEntity): List<String> {
    val rawPlain = when (note.noteType) {
        NoteType.RICH_TEXT -> htmlToCardPreviewText(note.content)
        NoteType.Drawing -> ""
        else -> note.content
    }
    if (rawPlain.isBlank()) return emptyList()
    return rawPlain
        .lineSequence()
        .map { it.trim() }
        .filter { it.isNotEmpty() }
        .take(6)
        .toList()
}

/**
 * Computes the display title and preview text for a note card.
 * If the explicit title is blank, promotes the first non-blank line of content to the title.
 */
fun resolveCardTitleAndPreview(note: NoteEntity): Pair<String, String> {
    val explicitTitle = note.title.trim()
    val plainLines = extractCardPlainLines(note)
    if (explicitTitle.isNotEmpty()) {
        val preview = plainLines.take(3).joinToString(" ")
        return explicitTitle to preview
    }
    if (plainLines.isNotEmpty()) {
        val derivedTitle = plainLines.first()
        val preview = plainLines.drop(1).take(3).joinToString(" ")
        return derivedTitle to preview
    }
    return "" to ""
}

/**
 * Converts a pre-summarized [NoteSummary] to a [NoteCardUiModel] with zero regex or HTML parsing.
 */
fun NoteSummary.toCardUiModel(
    tz: TimeZone = TimeZone.currentSystemDefault(),
    today: LocalDate = Clock.System.now().toLocalDateTime(tz).date
): NoteCardUiModel {
    val hasSummary = summaryVersion >= NOTE_SUMMARY_VERSION
    val resolvedTitle = if (hasSummary) previewTitle else title.trim()
    val resolvedPreview = if (hasSummary) previewText else ""
    val rawFormattedLines = if (hasSummary) formattedPreview else ""
    val imageUrl = if (hasSummary) firstImageUrl else null

    val createdInstant = parseInstantOrNull(createdAt)
    val updatedInstant = parseInstantOrNull(updatedAt)
    val createdTimeLabel = createdInstant
        ?.let { formatRelativeInstant(it, tz, today) }
        .orEmpty()
    val updatedTimeLabel = updatedInstant
        ?.let { formatRelativeInstant(it, tz, today) }
        .orEmpty()
    val createdYearMonthLabel = createdInstant
        ?.let { formatYearMonthLabel(it, tz) }
        .orEmpty()
    val updatedYearMonthLabel = updatedInstant
        ?.let { formatYearMonthLabel(it, tz) }
        .orEmpty()

    return NoteCardUiModel(
        id = id,
        noteType = noteType,
        isPinned = isPinned,
        folderId = folderId,
        createdAt = createdAt,
        updatedAt = updatedAt,
        resolvedTitle = resolvedTitle,
        resolvedPreview = resolvedPreview,
        rawFormattedLines = rawFormattedLines,
        firstImageUrl = imageUrl,
        hasImage = imageUrl != null,
        createdTimeLabel = createdTimeLabel,
        updatedTimeLabel = updatedTimeLabel,
        createdYearMonthLabel = createdYearMonthLabel,
        updatedYearMonthLabel = updatedYearMonthLabel
    )
}

/**
 * Converts a [NoteEntity] to a pre-computed [NoteCardUiModel].
 */
fun NoteEntity.toCardUiModel(
    tz: TimeZone = TimeZone.currentSystemDefault(),
    today: LocalDate = Clock.System.now().toLocalDateTime(tz).date
): NoteCardUiModel {
    val computed = if (summaryVersion >= NOTE_SUMMARY_VERSION) {
        null
    } else {
        computeNoteSummary(title = title, content = content, noteType = noteType)
    }
    val resolvedTitle = computed?.previewTitle ?: previewTitle
    val resolvedPreview = computed?.previewText ?: previewText
    val rawFormattedLines = computed?.formattedPreview ?: formattedPreview
    val resolvedImageUrl = computed?.firstImageUrl ?: firstImageUrl
    val createdInstant = parseInstantOrNull(createdAt)
    val updatedInstant = parseInstantOrNull(updatedAt)
    val createdTimeLabel = createdInstant
        ?.let { formatRelativeInstant(it, tz, today) }
        .orEmpty()
    val updatedTimeLabel = updatedInstant
        ?.let { formatRelativeInstant(it, tz, today) }
        .orEmpty()
    val createdYearMonthLabel = createdInstant
        ?.let { formatYearMonthLabel(it, tz) }
        .orEmpty()
    val updatedYearMonthLabel = updatedInstant
        ?.let { formatYearMonthLabel(it, tz) }
        .orEmpty()

    return NoteCardUiModel(
        id = id,
        noteType = noteType,
        isPinned = isPinned,
        folderId = folderId,
        createdAt = createdAt,
        updatedAt = updatedAt,
        resolvedTitle = resolvedTitle,
        resolvedPreview = resolvedPreview,
        rawFormattedLines = rawFormattedLines,
        firstImageUrl = resolvedImageUrl,
        hasImage = resolvedImageUrl != null,
        createdTimeLabel = createdTimeLabel,
        updatedTimeLabel = updatedTimeLabel,
        createdYearMonthLabel = createdYearMonthLabel,
        updatedYearMonthLabel = updatedYearMonthLabel
    )
}

/**
 * Highlights all case-insensitive occurrences of space-separated search terms in [keyword]
 * within [text], safely merging overlapping match spans.
 */
fun buildHighlightedAnnotatedString(
    text: String,
    keyword: String,
    highlightColor: Color
): AnnotatedString = buildAnnotatedString {
    val terms = tokenizeSearchQuery(keyword)
    if (terms.isEmpty() || text.isEmpty()) {
        append(text)
        return@buildAnnotatedString
    }
    val ranges = ArrayList<IntRange>()
    for (term in terms) {
        var startIndex = 0
        while (startIndex < text.length) {
            val matchIndex = text.indexOf(term, startIndex = startIndex, ignoreCase = true)
            if (matchIndex == -1) break
            ranges.add(matchIndex until (matchIndex + term.length))
            startIndex = matchIndex + term.length
        }
    }
    if (ranges.isEmpty()) {
        append(text)
        return@buildAnnotatedString
    }
    ranges.sortWith(compareBy<IntRange> { it.first }.thenByDescending { it.last })
    val merged = ArrayList<IntRange>(ranges.size)
    for (range in ranges) {
        val last = merged.lastOrNull()
        if (last == null || range.first > last.last + 1) {
            merged.add(range)
        } else if (range.last > last.last) {
            merged[merged.lastIndex] = last.first..range.last
        }
    }

    var cursor = 0
    for (span in merged) {
        if (span.first > cursor) {
            append(text.substring(cursor, span.first))
        }
        withStyle(SpanStyle(background = highlightColor)) {
            append(text.substring(span.first, span.last + 1))
        }
        cursor = span.last + 1
    }
    if (cursor < text.length) {
        append(text.substring(cursor))
    }
}

private fun formatChinesePeriodTime(hour: Int, minute: Int): String {
    val mm = minute.toString().padStart(2, '0')
    return when (hour) {
        0 -> "半夜12:$mm"
        in 1..5 -> "凌晨$hour:$mm"
        in 6..11 -> "上午$hour:$mm"
        12 -> "中午12:$mm"
        in 13..16 -> "下午${hour - 12}:$mm"
        in 17..18 -> "傍晚${hour - 12}:$mm"
        else -> "晚上${hour - 12}:$mm"
    }
}

private fun DayOfWeek.mondayZeroIndex(): Int = when (this) {
    DayOfWeek.MONDAY -> 0
    DayOfWeek.TUESDAY -> 1
    DayOfWeek.WEDNESDAY -> 2
    DayOfWeek.THURSDAY -> 3
    DayOfWeek.FRIDAY -> 4
    DayOfWeek.SATURDAY -> 5
    DayOfWeek.SUNDAY -> 6
}

private fun DayOfWeek.chineseWeekday(): String = when (this) {
    DayOfWeek.MONDAY -> "周一"
    DayOfWeek.TUESDAY -> "周二"
    DayOfWeek.WEDNESDAY -> "周三"
    DayOfWeek.THURSDAY -> "周四"
    DayOfWeek.FRIDAY -> "周五"
    DayOfWeek.SATURDAY -> "周六"
    DayOfWeek.SUNDAY -> "周日"
}

/**
 * Formats an [Instant] into Xiaomi Notes style Chinese timestamps:
 * - Today: 时段h:mm (e.g. 下午3:25, 半夜12:08, 中午12:30)
 * - Yesterday: 昨天 时段h:mm
 * - Earlier this week (Mon..day before yesterday): 周X 时段h:mm
 * - Earlier this year: M月d日 时段h:mm
 * - Other year: yyyy年M月d日 时段h:mm
 */
fun formatRelativeInstant(
    instant: Instant,
    tz: TimeZone = TimeZone.currentSystemDefault(),
    today: LocalDate = Clock.System.now().toLocalDateTime(tz).date
): String {
    val targetDateTime = instant.toLocalDateTime(tz)
    val targetDate = targetDateTime.date

    val periodTime = formatChinesePeriodTime(targetDateTime.time.hour, targetDateTime.time.minute)

    if (targetDate == today) {
        return periodTime
    }

    val yesterday = today.minus(1, DateTimeUnit.DAY)
    if (targetDate == yesterday) {
        return "昨天 $periodTime"
    }

    val startOfWeek = today.minus(today.dayOfWeek.mondayZeroIndex(), DateTimeUnit.DAY)
    if (targetDate >= startOfWeek && targetDate < yesterday) {
        return "${targetDate.dayOfWeek.chineseWeekday()} $periodTime"
    }

    val isoParts = targetDate.toString().split("-")
    if (isoParts.size == 3) {
        val year = isoParts[0].toIntOrNull()
        val month = isoParts[1].toIntOrNull()
        val day = isoParts[2].toIntOrNull()
        if (year != null && month != null && day != null) {
            return if (year == today.year) {
                "${month}月${day}日 $periodTime"
            } else {
                "${year}年${month}月${day}日 $periodTime"
            }
        }
    }

    return periodTime
}

/**
 * Formats an [Instant] for NoteScreen metadata row: `2026年12月4日 13:53`
 */
fun formatNoteMetadataDateTime(instant: Instant): String {
    val tz = TimeZone.currentSystemDefault()
    val dt = instant.toLocalDateTime(tz)
    val isoParts = dt.date.toString().split("-")
    val hh = dt.time.hour.toString().padStart(2, '0')
    val mm = dt.time.minute.toString().padStart(2, '0')
    if (isoParts.size == 3) {
        val year = isoParts[0].toIntOrNull()
        val month = isoParts[1].toIntOrNull()
        val day = isoParts[2].toIntOrNull()
        if (year != null && month != null && day != null) {
            return "${year}年${month}月${day}日 $hh:$mm"
        }
    }
    return "${dt.date} $hh:$mm"
}

fun formatYearMonthLabel(
    instant: Instant,
    tz: TimeZone = TimeZone.currentSystemDefault()
): String {
    val isoParts = instant.toLocalDateTime(tz).date.toString().split("-")
    if (isoParts.size >= 2) {
        val year = isoParts[0].toIntOrNull()
        val month = isoParts[1].toIntOrNull()
        if (year != null && month != null) {
            return "${year}年${month}月"
        }
    }
    return ""
}

fun parseInstantOrNull(isoString: String): Instant? = runCatching { Instant.parse(isoString) }.getOrNull()

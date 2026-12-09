package org.yangdai.kori.presentation.component.main.card

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.TimeZone
import kotlinx.datetime.minus
import kotlinx.datetime.toLocalDateTime
import org.yangdai.kori.data.local.entity.NoteEntity
import org.yangdai.kori.data.local.entity.NoteType
import org.yangdai.kori.presentation.component.note.richtext.extractFirstImageUrl
import org.yangdai.kori.presentation.component.note.richtext.htmlToPlainText
import kotlin.time.Clock
import kotlin.time.Instant

private val MARKDOWN_IMAGE_REGEX = Regex("""!\[[^\]]*]\(([^)\s]+)(?:\s+["'][^"']*["'])?\)""")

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
        NoteType.RICH_TEXT -> htmlToPlainText(note.content)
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
 * Highlights all case-insensitive occurrences of [keyword] in [text].
 */
fun buildHighlightedAnnotatedString(
    text: String,
    keyword: String,
    highlightColor: Color
): AnnotatedString = buildAnnotatedString {
    if (keyword.isBlank() || text.isEmpty()) {
        append(text)
        return@buildAnnotatedString
    }
    var startIndex = 0
    while (startIndex < text.length) {
        val matchIndex = text.indexOf(keyword, startIndex = startIndex, ignoreCase = true)
        if (matchIndex == -1) {
            append(text.substring(startIndex))
            break
        }
        if (matchIndex > startIndex) {
            append(text.substring(startIndex, matchIndex))
        }
        withStyle(SpanStyle(background = highlightColor)) {
            append(text.substring(matchIndex, matchIndex + keyword.length))
        }
        startIndex = matchIndex + keyword.length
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
@Composable
fun formatRelativeInstant(instant: Instant): String {
    val tz = TimeZone.currentSystemDefault()
    val now = Clock.System.now()
    val targetDateTime = instant.toLocalDateTime(tz)
    val nowDateTime = now.toLocalDateTime(tz)
    val targetDate = targetDateTime.date
    val today = nowDateTime.date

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

fun parseInstantOrNull(isoString: String): Instant? = runCatching { Instant.parse(isoString) }.getOrNull()

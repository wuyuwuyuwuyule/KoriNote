package org.yangdai.kori.presentation.component.main.card

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import kori.composeapp.generated.resources.Res
import kori.composeapp.generated.resources.time_hours_ago
import kori.composeapp.generated.resources.time_just_now
import kori.composeapp.generated.resources.time_minutes_ago
import kori.composeapp.generated.resources.time_other_year
import kori.composeapp.generated.resources.time_same_year
import kori.composeapp.generated.resources.time_yesterday
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.TimeZone
import kotlinx.datetime.minus
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.compose.resources.stringResource
import org.yangdai.kori.data.local.entity.NoteEntity
import org.yangdai.kori.data.local.entity.NoteType
import org.yangdai.kori.presentation.component.note.richtext.extractFirstImageUrl
import org.yangdai.kori.presentation.component.note.richtext.htmlToPlainText
import org.yangdai.kori.presentation.util.formatInstant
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

/**
 * Formats an [Instant] into concise localized relative time:
 * - < 1 min: 刚刚 / Just now
 * - < 1 hr: X分钟前 / X min ago
 * - Same day: X小时前 / X hr ago
 * - Yesterday: 昨天 HH:mm / Yesterday HH:mm
 * - Same year: M月d日 / M/d
 * - Other year: yyyy年M月d日 / yyyy/M/d
 */
@Composable
fun formatRelativeInstant(instant: Instant): String {
    val now = Clock.System.now()
    val diffSeconds = (now - instant).inWholeSeconds

    if (diffSeconds in -60..59) {
        return stringResource(Res.string.time_just_now)
    }
    if (diffSeconds in 60 until 3600) {
        return stringResource(Res.string.time_minutes_ago, (diffSeconds / 60).toInt())
    }

    val tz = TimeZone.currentSystemDefault()
    val targetDateTime = instant.toLocalDateTime(tz)
    val nowDateTime = now.toLocalDateTime(tz)
    val targetDate = targetDateTime.date
    val today = nowDateTime.date

    if (diffSeconds >= 3600 && targetDate == today) {
        val hours = (diffSeconds / 3600).toInt().coerceAtLeast(1)
        return stringResource(Res.string.time_hours_ago, hours)
    }

    val yesterday = today.minus(1, DateTimeUnit.DAY)
    if (targetDate == yesterday) {
        val hhmm = "${targetDateTime.time.hour.toString().padStart(2, '0')}:${targetDateTime.time.minute.toString().padStart(2, '0')}"
        return stringResource(Res.string.time_yesterday, hhmm)
    }

    val isoParts = targetDate.toString().split("-")
    if (isoParts.size == 3) {
        val year = isoParts[0].toIntOrNull()
        val month = isoParts[1].toIntOrNull()
        val day = isoParts[2].toIntOrNull()
        if (year != null && month != null && day != null) {
            return if (year == today.year) {
                stringResource(Res.string.time_same_year, month, day)
            } else {
                stringResource(Res.string.time_other_year, year, month, day)
            }
        }
    }

    return formatInstant(instant)
}

fun parseInstantOrNull(isoString: String): Instant? = runCatching { Instant.parse(isoString) }.getOrNull()

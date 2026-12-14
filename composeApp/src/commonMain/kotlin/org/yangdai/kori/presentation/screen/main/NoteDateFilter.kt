package org.yangdai.kori.presentation.screen.main

import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.minus
import kotlinx.datetime.toLocalDateTime
import kotlinx.datetime.todayIn
import org.yangdai.kori.data.local.entity.NoteEntity
import org.yangdai.kori.data.local.entity.NoteSummary
import org.yangdai.kori.presentation.component.main.card.parseInstantOrNull
import kotlin.time.Clock

enum class DateFilterField {
    UPDATED_AT,
    CREATED_AT
}

enum class DateQuickPreset {
    TODAY,
    YESTERDAY,
    LAST_7_DAYS,
    LAST_30_DAYS,
    THIS_MONTH
}

data class NoteDateFilter(
    val startDate: LocalDate,
    val endDate: LocalDate,
    val field: DateFilterField = DateFilterField.UPDATED_AT,
    val preset: DateQuickPreset? = null
) {
    fun matches(note: NoteEntity, timeZone: TimeZone = TimeZone.currentSystemDefault()): Boolean =
        matchesTimestamps(createdAt = note.createdAt, updatedAt = note.updatedAt, timeZone = timeZone)

    fun matches(summary: NoteSummary, timeZone: TimeZone = TimeZone.currentSystemDefault()): Boolean =
        matchesTimestamps(createdAt = summary.createdAt, updatedAt = summary.updatedAt, timeZone = timeZone)

    private fun matchesTimestamps(
        createdAt: String,
        updatedAt: String,
        timeZone: TimeZone
    ): Boolean {
        val raw = if (field == DateFilterField.UPDATED_AT) updatedAt else createdAt
        val noteDate = parseInstantOrNull(raw)?.toLocalDateTime(timeZone)?.date ?: return false
        return noteDate >= startDate && noteDate <= endDate
    }
}

fun todayLocalDate(timeZone: TimeZone = TimeZone.currentSystemDefault()): LocalDate =
    Clock.System.todayIn(timeZone)

fun localDateOf(year: Int, month: Int, day: Int): LocalDate {
    val y = year.toString().padStart(4, '0')
    val m = month.toString().padStart(2, '0')
    val d = day.toString().padStart(2, '0')
    return LocalDate.parse("$y-$m-$d")
}

fun LocalDate.yearMonthDay(): Triple<Int, Int, Int> {
    val parts = toString().split("-")
    val y = parts.getOrNull(0)?.toIntOrNull() ?: year
    val m = parts.getOrNull(1)?.toIntOrNull() ?: 1
    val d = parts.getOrNull(2)?.toIntOrNull() ?: 1
    return Triple(y, m, d)
}

fun isLeapYear(year: Int): Boolean =
    (year % 4 == 0 && year % 100 != 0) || (year % 400 == 0)

fun daysInMonth(year: Int, month: Int): Int = when (month) {
    1, 3, 5, 7, 8, 10, 12 -> 31
    4, 6, 9, 11 -> 30
    2 -> if (isLeapYear(year)) 29 else 28
    else -> 30
}

/** Sunday = 0, Monday = 1, ..., Saturday = 6 */
fun DayOfWeek.sundayZeroIndex(): Int = when (this) {
    DayOfWeek.SUNDAY -> 0
    DayOfWeek.MONDAY -> 1
    DayOfWeek.TUESDAY -> 2
    DayOfWeek.WEDNESDAY -> 3
    DayOfWeek.THURSDAY -> 4
    DayOfWeek.FRIDAY -> 5
    DayOfWeek.SATURDAY -> 6
}

fun buildPresetDateRange(
    preset: DateQuickPreset,
    today: LocalDate = todayLocalDate()
): Pair<LocalDate, LocalDate> = when (preset) {
    DateQuickPreset.TODAY -> today to today
    DateQuickPreset.YESTERDAY -> {
        val y = today.minus(1, DateTimeUnit.DAY)
        y to y
    }

    DateQuickPreset.LAST_7_DAYS -> today.minus(6, DateTimeUnit.DAY) to today
    DateQuickPreset.LAST_30_DAYS -> today.minus(29, DateTimeUnit.DAY) to today
    DateQuickPreset.THIS_MONTH -> {
        val (y, m, _) = today.yearMonthDay()
        localDateOf(y, m, 1) to today
    }
}

fun extractNoteDates(
    notes: List<NoteSummary>,
    field: DateFilterField,
    timeZone: TimeZone = TimeZone.currentSystemDefault()
): Set<LocalDate> {
    val result = HashSet<LocalDate>(notes.size)
    for (note in notes) {
        val raw = if (field == DateFilterField.UPDATED_AT) note.updatedAt else note.createdAt
        val d = parseInstantOrNull(raw)?.toLocalDateTime(timeZone)?.date
        if (d != null) result.add(d)
    }
    return result
}

fun formatShortDateLabel(
    date: LocalDate,
    currentYear: Int = todayLocalDate().year
): String {
    val (y, m, d) = date.yearMonthDay()
    val mm = m.toString().padStart(2, '0')
    val dd = d.toString().padStart(2, '0')
    return if (y == currentYear) "$mm/$dd" else "$y/$mm/$dd"
}

fun formatFullIsoDate(date: LocalDate): String = date.toString()

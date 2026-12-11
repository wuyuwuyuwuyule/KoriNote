package org.yangdai.kori.presentation.component.main.todo

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kori.composeapp.generated.resources.Res
import kori.composeapp.generated.resources.cancel
import kori.composeapp.generated.resources.confirm
import kori.composeapp.generated.resources.date_month_year_format
import kori.composeapp.generated.resources.date_today
import kori.composeapp.generated.resources.date_yesterday
import kori.composeapp.generated.resources.todo_clear_due_date
import kori.composeapp.generated.resources.todo_due_date
import kori.composeapp.generated.resources.todo_due_next_week
import kori.composeapp.generated.resources.todo_due_tomorrow
import kori.composeapp.generated.resources.todo_overdue_prefix
import kori.composeapp.generated.resources.weekday_fri
import kori.composeapp.generated.resources.weekday_mon
import kori.composeapp.generated.resources.weekday_sat
import kori.composeapp.generated.resources.weekday_sun
import kori.composeapp.generated.resources.weekday_thu
import kori.composeapp.generated.resources.weekday_tue
import kori.composeapp.generated.resources.weekday_wed
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import org.jetbrains.compose.resources.stringResource
import org.yangdai.kori.presentation.screen.main.daysInMonth
import org.yangdai.kori.presentation.screen.main.formatShortDateLabel
import org.yangdai.kori.presentation.screen.main.localDateOf
import org.yangdai.kori.presentation.screen.main.sundayZeroIndex
import org.yangdai.kori.presentation.screen.main.todayLocalDate
import org.yangdai.kori.presentation.screen.main.yearMonthDay

enum class DueDateUrgency {
    OVERDUE,
    TODAY,
    UPCOMING,
    COMPLETED
}

fun parseTodoDueDate(iso: String?): LocalDate? {
    if (iso.isNullOrBlank()) return null
    return runCatching { LocalDate.parse(iso.trim()) }.getOrNull()
}

fun classifyDueDateUrgency(
    dueDate: LocalDate,
    isCompleted: Boolean,
    today: LocalDate = todayLocalDate()
): DueDateUrgency = when {
    isCompleted -> DueDateUrgency.COMPLETED
    dueDate < today -> DueDateUrgency.OVERDUE
    dueDate == today -> DueDateUrgency.TODAY
    else -> DueDateUrgency.UPCOMING
}

@Composable
fun formatTodoDueDateLabel(
    dueDate: LocalDate,
    isCompleted: Boolean,
    today: LocalDate = todayLocalDate()
): String {
    val tomorrow = remember(today) { today.plus(1, DateTimeUnit.DAY) }
    val yesterday = remember(today) { today.minus(1, DateTimeUnit.DAY) }
    val baseLabel = when (dueDate) {
        today -> stringResource(Res.string.date_today)
        tomorrow -> stringResource(Res.string.todo_due_tomorrow)
        yesterday -> stringResource(Res.string.date_yesterday)
        else -> formatShortDateLabel(dueDate, currentYear = today.year)
    }
    return if (!isCompleted && dueDate < today) {
        stringResource(Res.string.todo_overdue_prefix, baseLabel)
    } else {
        baseLabel
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TodoDueDatePickerDialog(
    initialDate: LocalDate?,
    onDismissRequest: () -> Unit,
    onDateSelected: (LocalDate?) -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val timeZone = remember { TimeZone.currentSystemDefault() }
    val today = remember { todayLocalDate(timeZone) }
    val tomorrow = remember(today) { today.plus(1, DateTimeUnit.DAY) }
    val nextWeek = remember(today) { today.plus(7, DateTimeUnit.DAY) }

    var selectedDate by remember(initialDate) { mutableStateOf(initialDate) }
    val anchor = initialDate ?: today
    val (initYear, initMonth, _) = remember(anchor) { anchor.yearMonthDay() }
    var displayYear by remember { mutableIntStateOf(initYear) }
    var displayMonth by remember { mutableIntStateOf(initMonth) }

    val weekdays = listOf(
        stringResource(Res.string.weekday_sun),
        stringResource(Res.string.weekday_mon),
        stringResource(Res.string.weekday_tue),
        stringResource(Res.string.weekday_wed),
        stringResource(Res.string.weekday_thu),
        stringResource(Res.string.weekday_fri),
        stringResource(Res.string.weekday_sat)
    )

    val daysCount = remember(displayYear, displayMonth) { daysInMonth(displayYear, displayMonth) }
    val firstDayOffset = remember(displayYear, displayMonth) {
        localDateOf(displayYear, displayMonth, 1).dayOfWeek.sundayZeroIndex()
    }
    val totalCells = remember(firstDayOffset, daysCount) {
        val raw = firstDayOffset + daysCount
        ((raw + 6) / 7) * 7
    }

    AlertDialog(
        onDismissRequest = onDismissRequest,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(Res.string.todo_due_date),
                    style = MaterialTheme.typography.titleLarge
                )
                if (selectedDate != null) {
                    TextButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onDateSelected(null)
                        }
                    ) {
                        Text(
                            text = stringResource(Res.string.todo_clear_due_date),
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }
        },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                // Quick presets: Today / Tomorrow / Next week
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    val presets = listOf(
                        today to stringResource(Res.string.date_today),
                        tomorrow to stringResource(Res.string.todo_due_tomorrow),
                        nextWeek to stringResource(Res.string.todo_due_next_week)
                    )
                    presets.forEach { (presetDate, label) ->
                        val isSelected = selectedDate == presetDate
                        FilterChip(
                            selected = isSelected,
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                                selectedDate = presetDate
                                val (py, pm, _) = presetDate.yearMonthDay()
                                displayYear = py
                                displayMonth = pm
                            },
                            label = { Text(label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        )
                    }
                }

                Spacer(Modifier.height(10.dp))

                // Month navigation header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = {
                            if (displayMonth == 1) {
                                displayYear -= 1
                                displayMonth = 12
                            } else {
                                displayMonth -= 1
                            }
                        }
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                            contentDescription = null
                        )
                    }

                    Text(
                        text = stringResource(
                            Res.string.date_month_year_format,
                            displayYear,
                            displayMonth
                        ),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )

                    IconButton(
                        onClick = {
                            if (displayMonth == 12) {
                                displayYear += 1
                                displayMonth = 1
                            } else {
                                displayMonth += 1
                            }
                        }
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = null
                        )
                    }
                }

                // Weekday headers
                Row(modifier = Modifier.fillMaxWidth()) {
                    weekdays.forEach { dayName ->
                        Text(
                            text = dayName,
                            modifier = Modifier.weight(1f),
                            textAlign = TextAlign.Center,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Spacer(Modifier.height(4.dp))

                // Calendar grid
                val rowCount = totalCells / 7
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    for (row in 0 until rowCount) {
                        Row(modifier = Modifier.fillMaxWidth()) {
                            for (col in 0 until 7) {
                                val cellIndex = row * 7 + col
                                val dayNum = cellIndex - firstDayOffset + 1
                                if (dayNum in 1..daysCount) {
                                    val cellDate = localDateOf(displayYear, displayMonth, dayNum)
                                    val isSelected = selectedDate == cellDate
                                    val isToday = cellDate == today
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .aspectRatio(1f)
                                            .padding(2.dp)
                                            .clip(CircleShape)
                                            .background(
                                                when {
                                                    isSelected -> MaterialTheme.colorScheme.primary
                                                    else -> Color.Transparent
                                                }
                                            )
                                            .clickable {
                                                haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                                                selectedDate = cellDate
                                            },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (isToday && !isSelected) {
                                            Surface(
                                                modifier = Modifier.size(32.dp),
                                                shape = CircleShape,
                                                color = Color.Transparent,
                                                border = BorderStroke(
                                                    1.2.dp,
                                                    MaterialTheme.colorScheme.primary
                                                )
                                            ) {}
                                        }
                                        Text(
                                            text = dayNum.toString(),
                                            style = MaterialTheme.typography.bodySmall,
                                            fontWeight = if (isSelected || isToday) FontWeight.SemiBold else FontWeight.Normal,
                                            color = when {
                                                isSelected -> MaterialTheme.colorScheme.onPrimary
                                                isToday -> MaterialTheme.colorScheme.primary
                                                else -> MaterialTheme.colorScheme.onSurface
                                            }
                                        )
                                    }
                                } else {
                                    Spacer(
                                        modifier = Modifier
                                            .weight(1f)
                                            .aspectRatio(1f)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismissRequest) {
                Text(stringResource(Res.string.cancel))
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onDateSelected(selectedDate) }
            ) {
                Text(stringResource(Res.string.confirm))
            }
        },
        shape = RoundedCornerShape(24.dp)
    )
}

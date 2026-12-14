package org.yangdai.kori.presentation.component.dialog

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.DateRange
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kori.composeapp.generated.resources.Res
import kori.composeapp.generated.resources.date_apply_filter
import kori.composeapp.generated.resources.date_apply_filter_count
import kori.composeapp.generated.resources.date_back_to_today
import kori.composeapp.generated.resources.date_calendar_hint
import kori.composeapp.generated.resources.date_field_created
import kori.composeapp.generated.resources.date_field_updated
import kori.composeapp.generated.resources.date_last_30_days
import kori.composeapp.generated.resources.date_last_7_days
import kori.composeapp.generated.resources.date_month_year_format
import kori.composeapp.generated.resources.date_not_selected
import kori.composeapp.generated.resources.date_quick_select
import kori.composeapp.generated.resources.date_range_connector
import kori.composeapp.generated.resources.date_reset
import kori.composeapp.generated.resources.date_results_count
import kori.composeapp.generated.resources.date_selected_prefix
import kori.composeapp.generated.resources.date_this_month
import kori.composeapp.generated.resources.date_today
import kori.composeapp.generated.resources.date_yesterday
import kori.composeapp.generated.resources.filter_by_date
import kori.composeapp.generated.resources.weekday_fri
import kori.composeapp.generated.resources.weekday_mon
import kori.composeapp.generated.resources.weekday_sat
import kori.composeapp.generated.resources.weekday_sun
import kori.composeapp.generated.resources.weekday_thu
import kori.composeapp.generated.resources.weekday_tue
import kori.composeapp.generated.resources.weekday_wed
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import org.jetbrains.compose.resources.stringResource
import org.yangdai.kori.data.local.entity.NoteSummary
import org.yangdai.kori.presentation.screen.main.DateFilterField
import org.yangdai.kori.presentation.screen.main.DateQuickPreset
import org.yangdai.kori.presentation.screen.main.NoteDateFilter
import org.yangdai.kori.presentation.screen.main.buildPresetDateRange
import org.yangdai.kori.presentation.screen.main.daysInMonth
import org.yangdai.kori.presentation.screen.main.extractNoteDates
import org.yangdai.kori.presentation.screen.main.formatFullIsoDate
import org.yangdai.kori.presentation.screen.main.formatShortDateLabel
import org.yangdai.kori.presentation.screen.main.localDateOf
import org.yangdai.kori.presentation.screen.main.sundayZeroIndex
import org.yangdai.kori.presentation.screen.main.todayLocalDate
import org.yangdai.kori.presentation.screen.main.yearMonthDay

@Composable
private fun DateSheetDragHandle() = Surface(
    modifier = Modifier
        .padding(vertical = 12.dp)
        .semantics { contentDescription = "Drag handle for date filter" },
    color = MaterialTheme.colorScheme.outlineVariant,
    shape = MaterialTheme.shapes.extraLarge,
) {
    Box(Modifier.size(width = 32.dp, height = 4.dp))
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun DateFilterBottomSheet(
    currentFilter: NoteDateFilter?,
    allNotes: List<NoteSummary>,
    onDismissRequest: () -> Unit,
    onApplyFilter: (NoteDateFilter?) -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val timeZone = remember { TimeZone.currentSystemDefault() }
    val today = remember { todayLocalDate(timeZone) }
    val (todayYear, todayMonth, _) = remember(today) { today.yearMonthDay() }

    var selectedField by remember(currentFilter) {
        mutableStateOf(currentFilter?.field ?: DateFilterField.UPDATED_AT)
    }
    var draftStart by remember(currentFilter) { mutableStateOf(currentFilter?.startDate) }
    var draftEnd by remember(currentFilter) { mutableStateOf(currentFilter?.endDate) }
    var draftPreset by remember(currentFilter) { mutableStateOf(currentFilter?.preset) }

    val initialAnchor = currentFilter?.endDate ?: today
    val (initYear, initMonth, _) = remember(initialAnchor) { initialAnchor.yearMonthDay() }
    var displayYear by remember { mutableIntStateOf(initYear) }
    var displayMonth by remember { mutableIntStateOf(initMonth) }

    val noteDates = remember(allNotes, selectedField, timeZone) {
        extractNoteDates(allNotes, selectedField, timeZone)
    }

    val draftFilter = remember(draftStart, draftEnd, selectedField, draftPreset) {
        val s = draftStart
        val e = draftEnd
        if (s != null && e != null) {
            NoteDateFilter(startDate = s, endDate = e, field = selectedField, preset = draftPreset)
        } else {
            null
        }
    }

    val matchingCount = remember(allNotes, draftFilter, timeZone) {
        if (draftFilter == null) 0
        else allNotes.count { draftFilter.matches(it, timeZone) }
    }

    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        dragHandle = { DateSheetDragHandle() },
        sheetMaxWidth = DialogMaxWidth
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header row
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = stringResource(Res.string.filter_by_date),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (displayYear != todayYear || displayMonth != todayMonth) {
                    TextButton(
                        onClick = {
                            displayYear = todayYear
                            displayMonth = todayMonth
                        }
                    ) {
                        Text(
                            text = stringResource(Res.string.date_back_to_today),
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }
            }

            // Field selector: Updated time (default) vs Created time
            DateFieldSegmentedSwitch(
                selectedField = selectedField,
                onSelectField = { field ->
                    haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                    selectedField = field
                }
            )

            // Quick presets
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = stringResource(Res.string.date_quick_select),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    DateQuickPreset.entries.forEach { preset ->
                        val isSelected = draftPreset == preset
                        FilterChip(
                            selected = isSelected,
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                                val (start, end) = buildPresetDateRange(preset, today)
                                draftStart = start
                                draftEnd = end
                                draftPreset = preset
                                val (ey, em, _) = end.yearMonthDay()
                                displayYear = ey
                                displayMonth = em
                            },
                            label = {
                                Text(
                                    text = presetLabel(preset),
                                    style = MaterialTheme.typography.labelLarge
                                )
                            },
                            shape = RoundedCornerShape(18.dp),
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        )
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

            // Calendar month header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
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
                    text = stringResource(Res.string.date_month_year_format, displayYear, displayMonth),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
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

            // Weekday labels
            val weekdayLabels = listOf(
                stringResource(Res.string.weekday_sun),
                stringResource(Res.string.weekday_mon),
                stringResource(Res.string.weekday_tue),
                stringResource(Res.string.weekday_wed),
                stringResource(Res.string.weekday_thu),
                stringResource(Res.string.weekday_fri),
                stringResource(Res.string.weekday_sat)
            )
            Row(modifier = Modifier.fillMaxWidth()) {
                weekdayLabels.forEach { label ->
                    Text(
                        text = label,
                        modifier = Modifier.weight(1f),
                        textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Calendar grid
            MonthCalendarGrid(
                year = displayYear,
                month = displayMonth,
                today = today,
                noteDates = noteDates,
                startDate = draftStart,
                endDate = draftEnd,
                onDateClick = { clicked ->
                    haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                    draftPreset = null
                    val currentStart = draftStart
                    val currentEnd = draftEnd
                    when {
                        currentStart == null || currentEnd == null -> {
                            draftStart = clicked
                            draftEnd = clicked
                        }

                        currentStart == currentEnd -> {
                            if (clicked == currentStart) {
                                draftStart = null
                                draftEnd = null
                            } else if (clicked < currentStart) {
                                draftStart = clicked
                                draftEnd = currentStart
                            } else {
                                draftStart = currentStart
                                draftEnd = clicked
                            }
                        }

                        else -> {
                            draftStart = clicked
                            draftEnd = clicked
                        }
                    }
                }
            )

            // Legend hint
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(5.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary)
                )
                Text(
                    text = stringResource(Res.string.date_calendar_hint),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // Selected range summary banner
            val fieldText = dateFieldLabel(selectedField)
            val summaryText = if (draftStart != null && draftEnd != null) {
                val s = draftStart!!
                val e = draftEnd!!
                val rangeStr = if (s == e) {
                    formatFullIsoDate(s)
                } else {
                    "${formatFullIsoDate(s)}${stringResource(Res.string.date_range_connector)}${formatFullIsoDate(e)}"
                }
                "${stringResource(Res.string.date_selected_prefix)}$rangeStr ($fieldText)"
            } else {
                stringResource(Res.string.date_not_selected)
            }

            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh
            ) {
                Text(
                    text = summaryText,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = if (draftFilter != null) FontWeight.Medium else FontWeight.Normal,
                    color = if (draftFilter != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // Action buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        if (currentFilter != null) {
                            onApplyFilter(null)
                            onDismissRequest()
                        } else {
                            draftStart = null
                            draftEnd = null
                            draftPreset = null
                        }
                    },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(22.dp)
                ) {
                    Text(stringResource(Res.string.date_reset))
                }

                Button(
                    onClick = {
                        onApplyFilter(draftFilter)
                        onDismissRequest()
                    },
                    enabled = draftFilter != null,
                    modifier = Modifier.weight(1.7f),
                    shape = RoundedCornerShape(22.dp)
                ) {
                    Text(
                        text = if (draftFilter != null) {
                            stringResource(Res.string.date_apply_filter_count, matchingCount)
                        } else {
                            stringResource(Res.string.date_apply_filter)
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun DateFieldSegmentedSwitch(
    selectedField: DateFilterField,
    onSelectField: (DateFilterField) -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            listOf(DateFilterField.UPDATED_AT, DateFilterField.CREATED_AT).forEach { field ->
                val isSelected = selectedField == field
                val bgColor = if (isSelected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent
                val textColor = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
                val border = if (isSelected) BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)) else null

                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(18.dp))
                        .clickable(role = Role.Tab) { onSelectField(field) },
                    shape = RoundedCornerShape(18.dp),
                    color = bgColor,
                    border = border
                ) {
                    Text(
                        text = dateFieldLabel(field),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp),
                        textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                        color = textColor
                    )
                }
            }
        }
    }
}

@Composable
private fun MonthCalendarGrid(
    year: Int,
    month: Int,
    today: LocalDate,
    noteDates: Set<LocalDate>,
    startDate: LocalDate?,
    endDate: LocalDate?,
    onDateClick: (LocalDate) -> Unit
) {
    val firstDay = remember(year, month) { localDateOf(year, month, 1) }
    val leadingBlanks = remember(firstDay) { firstDay.dayOfWeek.sundayZeroIndex() }
    val totalDays = remember(year, month) { daysInMonth(year, month) }
    val totalCells = leadingBlanks + totalDays
    val rowCount = (totalCells + 6) / 7

    val rangeBandColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
    val endpointColor = MaterialTheme.colorScheme.primary
    val onEndpointColor = MaterialTheme.colorScheme.onPrimary
    val primaryColor = MaterialTheme.colorScheme.primary
    val onSurface = MaterialTheme.colorScheme.onSurface
    val onSurfaceMuted = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        for (row in 0 until rowCount) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(44.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                for (col in 0 until 7) {
                    val cellIndex = row * 7 + col
                    val dayNum = cellIndex - leadingBlanks + 1
                    if (dayNum < 1 || dayNum > totalDays) {
                        Spacer(modifier = Modifier.weight(1f))
                    } else {
                        val date = localDateOf(year, month, dayNum)
                        val hasNote = noteDates.contains(date)
                        val isToday = date == today
                        val isStart = startDate != null && date == startDate
                        val isEnd = endDate != null && date == endDate
                        val isRange = startDate != null && endDate != null && startDate != endDate
                        val isInRange = isRange && date >= startDate!! && date <= endDate!!
                        val isMiddle = isRange && date > startDate!! && date < endDate!!
                        val isEndpoint = isStart || isEnd

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                    onClick = { onDateClick(date) }
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            // Continuous range highlight band behind circle
                            if (isInRange) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(36.dp)
                                ) {
                                    // Left half band
                                    val showLeft = (isMiddle || isEnd) && col > 0
                                    val showLeftRounded = isMiddle && col == 0
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .fillMaxHeight()
                                            .then(
                                                when {
                                                    showLeft -> Modifier.background(rangeBandColor)
                                                    showLeftRounded -> Modifier
                                                        .padding(start = 4.dp)
                                                        .clip(RoundedCornerShape(topStart = 18.dp, bottomStart = 18.dp))
                                                        .background(rangeBandColor)

                                                    else -> Modifier
                                                }
                                            )
                                    )
                                    // Right half band
                                    val showRight = (isMiddle || isStart) && col < 6
                                    val showRightRounded = isMiddle && col == 6
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .fillMaxHeight()
                                            .then(
                                                when {
                                                    showRight -> Modifier.background(rangeBandColor)
                                                    showRightRounded -> Modifier
                                                        .padding(end = 4.dp)
                                                        .clip(RoundedCornerShape(topEnd = 18.dp, bottomEnd = 18.dp))
                                                        .background(rangeBandColor)

                                                    else -> Modifier
                                                }
                                            )
                                    )
                                }
                            }

                            // Day circle + number + note dot
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .then(
                                        when {
                                            isEndpoint -> Modifier.background(endpointColor)
                                            isToday -> Modifier.border(
                                                width = 1.dp,
                                                color = primaryColor.copy(alpha = 0.7f),
                                                shape = CircleShape
                                            )

                                            else -> Modifier
                                        }
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Column(
                                    modifier = Modifier.fillMaxSize(),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center
                                ) {
                                    Text(
                                        text = dayNum.toString(),
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = if (isEndpoint || isToday) FontWeight.SemiBold else FontWeight.Normal,
                                        color = when {
                                            isEndpoint -> onEndpointColor
                                            date > today -> onSurfaceMuted
                                            else -> onSurface
                                        }
                                    )
                                    if (hasNote) {
                                        Spacer(Modifier.height(1.dp))
                                        Box(
                                            modifier = Modifier
                                                .size(4.dp)
                                                .clip(CircleShape)
                                                .background(if (isEndpoint) onEndpointColor else primaryColor)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ActiveDateFilterBar(
    dateFilter: NoteDateFilter,
    resultCount: Int,
    onEditClick: () -> Unit,
    onClearClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val todayYear = remember { todayLocalDate().year }
    val dateLabel = when (val preset = dateFilter.preset) {
        null -> {
            if (dateFilter.startDate == dateFilter.endDate) {
                formatShortDateLabel(dateFilter.startDate, todayYear)
            } else {
                "${formatShortDateLabel(dateFilter.startDate, todayYear)} ~ ${formatShortDateLabel(dateFilter.endDate, todayYear)}"
            }
        }

        else -> presetLabel(preset)
    }
    val fieldLabel = dateFieldLabel(dateFilter.field)

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Surface(
            modifier = Modifier
                .weight(1f, fill = false)
                .clip(RoundedCornerShape(18.dp))
                .clickable(onClick = onEditClick),
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.primaryContainer,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.55f))
        ) {
            Row(
                modifier = Modifier.padding(start = 12.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.DateRange,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = "$dateLabel · $fieldLabel",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                Box(
                    modifier = Modifier
                        .size(24.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onClearClick),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(15.dp)
                    )
                }
            }
        }

        Spacer(Modifier.width(10.dp))

        Text(
            text = stringResource(Res.string.date_results_count, resultCount),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1
        )
    }
}

@Composable
private fun presetLabel(preset: DateQuickPreset): String = when (preset) {
    DateQuickPreset.TODAY -> stringResource(Res.string.date_today)
    DateQuickPreset.YESTERDAY -> stringResource(Res.string.date_yesterday)
    DateQuickPreset.LAST_7_DAYS -> stringResource(Res.string.date_last_7_days)
    DateQuickPreset.LAST_30_DAYS -> stringResource(Res.string.date_last_30_days)
    DateQuickPreset.THIS_MONTH -> stringResource(Res.string.date_this_month)
}

@Composable
private fun dateFieldLabel(field: DateFilterField): String = when (field) {
    DateFilterField.UPDATED_AT -> stringResource(Res.string.date_field_updated)
    DateFilterField.CREATED_AT -> stringResource(Res.string.date_field_created)
}

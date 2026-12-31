package com.jehutyx.apps.xpidermetal.ui.library

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.jehutyx.apps.xpidermetal.R
import com.jehutyx.apps.xpidermetal.ui.mood.icon
import com.jehutyx.apps.xpidermetal.ui.mood.label
import com.jehutyx.apps.xpidermetal.ui.skin.HorizontalDivider
import com.jehutyx.apps.xpidermetal.ui.skin.TextButton
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** The day that the history shows, with its mood. It opens the calendar. */
@Composable
internal fun HistoryDayHeader(shown: HistoryDay, onChoose: (LocalDate) -> Unit) {
    var showCalendar by rememberSaveable { mutableStateOf(false) }
    val locale = LocalConfiguration.current.locales[0]
    val date = shown.day.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL).withLocale(locale))
        .replaceFirstChar { it.titlecase(locale) }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClickLabel = stringResource(R.string.history_choose_day)) { showCalendar = true }
            .heightIn(min = 64.dp)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(shown.mood.icon, contentDescription = null, modifier = Modifier.size(32.dp))
        Spacer(Modifier.width(16.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = if (shown.day == LocalDate.now()) "${stringResource(R.string.history_today)} · $date" else date,
                style = MaterialTheme.typography.titleMedium
            )
            Text(
                text = stringResource(R.string.history_mood, stringResource(shown.mood.label)),
                style = MaterialTheme.typography.bodyMedium
            )
            Text(
                text = stringResource(R.string.mood_phone_warning),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(Modifier.width(8.dp))
        Icon(Icons.Outlined.CalendarMonth, contentDescription = null)
    }
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

    if (showCalendar) {
        HistoryCalendar(
            shown = shown,
            onChoose = {
                showCalendar = false
                onChoose(it)
            },
            onDismiss = { showCalendar = false }
        )
    }
}

/** Only the days with songs can be chosen. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HistoryCalendar(shown: HistoryDay, onChoose: (LocalDate) -> Unit, onDismiss: () -> Unit) {
    val days = shown.daysWithSongs
    val today = LocalDate.now()
    val years = (days.minOrNull() ?: today).year.coerceAtMost(today.year)..today.year
    // The calendar counts in days of UTC, which have nothing to do with where the phone is
    val state = rememberDatePickerState(
        initialSelectedDateMillis = shown.day.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
        yearRange = years,
        selectableDates = object : SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long) = dayOf(utcTimeMillis) in days
            override fun isSelectableYear(year: Int) = days.any { it.year == year }
        }
    )
    val chosen = state.selectedDateMillis?.let(::dayOf)
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = { chosen?.let(onChoose) }, enabled = chosen in days) { Text(stringResource(R.string.history_see)) }
        },
        dismissButton = {
            TextButton(onClick = { onChoose(today) }) { Text(stringResource(R.string.history_today)) }
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        }
    ) {
        DatePicker(state = state, showModeToggle = false)
    }
}

private fun dayOf(utcMillis: Long): LocalDate = Instant.ofEpochMilli(utcMillis).atZone(ZoneOffset.UTC).toLocalDate()

package com.jehutyx.apps.xpidermetal.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DisplayMode
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import com.jehutyx.apps.xpidermetal.R
import com.jehutyx.apps.xpidermetal.ui.skin.TextButton
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** The date of birth, which nobody has to tell. */
@Composable
internal fun BirthdayField(birthday: LocalDate?, onChange: (LocalDate?) -> Unit, modifier: Modifier = Modifier) {
    var isChoosing by remember { mutableStateOf(false) }
    val format = DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG).withLocale(LocalConfiguration.current.locales[0])
    Column(modifier = modifier) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(stringResource(R.string.birthday_label), style = MaterialTheme.typography.titleMedium)
                Text(birthday?.format(format) ?: stringResource(R.string.birthday_none), style = MaterialTheme.typography.bodyLarge)
            }
            if (birthday != null) TextButton(onClick = { onChange(null) }) { Text(stringResource(R.string.birthday_remove)) }
            TextButton(onClick = { isChoosing = true }) { Text(stringResource(R.string.birthday_choose)) }
        }
        Text(
            text = stringResource(R.string.birthday_optional),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
    if (isChoosing) {
        BirthdayDialog(
            birthday = birthday,
            onChoose = {
                isChoosing = false
                onChange(it)
            },
            onDismiss = { isChoosing = false }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BirthdayDialog(birthday: LocalDate?, onChoose: (LocalDate) -> Unit, onDismiss: () -> Unit) {
    val today = remember { LocalDate.now() }
    val state = rememberDatePickerState(
        initialSelectedDateMillis = birthday?.toUtcMs(),
        yearRange = 1900..today.year,
        // It is faster to write a year than to look for it
        initialDisplayMode = DisplayMode.Input,
        selectableDates = object : SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long) = utcTimeMillis < today.toUtcMs()
            override fun isSelectableYear(year: Int) = year <= today.year
        }
    )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                onClick = { state.selectedDateMillis?.let { onChoose(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()) } },
                enabled = state.selectedDateMillis != null
            ) { Text(stringResource(R.string.birthday_choose)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } }
    ) { DatePicker(state) }
}

private fun LocalDate.toUtcMs(): Long = atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

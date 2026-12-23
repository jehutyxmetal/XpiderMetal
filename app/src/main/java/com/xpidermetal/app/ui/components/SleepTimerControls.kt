package com.xpidermetal.app.ui.components

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.xpidermetal.app.R
import com.xpidermetal.app.core.util.DurationFormatter
import com.xpidermetal.app.player.SleepTimerManager
import com.xpidermetal.app.player.SleepTimerState
import com.xpidermetal.app.ui.theme.LocalXpiderTokens

private const val MAX_HOURS = 12
private const val MINUTE_STEP = 5
private const val MAX_SONGS = 99
private val MINUTE_PRESETS = listOf(15, 30, 45, 60, 90, 120)
private val SONG_PRESETS = listOf(1, 3, 5, 10, 20)

/** What is left, or null when the timer is off. */
@Composable
fun sleepTimerLabel(state: SleepTimerState): String? = when {
    state.stopsAfterThisTrack -> stringResource(R.string.end_of_track_short)
    state.remainingTracks > 0 -> pluralStringResource(R.plurals.songs, state.remainingTracks, state.remainingTracks)
    state.isActive -> DurationFormatter.formatMs(state.remainingMs)
    else -> null
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SleepTimerSheet(manager: SleepTimerManager, onStarted: () -> Unit, onDismiss: () -> Unit) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ) {
        SleepTimerControls(
            manager = manager,
            onStarted = onStarted,
            modifier = Modifier
                .navigationBarsPadding()
                .padding(start = 24.dp, end = 24.dp, bottom = 24.dp)
        )
    }
}

/** Stops the music after some hours and minutes, or after a number of songs. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SleepTimerControls(
    manager: SleepTimerManager,
    onStarted: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalXpiderTokens.current
    var bySongs by rememberSaveable { mutableStateOf(false) }
    var minutes by rememberSaveable { mutableIntStateOf(30) }
    var songs by rememberSaveable { mutableIntStateOf(5) }

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(tokens.spaceMd)) {
        Text(text = stringResource(R.string.sleep_timer), style = MaterialTheme.typography.titleLarge)

        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            listOf(R.string.sleep_by_time, R.string.sleep_by_songs).forEachIndexed { index, label ->
                val selected = bySongs == (index == 1)
                SegmentedButton(
                    selected = selected,
                    onClick = { bySongs = index == 1 },
                    shape = SegmentedButtonDefaults.itemShape(index, 2),
                    icon = {},
                    colors = SegmentedButtonDefaults.colors(
                        activeContainerColor = MaterialTheme.colorScheme.primary,
                        activeContentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    label = { Text(stringResource(label).uppercase(), style = MaterialTheme.typography.labelMedium) }
                )
            }
        }

        if (bySongs) {
            Stepper(
                value = songs.toString(),
                label = stringResource(R.string.tab_songs),
                onLess = { songs = (songs - 1).coerceAtLeast(1) },
                onMore = { songs = (songs + 1).coerceAtMost(MAX_SONGS) }
            )
            Presets(SONG_PRESETS, songs, onSelect = { songs = it }) { it.toString() }
        } else {
            Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                Stepper(
                    value = (minutes / 60).toString(),
                    label = stringResource(R.string.hours),
                    onLess = { if (minutes >= 60) minutes -= 60 },
                    onMore = { if (minutes < MAX_HOURS * 60) minutes += 60 },
                    modifier = Modifier.weight(1f)
                )
                Stepper(
                    value = "%02d".format(minutes % 60),
                    label = stringResource(R.string.minutes_label),
                    onLess = { minutes = (minutes - MINUTE_STEP).coerceAtLeast(MINUTE_STEP) },
                    onMore = { minutes += MINUTE_STEP },
                    modifier = Modifier.weight(1f)
                )
            }
            Presets(MINUTE_PRESETS, minutes, onSelect = { minutes = it }) {
                if (it < 60) "$it min" else "${it / 60} h" + if (it % 60 > 0) " ${it % 60}" else ""
            }
        }

        Button(
            onClick = {
                if (bySongs) manager.startTracks(songs) else manager.startMinutes(minutes)
                onStarted()
            },
            enabled = bySongs || minutes > 0,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
        ) { Text(stringResource(R.string.sleep_start).uppercase()) }
    }
}

@Composable
private fun Stepper(
    value: String,
    label: String,
    onLess: () -> Unit,
    onMore: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onLess) {
            Icon(Icons.Outlined.Remove, contentDescription = stringResource(R.string.less_of, label))
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.widthIn(min = 64.dp)) {
            Text(value, style = MaterialTheme.typography.displaySmall, textAlign = TextAlign.Center, maxLines = 1)
            Text(
                text = label.uppercase(),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
        IconButton(onClick = onMore) {
            Icon(Icons.Outlined.Add, contentDescription = stringResource(R.string.more_of, label))
        }
    }
}

@Composable
private fun Presets(values: List<Int>, selected: Int, onSelect: (Int) -> Unit, label: (Int) -> String) {
    Row(
        modifier = Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        values.forEach { value ->
            FilterChip(
                selected = value == selected,
                onClick = { onSelect(value) },
                label = { Text(label(value).uppercase(), style = MaterialTheme.typography.labelMedium) }
            )
        }
    }
}

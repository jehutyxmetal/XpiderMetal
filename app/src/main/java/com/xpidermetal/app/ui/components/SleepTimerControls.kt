package com.xpidermetal.app.ui.components

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.History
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
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.xpidermetal.app.R
import com.xpidermetal.app.core.model.SleepSettings
import com.xpidermetal.app.core.util.DurationFormatter
import com.xpidermetal.app.data.prefs.AppSettingsRepository
import com.xpidermetal.app.player.SleepTimerManager
import com.xpidermetal.app.player.SleepTimerState
import com.xpidermetal.app.ui.theme.LocalXpiderTokens
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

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

@HiltViewModel
class SleepTimerViewModel @Inject constructor(
    private val manager: SleepTimerManager,
    private val settingsRepository: AppSettingsRepository
) : ViewModel() {
    private val _settings = MutableStateFlow<SleepSettings?>(null)

    /** Null until it is read, so that the numbers don't move by themselves. */
    val settings: StateFlow<SleepSettings?> = _settings.asStateFlow()

    init {
        viewModelScope.launch { _settings.value = settingsRepository.sleepSettings.first() }
    }

    fun change(settings: SleepSettings) {
        _settings.value = settings
        viewModelScope.launch { settingsRepository.setSleepSettings(settings) }
    }

    fun start() {
        val chosen = settings.value ?: return
        if (chosen.bySongs) manager.startTracks(chosen.songs) else manager.startMinutes(chosen.minutes, chosen.finishesSong)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SleepTimerSheet(onStarted: () -> Unit, onOpenHistory: () -> Unit, onDismiss: () -> Unit) {
    val viewModel: SleepTimerViewModel = hiltViewModel()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val chosen = settings ?: return
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ) {
        SleepTimerControls(
            settings = chosen,
            onChange = viewModel::change,
            onStart = {
                viewModel.start()
                onStarted()
            },
            onOpenHistory = onOpenHistory,
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(start = 24.dp, end = 24.dp, bottom = 24.dp)
        )
    }
}

/** Stops the music after some hours and minutes, or after a number of songs. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SleepTimerControls(
    settings: SleepSettings,
    onChange: (SleepSettings) -> Unit,
    onStart: () -> Unit,
    onOpenHistory: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalXpiderTokens.current
    val minutes = settings.minutes
    val songs = settings.songs
    fun setMinutes(value: Int) = onChange(settings.copy(minutes = value.coerceIn(SleepSettings.MINUTE_STEP, SleepSettings.MAX_MINUTES)))
    fun setSongs(value: Int) = onChange(settings.copy(songs = value.coerceIn(1, SleepSettings.MAX_SONGS)))

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(tokens.spaceMd)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = stringResource(R.string.sleep_timer),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.weight(1f)
            )
            TextButton(onClick = onOpenHistory) {
                Icon(Icons.Outlined.History, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.tab_history).uppercase(), style = MaterialTheme.typography.labelMedium)
            }
        }

        Choice(listOf(R.string.sleep_by_time, R.string.sleep_by_songs), if (settings.bySongs) 1 else 0) {
            onChange(settings.copy(bySongs = it == 1))
        }

        if (settings.bySongs) {
            Stepper(
                value = songs.toString(),
                label = stringResource(R.string.tab_songs),
                onLess = { setSongs(songs - 1) },
                onMore = { setSongs(songs + 1) }
            )
            Presets(SONG_PRESETS, songs, onSelect = ::setSongs) { it.toString() }
        } else {
            Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                Stepper(
                    value = (minutes / 60).toString(),
                    label = stringResource(R.string.hours),
                    onLess = { if (minutes >= 60) setMinutes(minutes - 60) },
                    onMore = { if (minutes + 60 <= SleepSettings.MAX_MINUTES) setMinutes(minutes + 60) },
                    modifier = Modifier.weight(1f)
                )
                Stepper(
                    value = "%02d".format(minutes % 60),
                    label = stringResource(R.string.minutes_label),
                    onLess = { setMinutes(minutes - SleepSettings.MINUTE_STEP) },
                    onMore = { setMinutes(minutes + SleepSettings.MINUTE_STEP) },
                    modifier = Modifier.weight(1f)
                )
            }
            Presets(MINUTE_PRESETS, minutes, onSelect = ::setMinutes) {
                if (it < 60) "$it min" else "${it / 60} h" + if (it % 60 > 0) " ${it % 60}" else ""
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(tokens.spaceSm)) {
            Text(
                text = stringResource(R.string.sleep_ending).uppercase(),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (!settings.bySongs) {
                Choice(listOf(R.string.sleep_finish_song, R.string.sleep_cut_song), if (settings.finishesSong) 0 else 1) {
                    onChange(settings.copy(finishesSong = it == 0))
                }
            }
            Text(
                text = stringResource(
                    when {
                        settings.bySongs -> R.string.sleep_songs_desc
                        settings.finishesSong -> R.string.sleep_finish_song_desc
                        else -> R.string.sleep_cut_song_desc
                    }
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Button(
            onClick = onStart,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
        ) { Text(stringResource(R.string.sleep_start).uppercase()) }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Choice(labels: List<Int>, selected: Int, onSelect: (Int) -> Unit) {
    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
        labels.forEachIndexed { index, label ->
            SegmentedButton(
                selected = index == selected,
                onClick = { onSelect(index) },
                shape = SegmentedButtonDefaults.itemShape(index, labels.size),
                icon = {},
                colors = SegmentedButtonDefaults.colors(
                    activeContainerColor = MaterialTheme.colorScheme.primary,
                    activeContentColor = MaterialTheme.colorScheme.onPrimary
                ),
                label = {
                    Text(
                        stringResource(label).uppercase(),
                        style = MaterialTheme.typography.labelMedium,
                        textAlign = TextAlign.Center
                    )
                }
            )
        }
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

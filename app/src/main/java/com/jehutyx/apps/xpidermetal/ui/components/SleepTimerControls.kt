package com.jehutyx.apps.xpidermetal.ui.components

import kotlin.math.roundToInt
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.Role
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.foundation.selection.toggleable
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
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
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
import com.jehutyx.apps.xpidermetal.R
import com.jehutyx.apps.xpidermetal.core.model.SleepSettings
import com.jehutyx.apps.xpidermetal.core.util.DurationFormatter
import com.jehutyx.apps.xpidermetal.data.prefs.AppSettingsRepository
import com.jehutyx.apps.xpidermetal.player.SleepStarter
import com.jehutyx.apps.xpidermetal.player.SleepTimerState
import com.jehutyx.apps.xpidermetal.ui.skin.Button
import com.jehutyx.apps.xpidermetal.ui.skin.FilterChip
import com.jehutyx.apps.xpidermetal.ui.skin.ModalBottomSheet
import com.jehutyx.apps.xpidermetal.ui.skin.Slider
import com.jehutyx.apps.xpidermetal.ui.skin.Switch
import com.jehutyx.apps.xpidermetal.ui.skin.TextButton
import com.jehutyx.apps.xpidermetal.ui.theme.LocalXpiderTokens
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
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
    private val starter: SleepStarter,
    private val settingsRepository: AppSettingsRepository
) : ViewModel() {
    private val _settings = MutableStateFlow<SleepSettings?>(null)

    /** Null until it is read, so that the numbers don't move by themselves. */
    val settings: StateFlow<SleepSettings?> = _settings.asStateFlow()

    init {
        // Its widget changes them too
        viewModelScope.launch { settingsRepository.sleepSettings.collect { _settings.value = it } }
    }

    fun change(settings: SleepSettings) {
        _settings.value = settings
        viewModelScope.launch { settingsRepository.setSleepSettings(settings) }
    }

    fun start(settings: SleepSettings) = starter.start(settings)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SleepTimerSheet(
    onStarted: () -> Unit,
    onOpenHistory: () -> Unit,
    onDismiss: () -> Unit,
    /** The radio has no songs to count or to wait for: only the time is chosen. */
    isBroadcast: Boolean = false
) {
    val viewModel: SleepTimerViewModel = hiltViewModel()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val saved = settings ?: return
    val chosen = if (isBroadcast) saved.copy(bySongs = false, finishesSong = false) else saved
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ) {
        SleepTimerControls(
            settings = chosen,
            isBroadcast = isBroadcast,
            // What was chosen for the music stays as it was
            onChange = { viewModel.change(if (isBroadcast) it.copy(bySongs = saved.bySongs, finishesSong = saved.finishesSong) else it) },
            onStart = {
                viewModel.start(chosen)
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
    isBroadcast: Boolean,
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

        if (!isBroadcast) Choice(listOf(R.string.sleep_by_time, R.string.sleep_by_songs), if (settings.bySongs) 1 else 0) {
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

        if (!isBroadcast) Column(verticalArrangement = Arrangement.spacedBy(tokens.spaceSm)) {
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

        VolumeChoice(settings, onChange)

        Text(
            text = stringResource(R.string.sleep_closes_app),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Button(
            onClick = onStart,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
        ) { Text(stringResource(R.string.sleep_start).uppercase()) }
    }
}

@Composable
private fun VolumeChoice(settings: SleepSettings, onChange: (SleepSettings) -> Unit) {
    // Only written down once the finger is lifted
    var draft by remember(settings.volumePercent) { mutableFloatStateOf(settings.volumePercent.toFloat()) }
    Column {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .toggleable(settings.changesVolume, role = Role.Switch) { onChange(settings.copy(changesVolume = it)) }
                .heightIn(min = 48.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(stringResource(R.string.sleep_volume), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            Switch(checked = settings.changesVolume, onCheckedChange = null)
        }
        if (settings.changesVolume) {
            val label = stringResource(R.string.sleep_volume_value, draft.roundToInt())
            Text(label, style = MaterialTheme.typography.bodyLarge)
            Slider(
                value = draft,
                onValueChange = { draft = it },
                onValueChangeFinished = { onChange(settings.copy(volumePercent = draft.roundToInt())) },
                valueRange = SleepSettings.VOLUMES.first.toFloat()..SleepSettings.VOLUMES.last.toFloat(),
                // From five to five
                steps = 18,
                modifier = Modifier.semantics { contentDescription = label }
            )
        }
        Text(
            text = stringResource(R.string.sleep_volume_desc),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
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
internal fun Stepper(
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

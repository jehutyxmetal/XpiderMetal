package com.jehutyx.apps.xpidermetal.ui.mix

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.jehutyx.apps.xpidermetal.R
import com.jehutyx.apps.xpidermetal.core.model.MixSettings
import com.jehutyx.apps.xpidermetal.core.util.MixOrder
import com.jehutyx.apps.xpidermetal.data.audio.SongAnalysisRepository
import com.jehutyx.apps.xpidermetal.data.prefs.AppSettingsRepository
import com.jehutyx.apps.xpidermetal.data.repository.LibraryRepository
import com.jehutyx.apps.xpidermetal.player.PlayerController
import com.jehutyx.apps.xpidermetal.ui.components.OrderedSongRow
import com.jehutyx.apps.xpidermetal.ui.components.SongChoices
import com.jehutyx.apps.xpidermetal.ui.components.SongPickerSheet
import com.jehutyx.apps.xpidermetal.ui.components.SongSet
import com.jehutyx.apps.xpidermetal.ui.skin.Button
import com.jehutyx.apps.xpidermetal.ui.skin.OutlinedButton
import com.jehutyx.apps.xpidermetal.ui.skin.Slider
import com.jehutyx.apps.xpidermetal.ui.skin.Switch
import com.jehutyx.apps.xpidermetal.ui.skin.TextButton
import com.jehutyx.apps.xpidermetal.ui.skin.TopAppBar
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject
import kotlin.math.roundToInt

@HiltViewModel
class MixViewModel @Inject constructor(
    libraryRepository: LibraryRepository,
    private val songAnalysis: SongAnalysisRepository,
    private val settingsRepository: AppSettingsRepository,
    private val playerController: PlayerController
) : ViewModel() {
    val songs = SongSet()

    val choices: StateFlow<SongChoices> = SongSet.choices(libraryRepository)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SongChoices())

    val features = songAnalysis.features.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    /** Null until it is read. */
    val settings: StateFlow<MixSettings?> = settingsRepository.mixSettings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _ordering = MutableStateFlow<Pair<Int, Int>?>(null)

    /** How many songs are measured, and of how many, while they are put in order. */
    val ordering: StateFlow<Pair<Int, Int>?> = _ordering.asStateFlow()
    private var orderJob: Job? = null

    fun setSettings(settings: MixSettings) {
        viewModelScope.launch { settingsRepository.setMixSettings(settings) }
    }

    fun orderByTempo() {
        if (orderJob?.isActive == true) return
        val tracks = songs.tracks.value
        orderJob = viewModelScope.launch {
            try {
                val tempos = tracks.mapIndexed { index, track ->
                    _ordering.value = index to tracks.size
                    track.id to songAnalysis.featuresOf(track)?.bpm
                }.toMap()
                // The songs can have changed in the meantime
                songs.set(MixOrder.byTempo(songs.tracks.value) { tempos[it.id] })
            } finally {
                _ordering.value = null
            }
        }
    }

    fun start() = playerController.playMix(songs.tracks.value)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MixScreen(viewModel: MixViewModel, onBack: () -> Unit, onOpenNowPlaying: () -> Unit) {
    val tracks by viewModel.songs.tracks.collectAsStateWithLifecycle()
    val choices by viewModel.choices.collectAsStateWithLifecycle()
    val features by viewModel.features.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val ordering by viewModel.ordering.collectAsStateWithLifecycle()
    var showPicker by remember { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxSize().navigationBarsPadding()) {
        TopAppBar(
            title = { Text(stringResource(R.string.mix_title)) },
            navigationIcon = {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = stringResource(R.string.back))
                }
            },
            actions = {
                if (tracks.isNotEmpty()) {
                    TextButton(onClick = { viewModel.songs.set(emptyList()) }) { Text(stringResource(R.string.mix_clear)) }
                }
            }
        )
        LazyColumn(modifier = Modifier.weight(1f)) {
            item {
                Column(modifier = Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    settings?.let { MixOptions(it, viewModel::setSettings) }
                    if (tracks.size < 2) {
                        Text(stringResource(R.string.mix_empty), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { showPicker = true }) { Text(stringResource(R.string.mix_add)) }
                        if (tracks.size > 2) {
                            TextButton(onClick = viewModel::orderByTempo, enabled = ordering == null) {
                                Text(
                                    ordering?.let { (done, total) -> stringResource(R.string.mix_ordering, done, total) }
                                        ?: stringResource(R.string.mix_order)
                                )
                            }
                        }
                    }
                }
            }
            itemsIndexed(tracks, key = { _, track -> track.id }) { index, track ->
                val bpm = features[track.id]?.bpm?.let { stringResource(R.string.mix_bpm, it.roundToInt()) }
                OrderedSongRow(
                    track = track,
                    detail = listOfNotNull(bpm, track.artist).joinToString(" · "),
                    isFirst = index == 0,
                    isLast = index == tracks.lastIndex,
                    onMove = { viewModel.songs.move(track, it) },
                    onRemove = { viewModel.songs.remove(track) }
                )
            }
        }
        Button(
            onClick = {
                viewModel.start()
                onOpenNowPlaying()
            },
            enabled = tracks.size > 1,
            modifier = Modifier.fillMaxWidth().padding(16.dp)
        ) { Text(stringResource(R.string.mix_start)) }
    }

    if (showPicker) {
        SongPickerSheet(
            choices = choices,
            chosen = tracks,
            onDone = {
                viewModel.songs.set(it)
                showPicker = false
            },
            onDismiss = { showPicker = false }
        )
    }
}

@Composable
private fun MixOptions(settings: MixSettings, onChange: (MixSettings) -> Unit) {
    // Its own copy, since the saved one arrives later than the finger
    var seconds by remember { mutableStateOf(settings.fadeSeconds) }
    val label = stringResource(R.string.mix_fade)
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.titleMedium)
        Text(stringResource(R.string.mix_seconds, seconds), style = MaterialTheme.typography.labelMedium)
    }
    Slider(
        value = seconds.toFloat(),
        onValueChange = { seconds = it.roundToInt() },
        onValueChangeFinished = { onChange(settings.copy(fadeSeconds = seconds)) },
        valueRange = MixSettings.FADES.first.toFloat()..MixSettings.FADES.last.toFloat(),
        modifier = Modifier.semantics { contentDescription = label }
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(settings.matchesTempo, role = Role.Switch) { onChange(settings.copy(matchesTempo = it)) }
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 16.dp)) {
            Text(stringResource(R.string.mix_match_tempo), style = MaterialTheme.typography.titleMedium)
            Text(
                stringResource(R.string.mix_match_tempo_desc),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(checked = settings.matchesTempo, onCheckedChange = null)
    }
}

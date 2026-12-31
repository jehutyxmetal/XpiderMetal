package com.jehutyx.apps.xpidermetal.ui.merge

import android.content.Context
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.ContentCut
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.jehutyx.apps.xpidermetal.R
import com.jehutyx.apps.xpidermetal.core.audio.JoinPlan
import com.jehutyx.apps.xpidermetal.core.model.Track
import com.jehutyx.apps.xpidermetal.core.util.DurationFormatter
import com.jehutyx.apps.xpidermetal.data.audio.SongAnalysisRepository
import com.jehutyx.apps.xpidermetal.data.merge.MergeOptions
import com.jehutyx.apps.xpidermetal.data.merge.MergePart
import com.jehutyx.apps.xpidermetal.data.merge.SongMergeManager
import com.jehutyx.apps.xpidermetal.data.merge.SongMergeState
import com.jehutyx.apps.xpidermetal.data.merge.SongSoundReader
import com.jehutyx.apps.xpidermetal.data.repository.LibraryRepository
import com.jehutyx.apps.xpidermetal.player.PlayerController
import com.jehutyx.apps.xpidermetal.ui.components.OrderedSongRow
import com.jehutyx.apps.xpidermetal.ui.components.SongChoices
import com.jehutyx.apps.xpidermetal.ui.components.SongPickerSheet
import com.jehutyx.apps.xpidermetal.ui.components.SongSet
import com.jehutyx.apps.xpidermetal.ui.skin.AlertDialog
import com.jehutyx.apps.xpidermetal.ui.skin.Button
import com.jehutyx.apps.xpidermetal.ui.skin.OutlinedButton
import com.jehutyx.apps.xpidermetal.ui.skin.OutlinedTextField
import com.jehutyx.apps.xpidermetal.ui.skin.Slider
import com.jehutyx.apps.xpidermetal.ui.skin.Switch
import com.jehutyx.apps.xpidermetal.ui.skin.TextButton
import com.jehutyx.apps.xpidermetal.ui.skin.TopAppBar
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@HiltViewModel
class MergeViewModel @Inject constructor(
    @ApplicationContext context: Context,
    libraryRepository: LibraryRepository,
    val manager: SongMergeManager,
    private val sounds: SongSoundReader,
    private val songAnalysis: SongAnalysisRepository,
    private val playerController: PlayerController
) : ViewModel() {
    val songs = SongSet()
    private val clips = ClipPlayer(context)

    /** What is being heard, or got ready to be heard. */
    val playing: StateFlow<String?> = clips.playing
    private val _preparing = MutableStateFlow<Int?>(null)
    val preparing: StateFlow<Int?> = _preparing.asStateFlow()
    private var previewJob: Job? = null

    private val _options = MutableStateFlow(MergeOptions())
    val options: StateFlow<MergeOptions> = _options.asStateFlow()

    private val _cuts = MutableStateFlow<Map<Long, JoinPlan.Cut>>(emptyMap())
    val cuts: StateFlow<Map<Long, JoinPlan.Cut>> = _cuts.asStateFlow()

    fun setOptions(options: MergeOptions) {
        stopListening()
        _options.value = options
    }

    fun setCut(track: Track, cut: JoinPlan.Cut) {
        stopListening()
        _cuts.update { if (cut.isAutomatic) it - track.id else it + (track.id to cut) }
    }

    private fun parts() = songs.tracks.value.map { MergePart(it, _cuts.value[it.id] ?: JoinPlan.Cut()) }

    fun start(title: String) {
        stopListening()
        manager.start(parts(), title, _options.value)
    }

    suspend fun outlineOf(track: Track, bars: Int): FloatArray? = sounds.outlineOf(track, bars)

    /** What is left of a song that the user did not cut. */
    suspend fun automaticRange(track: Track): LongRange =
        JoinPlan.range(JoinPlan.Song(track.durationMs, songAnalysis.featuresOf(track), JoinPlan.Cut(), loudness = null))

    /** The end of the song [index] and the beginning of the next one, as they will be in the new song. */
    fun listenToJoin(index: Int) {
        stopListening()
        _preparing.value = index
        previewJob = viewModelScope.launch {
            try {
                val file = manager.previewOf(parts(), index, _options.value)
                play("join$index", Uri.fromFile(file))
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                clips.stop()
            } finally {
                if (_preparing.value == index) _preparing.value = null
            }
        }
    }

    fun listenTo(track: Track, key: String, fromMs: Long, lengthMs: Long) {
        stopListening()
        play(key, Uri.parse(track.contentUri), fromMs, lengthMs)
    }

    private fun play(key: String, uri: Uri, fromMs: Long = 0L, lengthMs: Long? = null) {
        if (playerController.state.value.isPlaying) playerController.playPause()
        clips.play(key, uri, fromMs, lengthMs)
    }

    fun stopListening() {
        previewJob?.cancel()
        _preparing.value = null
        clips.stop()
    }

    override fun onCleared() = clips.stop()

    /** Only those of the phone: the file has to be there. */
    val choices: StateFlow<SongChoices> = SongSet.choices(libraryRepository) { !it.isStreamed }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SongChoices())
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MergeScreen(viewModel: MergeViewModel, onBack: () -> Unit) {
    val tracks by viewModel.songs.tracks.collectAsStateWithLifecycle()
    val choices by viewModel.choices.collectAsStateWithLifecycle()
    val work by viewModel.manager.state.collectAsStateWithLifecycle()
    var showPicker by remember { mutableStateOf(false) }
    var name by rememberSaveable { mutableStateOf("") }
    val options by viewModel.options.collectAsStateWithLifecycle()
    val cuts by viewModel.cuts.collectAsStateWithLifecycle()
    val playing by viewModel.playing.collectAsStateWithLifecycle()
    val preparing by viewModel.preparing.collectAsStateWithLifecycle()
    var cutting by remember { mutableStateOf<Track?>(null) }
    // Until the user writes one
    val usualName = tracks.take(3).joinToString(" + ") { it.title }

    Column(modifier = Modifier.fillMaxSize().navigationBarsPadding().imePadding()) {
        TopAppBar(
            title = { Text(stringResource(R.string.merge_title)) },
            navigationIcon = {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = stringResource(R.string.back))
                }
            }
        )
        LazyColumn(modifier = Modifier.weight(1f)) {
            item {
                Column(modifier = Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text(stringResource(R.string.merge_name)) },
                        placeholder = { Text(usualName, maxLines = 1) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    val label = stringResource(R.string.merge_fade)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(label, style = MaterialTheme.typography.titleMedium)
                        Text(
                            if (options.fadeSeconds == 0) stringResource(R.string.merge_no_fade) else stringResource(R.string.mix_seconds, options.fadeSeconds),
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                    Slider(
                        value = options.fadeSeconds.toFloat(),
                        onValueChange = { viewModel.setOptions(options.copy(fadeSeconds = it.roundToInt())) },
                        valueRange = 0f..12f,
                        modifier = Modifier.semantics { contentDescription = label }
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .toggleable(options.evensVolume, role = Role.Switch) { viewModel.setOptions(options.copy(evensVolume = it)) }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 16.dp)) {
                            Text(stringResource(R.string.merge_even), style = MaterialTheme.typography.titleMedium)
                            Text(
                                stringResource(R.string.merge_even_desc),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(checked = options.evensVolume, onCheckedChange = null)
                    }
                    Text(
                        stringResource(
                            when {
                                tracks.size < 2 -> R.string.merge_empty
                                options.fadeSeconds == 0 -> R.string.merge_no_fade_desc
                                else -> R.string.merge_fade_desc
                            }
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedButton(onClick = { showPicker = true }) { Text(stringResource(R.string.mix_add)) }
                }
            }
            itemsIndexed(tracks, key = { _, track -> track.id }) { index, track ->
                OrderedSongRow(
                    track = track,
                    detail = cuts[track.id]?.let { cut ->
                        stringResource(R.string.cut_detail, preciseTime(cut.startMs ?: 0L), preciseTime(cut.endMs ?: track.durationMs))
                    } ?: "${track.artist} · ${DurationFormatter.formatMs(track.durationMs)}",
                    isFirst = index == 0,
                    isLast = index == tracks.lastIndex,
                    onMove = { viewModel.songs.move(track, it) },
                    onRemove = { viewModel.songs.remove(track) },
                    extra = {
                        IconButton(onClick = {
                            viewModel.stopListening()
                            cutting = track
                        }) {
                            Icon(
                                Icons.Outlined.ContentCut,
                                contentDescription = stringResource(R.string.cut_title, track.title),
                                tint = if (track.id in cuts) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                )
                if (index < tracks.lastIndex) {
                    JoinRow(
                        isPreparing = preparing == index,
                        isPlaying = playing == "join$index",
                        onListen = { viewModel.listenToJoin(index) },
                        onStop = viewModel::stopListening
                    )
                }
            }
        }
        Button(
            onClick = { viewModel.start(name.trim().ifEmpty { usualName }) },
            enabled = tracks.size > 1 && work !is SongMergeState.Running,
            modifier = Modifier.fillMaxWidth().padding(16.dp)
        ) { Text(stringResource(R.string.merge_start)) }
    }

    if (showPicker) {
        SongPickerSheet(
            choices = choices,
            chosen = tracks,
            onDone = {
                viewModel.stopListening()
                viewModel.songs.set(it)
                showPicker = false
            },
            onDismiss = { showPicker = false }
        )
    }
    cutting?.let { track ->
        val automatic by produceState<LongRange?>(null, track.id) { value = viewModel.automaticRange(track) }
        automatic?.let { range ->
            SongCutSheet(
                track = track,
                cut = cuts[track.id] ?: JoinPlan.Cut(),
                automatic = range,
                outlineOf = viewModel::outlineOf,
                playing = playing,
                onListen = { key, from, length -> viewModel.listenTo(track, key, from, length) },
                onStop = viewModel::stopListening,
                onSave = {
                    viewModel.setCut(track, it)
                    cutting = null
                },
                onDismiss = {
                    viewModel.stopListening()
                    cutting = null
                }
            )
        }
    }
    LifecycleStartEffect(Unit) { onStopOrDispose { viewModel.stopListening() } }
    work?.let { MergeDialog(it, onClose = viewModel.manager::close) }
}

/** Between two songs, to hear how one goes into the other before making the file. */
@Composable
private fun JoinRow(isPreparing: Boolean, isPlaying: Boolean, onListen: () -> Unit, onStop: () -> Unit) {
    TextButton(onClick = if (isPlaying || isPreparing) onStop else onListen, modifier = Modifier.padding(start = 60.dp)) {
        when {
            isPreparing -> CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
            else -> Icon(if (isPlaying) Icons.Outlined.Stop else Icons.Outlined.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
        }
        Spacer(Modifier.width(8.dp))
        Text(
            stringResource(
                when {
                    isPreparing -> R.string.merge_preparing
                    isPlaying -> R.string.merge_stop
                    else -> R.string.merge_listen
                }
            )
        )
    }
}

@Composable
private fun MergeDialog(state: SongMergeState, onClose: () -> Unit) {
    AlertDialog(
        // It is only stopped with its button
        onDismissRequest = { if (state !is SongMergeState.Running) onClose() },
        title = {
            Text(
                stringResource(
                    when (state) {
                        is SongMergeState.Running -> R.string.merge_running
                        is SongMergeState.Done -> R.string.merge_done
                        is SongMergeState.Failed -> R.string.merge_failed
                    }
                )
            )
        },
        text = {
            when (state) {
                is SongMergeState.Running -> LinearProgressIndicator(progress = { state.progress }, modifier = Modifier.fillMaxWidth())
                is SongMergeState.Done -> Text(state.path)
                is SongMergeState.Failed -> Text(state.message)
            }
        },
        confirmButton = {
            TextButton(onClick = onClose) {
                Text(stringResource(if (state is SongMergeState.Running) R.string.lyrics_upload_stop else R.string.close))
            }
        }
    )
}

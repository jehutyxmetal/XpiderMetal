package com.jehutyx.apps.xpidermetal.ui.lyrics

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.jehutyx.apps.xpidermetal.R
import com.jehutyx.apps.xpidermetal.core.model.AiSyncEngine
import com.jehutyx.apps.xpidermetal.core.model.AiSyncSettings
import com.jehutyx.apps.xpidermetal.core.model.LrcLine
import com.jehutyx.apps.xpidermetal.core.model.LrcWord
import com.jehutyx.apps.xpidermetal.core.model.Track
import com.jehutyx.apps.xpidermetal.core.util.AppStrings
import com.jehutyx.apps.xpidermetal.core.util.LrcParser
import com.jehutyx.apps.xpidermetal.core.util.LyricsCues
import com.jehutyx.apps.xpidermetal.core.util.LyricsText
import com.jehutyx.apps.xpidermetal.data.ai.AiLyricsSyncs
import com.jehutyx.apps.xpidermetal.data.lyrics.LyricsRepository
import com.jehutyx.apps.xpidermetal.data.prefs.AppSettingsRepository
import com.jehutyx.apps.xpidermetal.data.repository.LibraryRepository
import com.jehutyx.apps.xpidermetal.player.PlayerController
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class LyricsEditorMode {
    /** Writing or correcting the words. */
    TEXT,

    /** Listening to how they follow the song. */
    LINES,

    /** Pressing a button as each line begins. */
    MARKING
}

data class LyricsEditorUiState(
    val track: Track? = null,
    val isLoading: Boolean = true,
    val mode: LyricsEditorMode = LyricsEditorMode.LINES,
    val lines: List<LrcLine> = emptyList(),
    /** What is being written in [LyricsEditorMode.TEXT]. */
    val text: String = "",
    /** The next line to mark. */
    val cursor: Int = 0,
    val editingLine: Int? = null,
    val editingWords: Int? = null,
    val isTimingShown: Boolean = false,
    val shiftMs: Long = 0L,
    val isAiSyncing: Boolean = false,
    /** The last one that was used. */
    val aiEngine: AiSyncEngine? = null,
    /** An automatic sync was asked for, but the chosen AI is not set up. */
    val isAiMissing: Boolean = false,
    val statusMessage: String? = null,
    val canUndo: Boolean = false
) {
    val isSynced: Boolean get() = lines.any { it.timestampMs >= 0L }
}

@HiltViewModel
class LyricsEditorViewModel @Inject constructor(
    private val libraryRepository: LibraryRepository,
    private val lyricsRepository: LyricsRepository,
    private val aiSyncs: AiLyricsSyncs,
    settingsRepository: AppSettingsRepository,
    val playerController: PlayerController,
    private val saver: LyricsSaver,
    private val strings: AppStrings
) : ViewModel() {

    private val _state = MutableStateFlow(LyricsEditorUiState())
    val state: StateFlow<LyricsEditorUiState> = _state.asStateFlow()

    val aiSettings: StateFlow<AiSyncSettings> =
        settingsRepository.aiSyncSettings.stateIn(viewModelScope, SharingStarted.Eagerly, AiSyncSettings())

    val saving: StateFlow<LyricsSavingState> = saver.state

    private val _saved = Channel<String>(Channel.CONFLATED)

    /** Tells, once, that the lyrics were saved. */
    val saved: Flow<String> = _saved.receiveAsFlow()

    private var aiSyncJob: Job? = null
    private var aiSync: AiLyricsSyncs.Sync? = null
    private var saveJob: Job? = null

    private val undoStack = ArrayDeque<Pair<List<LrcLine>, Int>>()

    fun loadTrack(trackId: Long) {
        viewModelScope.launch {
            val track = libraryRepository.getTrackById(trackId)
            if (track == null) {
                _state.update { it.copy(isLoading = false, statusMessage = strings.get(R.string.editor_track_not_found)) }
                return@launch
            }
            val lines = lyricsRepository.loadLyricsForTrack(track)?.lines.orEmpty()
            undoStack.clear()
            _state.value = LyricsEditorUiState(
                track = track,
                isLoading = false,
                mode = if (lines.isEmpty()) LyricsEditorMode.TEXT else LyricsEditorMode.LINES,
                lines = lines
            )
        }
    }

    // ---- Playback ----

    private fun isPlayingHere(track: Track) = playerController.state.value.currentTrack?.id == track.id

    private fun positionIn(track: Track): Long = if (isPlayingHere(track)) playerController.currentPositionMs() else 0L

    fun playPause() {
        val track = _state.value.track ?: return
        if (isPlayingHere(track)) playerController.playPause() else playerController.playTracks(listOf(track), 0)
    }

    fun seekBy(deltaMs: Long) {
        val track = _state.value.track ?: return
        if (isPlayingHere(track)) playerController.seekTo(positionIn(track) + deltaMs)
    }

    /** Listens to it, to know whether its time is right. */
    fun playLine(index: Int) {
        val current = _state.value
        val track = current.track ?: return
        val startMs = current.lines.getOrNull(index)?.timestampMs?.takeIf { it >= 0L } ?: return
        if (!isPlayingHere(track)) {
            playerController.playTracks(listOf(track), 0)
        } else if (!playerController.state.value.isPlaying) {
            playerController.playPause()
        }
        playerController.seekTo(startMs)
    }

    // ---- Words ----

    fun editText() = _state.update {
        it.copy(mode = LyricsEditorMode.TEXT, text = LyricsText.toPlain(it.lines), statusMessage = null, isTimingShown = false)
    }

    fun updateText(text: String) = _state.update { it.copy(text = text) }

    fun finishText() {
        val current = _state.value
        val lines = LyricsText.apply(current.lines, current.text)
        if (lines != current.lines) change(lines, cursor = 0)
        _state.update { it.copy(mode = if (lines.isEmpty()) LyricsEditorMode.TEXT else LyricsEditorMode.LINES) }
    }

    /** What the back gesture does. False if there is nothing to leave but the editor. */
    fun leaveMode(): Boolean {
        val current = _state.value
        if (current.mode == LyricsEditorMode.LINES || current.lines.isEmpty()) return false
        if (current.mode == LyricsEditorMode.TEXT) finishText() else stopMarking()
        return true
    }

    // ---- By hand ----

    fun startMarking() {
        val current = _state.value
        val track = current.track ?: return
        // The empty lines between verses are not sung
        val lines = current.lines.filter { it.text.isNotBlank() || it.timestampMs >= 0L }
        if (lines.isEmpty()) return
        // It goes on where it was left, or starts over if all of them have a time
        val lastMarked = lines.indexOfLast { it.timestampMs >= 0L }
        val pending = if (lastMarked >= 0) nextSung(lines, lastMarked + 1) else null
        val startMs = if (pending != null) lines[lastMarked].timestampMs else 0L
        _state.update { it.copy(lines = lines, mode = LyricsEditorMode.MARKING, cursor = pending ?: nextSung(lines, 0) ?: 0, statusMessage = null, isTimingShown = false) }
        if (isPlayingHere(track)) {
            if (!playerController.state.value.isPlaying) playerController.playPause()
        } else {
            playerController.playTracks(listOf(track), 0)
        }
        playerController.seekTo(startMs)
    }

    fun stopMarking() = _state.update { it.copy(mode = LyricsEditorMode.LINES) }

    fun setCursor(index: Int) = _state.update { it.copy(cursor = index.coerceIn(0, it.lines.lastIndex.coerceAtLeast(0))) }

    fun markLine() {
        val current = _state.value
        val track = current.track ?: return
        val line = current.lines.getOrNull(current.cursor) ?: return
        val next = nextSung(current.lines, current.cursor + 1)
        change(
            current.lines.toMutableList().also {
                it[current.cursor] = line.copy(timestampMs = positionIn(track), words = emptyList())
            },
            cursor = next ?: current.cursor
        )
        if (next == null) {
            stopMarking()
            _state.update { it.copy(statusMessage = strings.get(R.string.editor_all_marked)) }
        }
    }

    /** Titles such as `[Verse 1]` are not heard, so they are given a time when saving. */
    private fun nextSung(lines: List<LrcLine>, from: Int): Int? =
        (from..lines.lastIndex).firstOrNull { !LyricsCues.isHeading(lines[it].text) }

    fun markMusic() = insertMark(LyricsCues.MUSIC_TEXT)

    fun markGuitarSolo() = insertMark(LyricsCues.GUITAR_SOLO_TEXT)

    private fun insertMark(text: String) {
        val current = _state.value
        val track = current.track ?: return
        val index = current.cursor.coerceIn(0, current.lines.size)
        change(current.lines.toMutableList().also { it.add(index, LrcLine(positionIn(track), text)) }, cursor = index + 1)
    }

    // ---- One line ----

    fun openLine(index: Int?) = _state.update { it.copy(editingLine = index) }

    fun updateLineText(index: Int, text: String) {
        val old = _state.value.lines.getOrNull(index) ?: return
        if (text.trim() == old.text.trim()) return
        change(_state.value.lines.toMutableList().also { it[index] = old.copy(text = text.trim(), words = emptyList()) })
    }

    fun nudgeLine(index: Int, deltaMs: Long) {
        val line = _state.value.lines.getOrNull(index) ?: return
        setLineTime(index, line.timestampMs.coerceAtLeast(0L) + deltaMs)
    }

    fun setLineToNow(index: Int) {
        _state.value.track?.let { setLineTime(index, positionIn(it)) }
    }

    private fun setLineTime(index: Int, timeMs: Long) {
        val old = _state.value.lines.getOrNull(index) ?: return
        val time = timeMs.coerceAtLeast(0L)
        val delta = if (old.timestampMs >= 0L) time - old.timestampMs else 0L
        val words = old.words.map { it.copy(timestampMs = (it.timestampMs + delta).coerceAtLeast(0L)) }
        change(_state.value.lines.toMutableList().also { it[index] = old.copy(timestampMs = time, words = words) })
    }

    /** A new line after this one, halfway to the next, and opens it if there is something to write. */
    fun insertAfter(index: Int, text: String = "") {
        val lines = _state.value.lines
        val start = lines.getOrNull(index)?.timestampMs ?: -1L
        val next = lines.getOrNull(index + 1)?.timestampMs?.takeIf { it > start }
        val time = if (start < 0L) -1L else if (next != null) (start + next) / 2 else start + 2_000L
        change(lines.toMutableList().also { it.add(index + 1, LrcLine(time, text)) })
        _state.update { it.copy(editingLine = (index + 1).takeIf { text.isEmpty() }) }
    }

    fun insertMusicAfter(index: Int) = insertAfter(index, LyricsCues.MUSIC_TEXT)

    fun insertGuitarSoloAfter(index: Int) = insertAfter(index, LyricsCues.GUITAR_SOLO_TEXT)

    fun deleteLine(index: Int) {
        if (index !in _state.value.lines.indices) return
        _state.update { it.copy(editingLine = null) }
        change(_state.value.lines.toMutableList().also { it.removeAt(index) })
    }

    fun openWords(index: Int) {
        val lines = _state.value.lines
        val line = lines.getOrNull(index) ?: return
        if (line.words.isEmpty()) {
            val next = lines.getOrNull(index + 1)?.timestampMs?.takeIf { it > line.timestampMs }
            change(lines.toMutableList().also { it[index] = LrcParser.interpolateWordTimestamps(line, next) })
        }
        _state.update { it.copy(editingLine = null, editingWords = index) }
    }

    fun closeWords() = _state.update { it.copy(editingWords = null) }

    fun updateWords(index: Int, words: List<LrcWord>) {
        val old = _state.value.lines.getOrNull(index) ?: return
        val time = words.firstOrNull()?.timestampMs ?: old.timestampMs
        change(_state.value.lines.toMutableList().also { it[index] = old.copy(timestampMs = time, words = words) })
        closeWords()
    }

    // ---- All of them ----

    fun showTiming(isShown: Boolean) = _state.update { it.copy(isTimingShown = isShown) }

    fun shiftAll(deltaMs: Long) {
        change(LrcParser.shiftOffset(_state.value.lines, deltaMs))
        _state.update { it.copy(shiftMs = it.shiftMs + deltaMs) }
    }

    /** Those of a file, in place of the ones that there are. It can be undone. */
    fun load(lines: List<LrcLine>) {
        change(lines, cursor = 0)
        _state.update {
            it.copy(
                mode = LyricsEditorMode.LINES, text = "", shiftMs = 0L, isTimingShown = false,
                statusMessage = strings.get(R.string.lyrics_file_loaded)
            )
        }
    }

    fun removeTimes() {
        change(_state.value.lines.map { LrcLine(timestampMs = -1L, text = it.text) }, cursor = 0)
        _state.update { it.copy(shiftMs = 0L, isTimingShown = false) }
    }

    /** While marking, the song also goes back, to have time to try again. */
    fun undo() {
        val (lines, cursor) = undoStack.removeLastOrNull() ?: return
        _state.update { it.copy(lines = lines, cursor = cursor, canUndo = undoStack.isNotEmpty(), editingLine = null) }
        if (_state.value.mode == LyricsEditorMode.MARKING) seekBy(-UNDO_REWIND_MS)
    }

    private fun change(lines: List<LrcLine>, cursor: Int = _state.value.cursor) {
        val current = _state.value
        if (undoStack.size >= 40) undoStack.removeFirst()
        undoStack.addLast(current.lines to current.cursor)
        _state.update { it.copy(lines = lines, cursor = cursor.coerceIn(0, lines.lastIndex.coerceAtLeast(0)), canUndo = true) }
    }

    // ---- Saving ----

    fun save() {
        if (_state.value.mode == LyricsEditorMode.TEXT) finishText()
        val current = _state.value
        val track = current.track ?: return
        if (saveJob?.isActive == true) return
        val content = LrcParser.serialize(LyricsText.fillTimes(current.lines, track.durationMs), synced = current.isSynced)
        if (content.isBlank()) {
            _state.update { it.copy(statusMessage = strings.get(R.string.editor_nothing_to_save)) }
            return
        }
        saveJob = viewModelScope.launch {
            val error = saver.save(track, content)
            _state.update { it.copy(statusMessage = error) }
            if (error == null) _saved.trySend(strings.get(R.string.lyrics_saved))
        }
    }

    fun cancelSave() {
        saveJob?.cancel()
    }

    // ---- With AI ----

    fun dismissAiMissing() = _state.update { it.copy(isAiMissing = false) }

    fun syncWithAi() {
        if (!aiSettings.value.isReady) return _state.update { it.copy(isAiMissing = true) }
        val engine = aiSettings.value.preferredEngine
        if (_state.value.mode == LyricsEditorMode.TEXT) finishText()
        val current = _state.value
        val track = current.track ?: return
        if (current.isAiSyncing) return
        _state.update {
            it.copy(isAiSyncing = true, aiEngine = engine, statusMessage = null, isTimingShown = false)
        }
        aiSyncJob = viewModelScope.launch {
            val sync = aiSyncs.start(track, LrcParser.serialize(current.lines, synced = false), engine)
            aiSync = sync
            // Null if it was stopped from the list of tasks
            val result = sync.await()
            aiSync = null
            if (result == null) {
                _state.update { it.copy(isAiSyncing = false) }
                return@launch
            }
            result.onSuccess { synced ->
                change(synced.lines, cursor = 0)
                _state.update {
                    it.copy(
                        isAiSyncing = false,
                        mode = LyricsEditorMode.LINES,
                        shiftMs = 0L,
                        statusMessage = listOfNotNull(
                            strings.get(R.string.editor_ai_done),
                            synced.usage?.let { used -> strings.get(R.string.gemini_tokens_used, used.total, used.input, used.output) }
                        ).joinToString("\n")
                    )
                }
            }.onFailure { error ->
                _state.update {
                    it.copy(isAiSyncing = false, statusMessage = error.localizedMessage ?: strings.get(R.string.editor_ai_error))
                }
            }
        }
    }

    /** The song will have the times when they are ready. False if they already are, and only have to be saved. */
    fun leaveAiSyncInBackground(): Boolean {
        if (aiSync?.saveWhenReady() != true) return false
        aiSync = null
        aiSyncJob?.cancel()
        _state.update { it.copy(isAiSyncing = false) }
        return true
    }

    override fun onCleared() {
        // Nobody is left to receive it
        aiSync?.stop()
    }

    fun cancelAiSync() {
        aiSyncJob?.cancel()
        aiSync?.stop()
        aiSync = null
        _state.update { it.copy(isAiSyncing = false) }
    }

    private companion object {
        const val UNDO_REWIND_MS = 2_000L
    }
}

package com.xpidermetal.app.ui.lyrics

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.xpidermetal.app.R
import com.xpidermetal.app.core.model.AiSyncEngine
import com.xpidermetal.app.core.model.AiSyncSettings
import com.xpidermetal.app.core.model.LrcLine
import com.xpidermetal.app.core.model.LrcWord
import com.xpidermetal.app.core.model.LyricsSaveTarget
import com.xpidermetal.app.core.model.LyricsSourceType
import com.xpidermetal.app.core.model.Track
import com.xpidermetal.app.core.util.AppStrings
import com.xpidermetal.app.core.util.LrcParser
import com.xpidermetal.app.data.ai.AiLyricsSyncService
import com.xpidermetal.app.data.lyrics.LyricsRepository
import com.xpidermetal.app.data.lyrics.LyricsSaveResult
import com.xpidermetal.app.data.prefs.AppSettingsRepository
import com.xpidermetal.app.data.repository.LibraryRepository
import com.xpidermetal.app.player.PlayerController
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class LyricsEditorTab {
    TAP_TO_SYNC,
    LINES,
    RAW_TEXT
}

data class LyricsEditorUiState(
    val track: Track? = null,
    val isLoading: Boolean = false,
    val selectedTab: LyricsEditorTab = LyricsEditorTab.TAP_TO_SYNC,
    val lines: List<LrcLine> = emptyList(),
    val rawText: String = "",
    val tapCursorIndex: Int = 0,
    val totalOffsetAppliedMs: Long = 0L,
    val editingEnhancedLineIndex: Int? = null,
    val showAiSyncDialog: Boolean = false,
    val isAiSyncing: Boolean = false,
    val pendingSaveContent: String? = null,
    val isSaving: Boolean = false,
    val statusMessage: String? = null,
    val needsSafFolderPath: String? = null,
    val canUndo: Boolean = false
) {
    val hasAnySyncedTimestamps: Boolean
        get() = lines.any { it.timestampMs >= 0L }
}

@HiltViewModel
class LyricsEditorViewModel @Inject constructor(
    private val libraryRepository: LibraryRepository,
    private val lyricsRepository: LyricsRepository,
    private val aiLyricsSyncService: AiLyricsSyncService,
    settingsRepository: AppSettingsRepository,
    val playerController: PlayerController,
    private val strings: AppStrings
) : ViewModel() {

    private val _state = MutableStateFlow(LyricsEditorUiState())
    val state: StateFlow<LyricsEditorUiState> = _state.asStateFlow()

    val aiSettings: StateFlow<AiSyncSettings> = settingsRepository.aiSyncSettings.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = AiSyncSettings()
    )

    private val undoStack = ArrayDeque<Pair<List<LrcLine>, Int>>()

    fun loadTrack(trackId: Long) {
        viewModelScope.launch {
            _state.update { it.copy(isLoading = true, statusMessage = null, needsSafFolderPath = null) }
            val track = libraryRepository.getTrackById(trackId)
            if (track == null) {
                _state.update { it.copy(isLoading = false, statusMessage = strings.get(R.string.editor_track_not_found)) }
                return@launch
            }
            val loaded = lyricsRepository.loadLyricsForTrack(track)
            val lines = loaded?.lines.orEmpty()
            val raw = loaded?.rawText.orEmpty()
            undoStack.clear()

            _state.value = LyricsEditorUiState(
                track = track,
                isLoading = false,
                selectedTab = if (lines.isEmpty()) LyricsEditorTab.RAW_TEXT else LyricsEditorTab.TAP_TO_SYNC,
                lines = lines,
                rawText = raw,
                tapCursorIndex = 0
            )
        }
    }

    fun selectTab(tab: LyricsEditorTab) {
        val current = _state.value
        if (current.selectedTab == LyricsEditorTab.RAW_TEXT && tab != LyricsEditorTab.RAW_TEXT) {
            applyRawTextToLinesInternal(current.rawText)
        }
        val refreshed = _state.value
        val serialized = if (tab == LyricsEditorTab.RAW_TEXT) {
            LrcParser.serialize(refreshed.lines, synced = refreshed.hasAnySyncedTimestamps)
        } else {
            refreshed.rawText
        }
        _state.update { it.copy(selectedTab = tab, rawText = serialized) }
    }

    // ---- Playback helpers inside Editor ----

    fun ensurePlayingThisTrack() {
        val track = _state.value.track ?: return
        val pb = playerController.state.value
        if (pb.currentTrack?.id != track.id) {
            playerController.playTracks(listOf(track), 0)
        } else {
            playerController.playPause()
        }
    }

    fun seekDelta(deltaMs: Long) {
        val track = _state.value.track ?: return
        val pb = playerController.state.value
        if (pb.currentTrack?.id != track.id) {
            playerController.playTracks(listOf(track), 0)
            return
        }
        val target = (playerController.currentPositionMs() + deltaMs).coerceIn(0L, pb.durationMs.coerceAtLeast(track.durationMs))
        playerController.seekTo(target)
    }

    private fun positionIn(track: Track): Long =
        if (playerController.state.value.currentTrack?.id == track.id) playerController.currentPositionMs() else 0L

    fun seekToLine(index: Int) {
        val line = _state.value.lines.getOrNull(index) ?: return
        val track = _state.value.track ?: return
        if (playerController.state.value.currentTrack?.id != track.id) {
            playerController.playTracks(listOf(track), 0)
        }
        if (line.timestampMs >= 0L) {
            playerController.seekTo(line.timestampMs)
        }
    }

    // ---- Tap-to-Sync manual stamping ----

    fun setTapCursor(index: Int) {
        val maxIdx = _state.value.lines.lastIndex.coerceAtLeast(0)
        _state.update { it.copy(tapCursorIndex = index.coerceIn(0, maxIdx)) }
    }

    fun stampCurrentTapLine() {
        val current = _state.value
        val lines = current.lines
        if (lines.isEmpty() || current.tapCursorIndex !in lines.indices) return

        val track = current.track ?: return
        val nowMs = positionIn(track)

        pushUndo(lines, current.tapCursorIndex)

        val updated = lines.toMutableList()
        val old = updated[current.tapCursorIndex]
        updated[current.tapCursorIndex] = old.copy(timestampMs = nowMs, words = emptyList())
        val nextCursor = (current.tapCursorIndex + 1).coerceAtMost(updated.lastIndex)

        _state.update {
            it.copy(
                lines = updated,
                tapCursorIndex = nextCursor,
                rawText = LrcParser.serialize(updated, synced = true),
                canUndo = undoStack.isNotEmpty()
            )
        }
    }

    fun insertInstrumentalBreakAtTap() {
        val current = _state.value
        val track = current.track ?: return
        val nowMs = positionIn(track)

        pushUndo(current.lines, current.tapCursorIndex)
        val insertIdx = current.tapCursorIndex.coerceIn(0, current.lines.size)
        val updated = current.lines.toMutableList()
        updated.add(insertIdx, LrcLine(timestampMs = nowMs, text = "♪"))

        _state.update {
            it.copy(
                lines = updated,
                tapCursorIndex = (insertIdx + 1).coerceAtMost(updated.lastIndex),
                rawText = LrcParser.serialize(updated, synced = true),
                canUndo = undoStack.isNotEmpty()
            )
        }
    }

    fun undoLastAction(rewindAudioMs: Long = 0L) {
        val prev = undoStack.removeLastOrNull() ?: return
        _state.update {
            it.copy(
                lines = prev.first,
                tapCursorIndex = prev.second,
                rawText = LrcParser.serialize(prev.first, synced = prev.first.any { l -> l.timestampMs >= 0L }),
                canUndo = undoStack.isNotEmpty()
            )
        }
        if (rewindAudioMs > 0L) {
            seekDelta(-rewindAudioMs)
        }
    }

    fun clearAllTimestamps() {
        val current = _state.value
        if (current.lines.isEmpty()) return
        pushUndo(current.lines, current.tapCursorIndex)
        val stripped = current.lines.map { LrcLine(timestampMs = -1L, text = it.text) }
        _state.update {
            it.copy(
                lines = stripped,
                tapCursorIndex = 0,
                totalOffsetAppliedMs = 0L,
                rawText = LrcParser.serialize(stripped, synced = false),
                canUndo = undoStack.isNotEmpty()
            )
        }
    }

    // ---- Global Offset Shifting (±100ms, ±500ms, ±1s) ----

    fun shiftGlobalOffset(deltaMs: Long) {
        val current = _state.value
        if (!current.hasAnySyncedTimestamps) return
        pushUndo(current.lines, current.tapCursorIndex)
        val shifted = LrcParser.shiftOffset(current.lines, deltaMs)
        _state.update {
            it.copy(
                lines = shifted,
                totalOffsetAppliedMs = it.totalOffsetAppliedMs + deltaMs,
                rawText = LrcParser.serialize(shifted, synced = true),
                canUndo = undoStack.isNotEmpty()
            )
        }
    }

    // ---- Line-by-line editing ----

    fun updateLineText(index: Int, newText: String) {
        val current = _state.value
        if (index !in current.lines.indices) return
        val updated = current.lines.toMutableList()
        val old = updated[index]
        // Clear stale word timings if word count changed
        val words = if (old.words.isNotEmpty() && newText.trim() != old.text.trim()) emptyList() else old.words
        updated[index] = old.copy(text = newText, words = words)
        _state.update { it.copy(lines = updated) }
    }

    fun updateLineTimestamp(index: Int, newTimestampMs: Long) {
        val current = _state.value
        if (index !in current.lines.indices) return
        pushUndo(current.lines, current.tapCursorIndex)
        val updated = current.lines.toMutableList()
        val old = updated[index]
        val delta = if (old.timestampMs >= 0L) newTimestampMs - old.timestampMs else 0L
        val shiftedWords = old.words.map { w -> w.copy(timestampMs = (w.timestampMs + delta).coerceAtLeast(0L)) }
        updated[index] = old.copy(timestampMs = newTimestampMs.coerceAtLeast(0L), words = shiftedWords)
        _state.update { it.copy(lines = updated, canUndo = undoStack.isNotEmpty()) }
    }

    fun nudgeLineTimestamp(index: Int, deltaMs: Long) {
        val line = _state.value.lines.getOrNull(index) ?: return
        val base = if (line.timestampMs >= 0L) line.timestampMs else 0L
        updateLineTimestamp(index, (base + deltaMs).coerceAtLeast(0L))
    }

    fun stampLineToCurrentPosition(index: Int) {
        val track = _state.value.track ?: return
        val nowMs = positionIn(track)
        updateLineTimestamp(index, nowMs)
    }

    fun insertLineAfter(index: Int) {
        val current = _state.value
        pushUndo(current.lines, current.tapCursorIndex)
        val updated = current.lines.toMutableList()
        val insertPos = (index + 1).coerceIn(0, updated.size)
        val prevTs = updated.getOrNull(index)?.timestampMs ?: -1L
        val suggestedTs = if (prevTs >= 0L) prevTs + 1000L else -1L
        updated.add(insertPos, LrcLine(timestampMs = suggestedTs, text = ""))
        _state.update { it.copy(lines = updated, canUndo = undoStack.isNotEmpty()) }
    }

    fun deleteLine(index: Int) {
        val current = _state.value
        if (index !in current.lines.indices) return
        pushUndo(current.lines, current.tapCursorIndex)
        val updated = current.lines.toMutableList().apply { removeAt(index) }
        _state.update {
            it.copy(
                lines = updated,
                tapCursorIndex = it.tapCursorIndex.coerceAtMost(updated.lastIndex.coerceAtLeast(0)),
                canUndo = undoStack.isNotEmpty()
            )
        }
    }

    // ---- Enhanced LRC (word-by-word) editing ----

    fun openEnhancedWordEditor(lineIndex: Int) {
        val current = _state.value
        val line = current.lines.getOrNull(lineIndex) ?: return
        if (line.timestampMs < 0L || line.text.isBlank()) {
            _state.update { it.copy(statusMessage = strings.get(R.string.editor_needs_timestamp)) }
            return
        }
        val updated = current.lines.toMutableList()
        if (line.words.isEmpty()) {
            val nextTs = current.lines.getOrNull(lineIndex + 1)?.timestampMs?.takeIf { it > line.timestampMs }
            updated[lineIndex] = LrcParser.interpolateWordTimestamps(line, nextTs)
        }
        _state.update {
            it.copy(
                lines = updated,
                editingEnhancedLineIndex = lineIndex
            )
        }
    }

    fun closeEnhancedWordEditor() {
        _state.update { it.copy(editingEnhancedLineIndex = null) }
    }

    fun updateEnhancedWords(lineIndex: Int, words: List<LrcWord>) {
        val current = _state.value
        if (lineIndex !in current.lines.indices) return
        pushUndo(current.lines, current.tapCursorIndex)
        val updated = current.lines.toMutableList()
        val old = updated[lineIndex]
        val combinedText = words.joinToString(" ") { it.text }.trim().ifBlank { old.text }
        val firstTs = words.firstOrNull()?.timestampMs ?: old.timestampMs
        updated[lineIndex] = old.copy(timestampMs = firstTs, text = combinedText, words = words)
        _state.update {
            it.copy(
                lines = updated,
                editingEnhancedLineIndex = null,
                rawText = LrcParser.serialize(updated, synced = true),
                canUndo = undoStack.isNotEmpty()
            )
        }
    }

    // ---- Raw Text Editing ----

    fun updateRawText(raw: String) {
        _state.update { it.copy(rawText = raw) }
    }

    fun applyRawTextToLines() {
        applyRawTextToLinesInternal(_state.value.rawText)
        _state.update { it.copy(statusMessage = strings.get(R.string.editor_lines_updated)) }
    }

    fun stripTimestampsFromRaw() {
        val stripped = LrcParser.stripTimestamps(_state.value.rawText)
        applyRawTextToLinesInternal(stripped)
        _state.update { it.copy(rawText = stripped, statusMessage = strings.get(R.string.editor_times_removed)) }
    }

    private fun applyRawTextToLinesInternal(raw: String) {
        val parsed = LrcParser.parse(raw, LyricsSourceType.LOCAL_LRC)
        pushUndo(_state.value.lines, _state.value.tapCursorIndex)
        _state.update {
            it.copy(
                lines = parsed.lines,
                tapCursorIndex = 0,
                canUndo = undoStack.isNotEmpty()
            )
        }
    }

    // ---- Save Flow ----

    fun requestSave() {
        val current = _state.value
        val content = if (current.selectedTab == LyricsEditorTab.RAW_TEXT) {
            current.rawText.trim()
        } else {
            LrcParser.serialize(current.lines, synced = current.hasAnySyncedTimestamps)
        }
        if (content.isBlank()) {
            _state.update { it.copy(statusMessage = strings.get(R.string.editor_nothing_to_save)) }
            return
        }
        _state.update { it.copy(pendingSaveContent = content, statusMessage = null, needsSafFolderPath = null) }
    }

    fun cancelSave() {
        _state.update { it.copy(pendingSaveContent = null) }
    }

    fun confirmSave(target: LyricsSaveTarget) {
        val current = _state.value
        val track = current.track ?: return
        val content = current.pendingSaveContent ?: return

        viewModelScope.launch {
            _state.update { it.copy(isSaving = true, pendingSaveContent = null) }
            when (val res = lyricsRepository.saveLyrics(track, content, target)) {
                is LyricsSaveResult.Success -> {
                    val refreshed = libraryRepository.getTrackById(track.id) ?: track
                    _state.update {
                        it.copy(
                            track = refreshed,
                            isSaving = false,
                            totalOffsetAppliedMs = 0L,
                            needsSafFolderPath = null,
                            statusMessage = when (target) {
                                LyricsSaveTarget.LRC_FILE -> strings.get(R.string.saved_lrc)
                                LyricsSaveTarget.EMBED_AUDIO -> strings.get(R.string.saved_embedded, track.format.displayLabel)
                                LyricsSaveTarget.BOTH -> strings.get(R.string.saved_both, track.format.displayLabel)
                            }
                        )
                    }
                }
                is LyricsSaveResult.NeedsSafPermission -> {
                    _state.update {
                        it.copy(
                            isSaving = false,
                            pendingSaveContent = content,
                            needsSafFolderPath = res.folderPath,
                            statusMessage = strings.get(R.string.saf_needed_to_save, res.folderPath)
                        )
                    }
                }
                is LyricsSaveResult.Error -> {
                    _state.update { it.copy(isSaving = false, statusMessage = res.message) }
                }
            }
        }
    }

    fun openAiSyncDialog() {
        _state.update { it.copy(showAiSyncDialog = true, statusMessage = null) }
    }

    fun dismissAiSyncDialog() {
        _state.update { it.copy(showAiSyncDialog = false) }
    }

    fun runAiAutoSync(engine: AiSyncEngine) {
        val current = _state.value
        val track = current.track ?: return
        if (current.isAiSyncing) return

        val knownText = if (current.selectedTab == LyricsEditorTab.RAW_TEXT && current.rawText.isNotBlank()) {
            current.rawText
        } else {
            LrcParser.serialize(current.lines, synced = false)
        }

        viewModelScope.launch {
            _state.update {
                it.copy(
                    showAiSyncDialog = false,
                    isAiSyncing = true,
                    statusMessage = strings.get(R.string.editor_ai_running, strings.get(engine.nameRes))
                )
            }

            val result = aiLyricsSyncService.autoSync(
                track = track,
                knownPlainLyrics = knownText,
                overrideEngine = engine
            )

            result.onSuccess { syncRes ->
                pushUndo(current.lines, current.tapCursorIndex)
                val serialized = LrcParser.serialize(syncRes.lines, synced = true)
                _state.update {
                    it.copy(
                        isAiSyncing = false,
                        lines = syncRes.lines,
                        rawText = serialized,
                        selectedTab = LyricsEditorTab.LINES,
                        tapCursorIndex = 0,
                        totalOffsetAppliedMs = 0L,
                        canUndo = undoStack.isNotEmpty(),
                        statusMessage = syncRes.note
                    )
                }
            }.onFailure { err ->
                _state.update {
                    it.copy(
                        isAiSyncing = false,
                        statusMessage = err.localizedMessage ?: strings.get(R.string.editor_ai_error)
                    )
                }
            }
        }
    }

    private fun pushUndo(lines: List<LrcLine>, cursor: Int) {
        if (undoStack.size >= 40) undoStack.removeFirst()
        undoStack.addLast(lines to cursor)
    }
}

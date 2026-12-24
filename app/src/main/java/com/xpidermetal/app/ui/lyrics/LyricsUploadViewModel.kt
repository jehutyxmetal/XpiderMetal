package com.xpidermetal.app.ui.lyrics

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.xpidermetal.app.R
import com.xpidermetal.app.core.model.Track
import com.xpidermetal.app.core.util.AppStrings
import com.xpidermetal.app.data.jellyfin.JellyfinException
import com.xpidermetal.app.data.jellyfin.JellyfinFailure
import com.xpidermetal.app.data.jellyfin.JellyfinLyricsLostException
import com.xpidermetal.app.data.jellyfin.JellyfinLyricsRepository
import com.xpidermetal.app.data.jellyfin.JellyfinRepository
import com.xpidermetal.app.data.jellyfin.LyricsUpload
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import javax.inject.Inject

enum class LyricsUploadStep { CHECKING, REVIEW, UPLOADING, DONE }

enum class LyricsUploadOutcome {
    /** The server has none. */
    NEW,

    /** The server has other lyrics: the user decides. */
    CONFLICT,
    SAME,
    NO_LYRICS,
    UPLOADING,
    UPLOADED,
    KEPT,
    NOT_SENT,
    ERROR
}

data class LyricsUploadRow(
    val key: String,
    val track: Track,
    val outcome: LyricsUploadOutcome,
    val upload: LyricsUpload? = null,
    val mustReplace: Boolean = false,
    val error: String = ""
) {
    val isPending: Boolean
        get() = outcome == LyricsUploadOutcome.NEW || (outcome == LyricsUploadOutcome.CONFLICT && mustReplace)
}

data class LyricsUploadUiState(
    val step: LyricsUploadStep = LyricsUploadStep.CHECKING,
    /** How many were chosen that Jellyfin doesn't have. */
    val missingSongs: Int = 0,
    val rows: List<LyricsUploadRow> = emptyList(),
    /** Why it could not start, or had to stop. */
    val error: String? = null
) {
    val conflicts: List<LyricsUploadRow> get() = rows.filter { it.outcome == LyricsUploadOutcome.CONFLICT }
}

internal fun describeUploadFailure(e: JellyfinException, strings: AppStrings): String = when (e.failure) {
    JellyfinFailure.UNREACHABLE -> strings.get(R.string.play_error_network)
    JellyfinFailure.SIGNED_OUT -> strings.get(R.string.jellyfin_error_signed_out)
    JellyfinFailure.NOT_ALLOWED -> strings.get(R.string.lyrics_upload_not_allowed)
    else -> strings.get(R.string.jellyfin_error_server, e.detail.ifEmpty { e.failure.name })
}

@HiltViewModel
class LyricsUploadViewModel @Inject constructor(
    private val repository: JellyfinLyricsRepository,
    private val jellyfinRepository: JellyfinRepository,
    private val strings: AppStrings
) : ViewModel() {
    private val _state = MutableStateFlow<LyricsUploadUiState?>(null)

    /** Null while nothing is being uploaded. */
    val state: StateFlow<LyricsUploadUiState?> = _state.asStateFlow()

    private var job: Job? = null

    /** Looks at what the server has, and asks before replacing anything. */
    fun open(tracks: List<Track>) {
        if (_state.value != null) return
        val shared = tracks.filter { !it.isRemote && it.isInJellyfin }
        _state.value = LyricsUploadUiState(missingSongs = tracks.size - shared.size)
        job = viewModelScope.launch {
            val rows = try {
                check(shared)
            } catch (e: JellyfinException) {
                _state.update { it?.copy(step = LyricsUploadStep.DONE, error = describe(e)) }
                return@launch
            }
            _state.update { it?.copy(step = LyricsUploadStep.REVIEW, rows = rows) }
            when {
                rows.none { it.isPending || it.outcome == LyricsUploadOutcome.CONFLICT } ->
                    _state.update { it?.copy(step = LyricsUploadStep.DONE) }
                // The user just asked for this very song
                rows.size == 1 && rows.single().isPending -> send()
            }
        }
    }

    fun setReplace(key: String, mustReplace: Boolean) = updateRows { row ->
        if (row.key == key) row.copy(mustReplace = mustReplace) else row
    }

    fun setReplaceAll(mustReplace: Boolean) = updateRows { it.copy(mustReplace = mustReplace) }

    fun start() {
        if (_state.value?.step != LyricsUploadStep.REVIEW) return
        job = viewModelScope.launch { send() }
    }

    /** While uploading, the song that is on its way is finished first. */
    fun dismiss() {
        job?.cancel()
        _state.value = null
    }

    private suspend fun check(tracks: List<Track>): List<LyricsUploadRow> = coroutineScope {
        val permits = Semaphore(PARALLEL_CHECKS)
        tracks.map { track -> async { permits.withPermit { rowsOf(track) } } }.awaitAll().flatten()
    }

    private suspend fun rowsOf(track: Track): List<LyricsUploadRow> {
        val uploads = repository.prepare(track)
            ?: return listOf(LyricsUploadRow("${track.id}", track, LyricsUploadOutcome.NO_LYRICS))
        return uploads.map { upload ->
            val outcome = when {
                upload.remote == null -> LyricsUploadOutcome.NEW
                upload.isSame -> LyricsUploadOutcome.SAME
                else -> LyricsUploadOutcome.CONFLICT
            }
            LyricsUploadRow("${track.id}/${upload.itemId}", track, outcome, upload)
        }
    }

    private suspend fun send() = coroutineScope {
        val rows = _state.value?.rows ?: return@coroutineScope
        val pending = rows.filter { it.isPending }
        updateRows { row ->
            if (row.outcome == LyricsUploadOutcome.CONFLICT && !row.mustReplace) row.copy(outcome = LyricsUploadOutcome.KEPT) else row
        }
        _state.update { it?.copy(step = LyricsUploadStep.UPLOADING) }
        var stop: String? = null
        for (row in pending) {
            ensureActive()
            if (stop != null) {
                setOutcome(row.key, LyricsUploadOutcome.NOT_SENT)
                continue
            }
            setOutcome(row.key, LyricsUploadOutcome.UPLOADING)
            try {
                val isUploaded = repository.upload(row.upload!!)
                setOutcome(row.key, if (isUploaded) LyricsUploadOutcome.UPLOADED else LyricsUploadOutcome.KEPT)
            } catch (e: JellyfinException) {
                setOutcome(row.key, LyricsUploadOutcome.ERROR, describe(e))
                // The rest would fail in the same way
                if (e.failure != JellyfinFailure.SERVER_ERROR) stop = describe(e)
                if (e.failure == JellyfinFailure.NOT_ALLOWED) refreshPermissions()
            } catch (e: JellyfinLyricsLostException) {
                stop = strings.get(R.string.lyrics_upload_lost)
                setOutcome(row.key, LyricsUploadOutcome.ERROR, stop)
            }
        }
        _state.update { it?.copy(step = LyricsUploadStep.DONE, error = stop) }
    }

    /** So that the app stops offering it. */
    private fun refreshPermissions() {
        viewModelScope.launch {
            try {
                jellyfinRepository.refresh()
            } catch (_: JellyfinException) {
            }
        }
    }

    private fun setOutcome(key: String, outcome: LyricsUploadOutcome, error: String = "") = updateRows { row ->
        if (row.key == key) row.copy(outcome = outcome, error = error) else row
    }

    private fun updateRows(change: (LyricsUploadRow) -> LyricsUploadRow) {
        _state.update { state -> state?.copy(rows = state.rows.map(change)) }
    }

    private fun describe(e: JellyfinException): String = describeUploadFailure(e, strings)

    private companion object {
        const val PARALLEL_CHECKS = 4
    }
}

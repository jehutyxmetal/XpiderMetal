package com.jehutyx.apps.xpidermetal.data.upload

import com.jehutyx.apps.xpidermetal.R
import com.jehutyx.apps.xpidermetal.core.model.Track
import com.jehutyx.apps.xpidermetal.core.util.AppStrings
import com.jehutyx.apps.xpidermetal.data.jellyfin.JellyfinException
import com.jehutyx.apps.xpidermetal.data.jellyfin.JellyfinFailure
import com.jehutyx.apps.xpidermetal.data.jellyfin.JellyfinLyricsLostException
import com.jehutyx.apps.xpidermetal.data.jellyfin.JellyfinLyricsRepository
import com.jehutyx.apps.xpidermetal.data.jellyfin.JellyfinRepository
import com.jehutyx.apps.xpidermetal.data.jellyfin.LyricsUpload
import com.jehutyx.apps.xpidermetal.data.tasks.TaskFailure
import com.jehutyx.apps.xpidermetal.data.tasks.TaskKind
import com.jehutyx.apps.xpidermetal.data.tasks.TaskQueue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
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
import javax.inject.Singleton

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

data class LyricsUploadState(
    val step: LyricsUploadStep = LyricsUploadStep.CHECKING,
    /** How many were chosen that Jellyfin doesn't have. */
    val missingSongs: Int = 0,
    val rows: List<LyricsUploadRow> = emptyList(),
    /** Why it could not start, or had to stop. */
    val error: String? = null,
    /** It goes on without the dialog, among the tasks. */
    val isHidden: Boolean = false
) {
    val conflicts: List<LyricsUploadRow> get() = rows.filter { it.outcome == LyricsUploadOutcome.CONFLICT }
}

internal fun describeUploadFailure(e: JellyfinException, strings: AppStrings): String = when (e.failure) {
    JellyfinFailure.UNREACHABLE -> strings.get(R.string.play_error_network)
    JellyfinFailure.SIGNED_OUT -> strings.get(R.string.jellyfin_error_signed_out)
    JellyfinFailure.NOT_ALLOWED -> strings.get(R.string.lyrics_upload_not_allowed)
    else -> strings.get(R.string.jellyfin_error_server, e.detail.ifEmpty { e.failure.name })
}

/** Uploads lyrics to Jellyfin, also when the screen is no longer there. */
@Singleton
class LyricsUploadManager @Inject constructor(
    private val repository: JellyfinLyricsRepository,
    private val jellyfinRepository: JellyfinRepository,
    private val queue: TaskQueue,
    private val strings: AppStrings
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val _state = MutableStateFlow<LyricsUploadState?>(null)

    /** Null while nothing is being uploaded. */
    val state: StateFlow<LyricsUploadState?> = _state.asStateFlow()

    private var job: Job? = null
    private var taskId = ""

    /** Looks at what the server has, and asks before replacing anything. */
    fun open(tracks: List<Track>) {
        val current = _state.value
        if (current != null && (current.step == LyricsUploadStep.UPLOADING || !current.isHidden)) return show()
        val shared = tracks.filter { !it.isRemote && it.isInJellyfin }
        _state.value = LyricsUploadState(missingSongs = tracks.size - shared.size)
        job = scope.launch {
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
                rows.size == 1 && rows.single().isPending -> start()
            }
        }
    }

    fun setReplace(key: String, mustReplace: Boolean) = updateRows { row ->
        if (row.key == key) row.copy(mustReplace = mustReplace) else row
    }

    fun setReplaceAll(mustReplace: Boolean) = updateRows { it.copy(mustReplace = mustReplace) }

    fun start() {
        val current = _state.value ?: return
        if (current.step != LyricsUploadStep.REVIEW) return
        val pending = current.rows.filter { it.isPending }
        _state.update { it?.copy(step = LyricsUploadStep.UPLOADING, isHidden = true) }
        taskId = queue.start(
            kind = TaskKind.LYRICS_UPLOAD,
            title = pending.singleOrNull()?.track?.title ?: strings.plural(R.plurals.songs, pending.size),
            open = ::show
        ) {
            send { done -> show(strings.get(R.string.task_of, done, pending.size), done.toFloat() / pending.size) }
            val end = _state.value
            end?.error?.let { throw TaskFailure(it) }
            val uploaded = end?.rows.orEmpty().count { it.outcome == LyricsUploadOutcome.UPLOADED }
            strings.get(R.string.upload_finished, uploaded, pending.size)
        }
    }

    fun hide() = _state.update { it?.copy(isHidden = true) }

    fun show() = _state.update { it?.copy(isHidden = false) }

    /** While uploading, the song that is on its way is finished first. */
    fun dismiss() {
        job?.cancel()
        queue.cancel(taskId)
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

    private suspend fun send(onProgress: (Int) -> Unit) = coroutineScope {
        val rows = _state.value?.rows ?: return@coroutineScope
        val pending = rows.filter { it.isPending }
        updateRows { row ->
            if (row.outcome == LyricsUploadOutcome.CONFLICT && !row.mustReplace) row.copy(outcome = LyricsUploadOutcome.KEPT) else row
        }
        var stop: String? = null
        for ((index, row) in pending.withIndex()) {
            onProgress(index)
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
        scope.launch {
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

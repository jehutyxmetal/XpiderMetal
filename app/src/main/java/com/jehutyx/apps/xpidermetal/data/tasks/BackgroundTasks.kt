package com.jehutyx.apps.xpidermetal.data.tasks

import com.jehutyx.apps.xpidermetal.R
import com.jehutyx.apps.xpidermetal.core.model.Track
import com.jehutyx.apps.xpidermetal.core.util.AppStrings
import com.jehutyx.apps.xpidermetal.data.audio.LibraryAnalysis
import com.jehutyx.apps.xpidermetal.data.audio.SongAnalysisRepository
import com.jehutyx.apps.xpidermetal.data.download.SongDownloadManager
import com.jehutyx.apps.xpidermetal.data.download.SongDownloadOutcome
import com.jehutyx.apps.xpidermetal.data.download.SongDownloadState
import com.jehutyx.apps.xpidermetal.data.download.SongDownloadStep
import com.jehutyx.apps.xpidermetal.data.merge.SongMergeManager
import com.jehutyx.apps.xpidermetal.data.merge.SongMergeState
import com.jehutyx.apps.xpidermetal.data.mood.MoodDetection
import com.jehutyx.apps.xpidermetal.data.mood.MoodDetector
import com.jehutyx.apps.xpidermetal.data.upload.SongUploadManager
import com.jehutyx.apps.xpidermetal.data.upload.SongUploadOutcome
import com.jehutyx.apps.xpidermetal.data.upload.SongUploadState
import com.jehutyx.apps.xpidermetal.data.upload.SongUploadStep
import com.jehutyx.apps.xpidermetal.data.youtube.YouTubeDownload
import com.jehutyx.apps.xpidermetal.data.youtube.YouTubeDownloadManager
import com.jehutyx.apps.xpidermetal.data.youtube.YouTubeKind
import com.jehutyx.apps.xpidermetal.data.youtube.YouTubeOutcome
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import javax.inject.Inject
import javax.inject.Singleton

/** Everything that takes a while, in one list, whoever does it. */
@Singleton
class BackgroundTasks @Inject constructor(
    private val queue: TaskQueue,
    private val youTube: YouTubeDownloadManager,
    private val songDownloads: SongDownloadManager,
    private val songUploads: SongUploadManager,
    private val merges: SongMergeManager,
    private val mood: MoodDetector,
    private val songAnalysis: SongAnalysisRepository,
    private val notifications: TaskNotifications,
    private val strings: AppStrings
) {
    private val history = TaskHistory()
    private val _tasks = MutableStateFlow<List<BackgroundTask>>(emptyList())

    /** Those that have not ended go first. */
    val tasks: StateFlow<List<BackgroundTask>> = _tasks.asStateFlow()

    val activeCount: Flow<Int> = tasks.map { all -> all.count { it.isActive } }

    private val _started = MutableSharedFlow<BackgroundTask>(extraBufferCapacity = 8)

    /** Those that the user has just asked for. */
    val started: SharedFlow<BackgroundTask> = _started.asSharedFlow()

    private val _needsScreen = MutableStateFlow(false)

    /** Whether the user touched a notification to see the list. */
    val needsScreen: StateFlow<Boolean> = _needsScreen.asStateFlow()

    fun askForScreen() {
        _needsScreen.value = true
    }

    fun onScreenOpened() {
        _needsScreen.value = false
    }

    /** Goes on for as long as the app is alive. */
    suspend fun watch() {
        val managers = combine(
            songDownloads.state.map(::ofSongDownload),
            songUploads.state.map(::ofSongUpload),
            merges.state.map(::ofMerge),
            mood.state.map(::ofMood),
            songAnalysis.libraryAnalysis.map(::ofAnalysis)
        ) { all -> all.filterNotNull() }
        combine(queue.tasks, youTube.downloads.map { all -> all.map(::ofYouTube) }, managers) { queued, videos, others ->
            queued + videos + others
        }.collect { snapshot ->
            val update = history.next(snapshot)
            _tasks.value = update.tasks
            update.started.filterNot { it.isAutomatic }.forEach(_started::tryEmit)
            update.ended.filter(::mustTell).forEach(notifications::tellFailure)
        }
    }

    private fun mustTell(task: BackgroundTask) = task.status == TaskStatus.FAILED &&
        // It tells it by itself, and opens its screen
        task.kind != TaskKind.MOOD &&
        // It is tried again the next time, and without a connection it would fail each time that the app opens
        !task.isAutomatic

    fun clearEnded() {
        _tasks.value.filterNot { it.isActive }.forEach { queue.forget(it.id) }
        history.clear()
        _tasks.update { all -> all.filter { it.isActive } }
    }

    fun retry(task: BackgroundTask) {
        history.forget(task.id)
        notifications.forget(task.id)
        _tasks.update { all -> all.filterNot { it.id == task.id && !it.isActive } }
        task.retry?.invoke()
    }

    /** From its notification. False if nothing is left of the task, because the app was ended in the meantime. */
    fun retry(id: String): Boolean {
        val task = _tasks.value.find { it.id == id && it.status == TaskStatus.FAILED && it.retry != null }
        if (task == null) notifications.forget(id) else retry(task)
        return task != null
    }

    private fun ofYouTube(download: YouTubeDownload) = BackgroundTask(
        id = "youtube/${download.id}",
        kind = if (download.kind == YouTubeKind.VIDEO) TaskKind.VIDEO else TaskKind.AUDIO,
        title = download.video.title,
        status = when (download.outcome) {
            YouTubeOutcome.WAITING -> TaskStatus.WAITING
            YouTubeOutcome.DOWNLOADING -> TaskStatus.RUNNING
            YouTubeOutcome.SAVED, YouTubeOutcome.ALREADY_THERE -> TaskStatus.DONE
            YouTubeOutcome.ERROR -> TaskStatus.FAILED
        },
        detail = when (download.outcome) {
            YouTubeOutcome.SAVED -> strings.get(R.string.youtube_saved)
            YouTubeOutcome.ALREADY_THERE -> strings.get(R.string.youtube_already_there)
            else -> download.error
        },
        progress = download.progress.takeIf { it > 0f },
        cancel = { youTube.cancel(download) },
        retry = { youTube.download(download.video, download.kind, download.quality) }
    )

    private fun ofSongDownload(state: SongDownloadState?): BackgroundTask? {
        if (state == null || state.step == SongDownloadStep.CONFIRM) return null
        val isRunning = state.step == SongDownloadStep.RUNNING
        val count = strings.get(R.string.download_finished, state.downloaded, state.rows.size)
        return BackgroundTask(
            id = "download/${state.id}",
            kind = TaskKind.SONG_DOWNLOAD,
            title = titleOf(state.rows.map { it.track }),
            status = when {
                isRunning -> TaskStatus.RUNNING
                state.error != null || state.hasFailed -> TaskStatus.FAILED
                else -> TaskStatus.DONE
            },
            detail = if (isRunning) {
                strings.get(R.string.task_of, state.rows.count { it.isFinished }, state.rows.size)
            } else {
                listOfNotNull(count, state.error).joinToString(". ")
            },
            progress = state.progress,
            cancel = songDownloads::close,
            retry = { songDownloads.download(state.rows.filter { it.outcome == SongDownloadOutcome.ERROR }.map { it.track }) },
            open = songDownloads::show
        )
    }

    private fun ofSongUpload(state: SongUploadState?): BackgroundTask? {
        val isRunning = state?.step == SongUploadStep.UPLOADING
        // While it is prepared, it is the dialog that the user looks at
        if (state == null || !isRunning && (state.step != SongUploadStep.DONE || state.rows.isEmpty())) return null
        val uploaded = state.rows.count { it.outcome == SongUploadOutcome.UPLOADED }
        val hasFailed = state.error != null || state.rows.any { it.outcome == SongUploadOutcome.ERROR }
        return BackgroundTask(
            id = "upload/${state.id}",
            kind = TaskKind.SONG_UPLOAD,
            title = titleOf(state.chosen.map { it.upload.track }),
            status = if (isRunning) TaskStatus.RUNNING else if (hasFailed) TaskStatus.FAILED else TaskStatus.DONE,
            detail = if (isRunning) {
                strings.get(R.string.task_of, uploaded, state.chosen.size)
            } else {
                listOfNotNull(strings.get(R.string.upload_finished, uploaded, state.chosen.size), state.error).joinToString(". ")
            },
            progress = state.progress,
            cancel = songUploads::close,
            open = songUploads::show
        )
    }

    private fun ofMerge(state: SongMergeState?): BackgroundTask? = state?.let {
        BackgroundTask(
            id = "merge/${merges.runId}",
            kind = TaskKind.MERGE,
            title = merges.title,
            status = when (it) {
                is SongMergeState.Running -> TaskStatus.RUNNING
                is SongMergeState.Done -> TaskStatus.DONE
                is SongMergeState.Failed -> TaskStatus.FAILED
            },
            detail = when (it) {
                is SongMergeState.Running -> ""
                is SongMergeState.Done -> it.path
                is SongMergeState.Failed -> it.message
            },
            progress = (it as? SongMergeState.Running)?.progress,
            cancel = merges::close
        )
    }

    private fun ofMood(state: MoodDetection): BackgroundTask? {
        if (!state.isWorking && state.playlist == null && state.error == null) return null
        return BackgroundTask(
            id = "mood/${mood.runId}",
            kind = TaskKind.MOOD,
            title = strings.get(R.string.mood_title),
            status = when {
                state.isWorking -> TaskStatus.RUNNING
                state.error != null -> TaskStatus.FAILED
                else -> TaskStatus.DONE
            },
            detail = when {
                state.isWorking && state.total > 0 -> strings.get(R.string.mood_songs_done, state.done, state.total)
                else -> state.error.orEmpty()
            },
            progress = if (state.total > 0) state.done.toFloat() / state.total else null,
            cancel = mood::clear
        )
    }

    private fun ofAnalysis(state: LibraryAnalysis?): BackgroundTask? = state?.let {
        val isRunning = it.done < it.total
        BackgroundTask(
            id = "analysis/${it.id}",
            kind = TaskKind.ANALYSIS,
            title = strings.get(R.string.task_analysis_title),
            status = if (isRunning) TaskStatus.RUNNING else TaskStatus.DONE,
            detail = if (isRunning) strings.get(R.string.task_of, it.done, it.total) else strings.plural(R.plurals.songs, it.total),
            progress = it.done.toFloat() / it.total,
            isAutomatic = true
        )
    }

    /** The song, the album that they are from, or how many they are. */
    private fun titleOf(tracks: List<Track>): String =
        tracks.singleOrNull()?.title
            ?: tracks.map { it.album }.distinct().singleOrNull()
            ?: strings.plural(R.plurals.songs, tracks.size)
}

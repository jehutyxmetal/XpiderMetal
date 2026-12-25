package com.jehutyx.apps.xpidermetal.data.lyrics

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.StateFlow
import com.jehutyx.apps.xpidermetal.data.prefs.AppSettingsRepository
import com.jehutyx.apps.xpidermetal.R
import com.jehutyx.apps.xpidermetal.core.model.Track
import com.jehutyx.apps.xpidermetal.core.util.AppStrings
import com.jehutyx.apps.xpidermetal.data.tasks.TaskFailure
import com.jehutyx.apps.xpidermetal.data.tasks.TaskIds
import com.jehutyx.apps.xpidermetal.data.tasks.TaskKind
import com.jehutyx.apps.xpidermetal.data.tasks.TaskQueue
import com.jehutyx.apps.xpidermetal.data.tasks.TaskRun
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import javax.inject.Inject
import javax.inject.Singleton

data class LyricsDownload(
    val id: Long,
    /** Of the song or the album. */
    val name: String,
    val statuses: List<AlbumTrackDownloadStatus>,
    val upgradePlainOnly: Boolean,
    val taskId: String = ""
) {
    val missing: List<AlbumTrackDownloadStatus> get() = statuses.filter { it.isMissing }
}

/** The lyrics of a song were saved, but there were others that the user may prefer. */
data class LyricsChoice(val track: Track, val matches: Int)

/** What is still to be found. */
private val AlbumTrackDownloadStatus.isMissing: Boolean
    get() = state != AlbumTrackOutcome.SAVED_SYNCED && state != AlbumTrackOutcome.SAVED_PLAIN &&
        state != AlbumTrackOutcome.SKIPPED_ALREADY_SYNCED && state != AlbumTrackOutcome.SKIPPED_PLAIN_KEPT

/** Looks for the lyrics of songs and saves them without asking, while the user does something else. */
@Singleton
class LyricsDownloads @Inject constructor(
    private val repository: LyricsRepository,
    private val queue: TaskQueue,
    private val settingsRepository: AppSettingsRepository,
    private val strings: AppStrings
) {
    private val downloads = MutableStateFlow<List<LyricsDownload>>(emptyList())
    private val shownId = MutableStateFlow<Long?>(null)

    private val _choices = MutableStateFlow<List<LyricsChoice>>(emptyList())

    /** What the user has not been asked about yet, one song after the other. */
    val choices: StateFlow<List<LyricsChoice>> = _choices.asStateFlow()

    fun onChoiceAnswered(choice: LyricsChoice) = _choices.update { it - choice }

    /** The one whose songs the user wants to see, one by one. */
    val shown: Flow<LyricsDownload?> = combine(downloads, shownId) { all, id -> all.find { it.id == id } }

    /** The songs whose lyrics are on their way. */
    val pendingTracks: Flow<Set<Long>> = combine(downloads, queue.tasks) { all, tasks ->
        val active = tasks.filter { it.isActive }.mapTo(HashSet()) { it.id }
        all.filter { it.taskId in active }.flatMapTo(HashSet()) { download -> download.missing.map { it.track.id } }
    }

    fun isRunning(download: LyricsDownload): Flow<Boolean> =
        queue.tasks.map { tasks -> tasks.any { it.id == download.taskId && it.isActive } }

    fun start(name: String, tracks: List<Track>, upgradePlainOnly: Boolean = true) {
        // Those of the server have no file here to save them next to
        val local = tracks.filterNot { it.isRemote }
        if (local.isEmpty()) return
        val id = TaskIds.next()
        val download = LyricsDownload(id, name, local.map { AlbumTrackDownloadStatus(it, AlbumTrackOutcome.PENDING) }, upgradePlainOnly)
        downloads.update { (it + download).takeLast(MAX_DOWNLOADS) }
        val taskId = queue.start(
            kind = TaskKind.LYRICS,
            title = name,
            key = local.map { it.id }.sorted().joinToString(",").hashCode().toString(),
            open = { shownId.value = id }
        ) { search(id) }
        downloads.update { all ->
            // The same songs were already on their way
            if (all.any { it.id != id && it.taskId == taskId && it.missing.isNotEmpty() }) all.filterNot { it.id == id }
            else all.map { if (it.id == id) it.copy(taskId = taskId) else it }
        }
    }

    fun close() {
        shownId.value = null
    }

    fun stop(download: LyricsDownload) {
        queue.cancel(download.taskId)
        close()
    }

    /** Only those that are missing. */
    fun retry(download: LyricsDownload) {
        close()
        queue.forget(download.taskId)
        start(download.name, download.missing.map { it.track }, download.upgradePlainOnly)
    }

    /** Only once: what is not found now would not be found a moment later either. */
    private suspend fun TaskRun.search(id: Long): String {
        val taskId = this.id
        // Another one if it is a second try from the list of tasks
        downloads.update { all -> all.map { if (it.id == id) it.copy(taskId = taskId) else it } }
        val download = downloads.value.find { it.id == id } ?: return ""
        val total = download.statuses.size
        for ((index, status) in download.statuses.withIndex()) {
            if (!status.isMissing) continue
            val done = downloads.value.find { it.id == id }?.statuses?.count { !it.isMissing } ?: 0
            show(
                detail = if (total > 1) "${strings.get(R.string.task_of, done, total)} · ${status.track.title}" else "",
                progress = if (total > 1) index.toFloat() / total else null
            )
            val result = repository.downloadFor(status.track, download.upgradePlainOnly) { set(id, index, it) }
            set(id, index, result)
            // For a whole album it would be too many questions
            if (total == 1 && result.matches > 1 && settingsRepository.lyricsSettings.first().letsChoose) {
                _choices.update { all -> all.filterNot { it.track.id == result.track.id } + LyricsChoice(result.track, result.matches) }
            }
            // The others would need the same permission
            if (result.state == AlbumTrackOutcome.NEEDS_SAF) throw TaskFailure(result.detail, canRetry = false)
        }
        return summary(downloads.value.find { it.id == id }?.statuses ?: return "")
    }

    private fun summary(statuses: List<AlbumTrackDownloadStatus>): String {
        val missing = statuses.count { it.isMissing }
        val single = statuses.singleOrNull()
        if (missing == statuses.size) {
            throw TaskFailure(single?.detail ?: strings.get(R.string.album_not_found))
        }
        if (single != null) return single.detail
        val ready = strings.get(R.string.task_lyrics_ready, statuses.size - missing, statuses.size)
        return if (missing == 0) ready else "$ready · ${strings.plural(R.plurals.task_lyrics_missing, missing)}"
    }

    private fun set(id: Long, index: Int, status: AlbumTrackDownloadStatus) = downloads.update { all ->
        all.map { download ->
            if (download.id == id) download.copy(statuses = download.statuses.toMutableList().also { it[index] = status }) else download
        }
    }

    private companion object {
        const val MAX_DOWNLOADS = 50
    }
}

package com.jehutyx.apps.xpidermetal.data.youtube

import kotlinx.coroutines.flow.Flow
import com.jehutyx.apps.xpidermetal.data.db.YouTubeDownloadEntity
import com.jehutyx.apps.xpidermetal.data.db.YouTubeDownloadDao
import android.media.MediaMetadataRetriever
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.os.PowerManager
import androidx.core.content.ContextCompat
import com.jehutyx.apps.xpidermetal.R
import com.jehutyx.apps.xpidermetal.core.model.AudioFormat
import com.jehutyx.apps.xpidermetal.core.util.AppStrings
import com.jehutyx.apps.xpidermetal.data.lyrics.HttpHeaders
import com.jehutyx.apps.xpidermetal.data.repository.LibraryRepository
import com.jehutyx.apps.xpidermetal.data.tags.CoverImage
import com.jehutyx.apps.xpidermetal.data.tags.CoverImages
import com.jehutyx.apps.xpidermetal.data.tags.SongField
import com.jehutyx.apps.xpidermetal.data.tags.SongTagHandler
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.runInterruptible
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

/** Saves videos and their sound, one after another. Outlives the screen: [YouTubeDownloadService] keeps the app alive. */
@Singleton
class YouTubeDownloadManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val ytDlp: YtDlp,
    private val folder: YouTubeFolder,
    private val client: OkHttpClient,
    private val tagHandler: SongTagHandler,
    private val libraryRepository: LibraryRepository,
    private val historyDao: YouTubeDownloadDao,
    private val strings: AppStrings
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** The one that goes through the list, and the one of what is being downloaded. */
    private var worker: Job? = null
    private var current: Pair<YouTubeDownload, Job>? = null

    private val _downloads = MutableStateFlow<List<YouTubeDownload>>(emptyList())

    /** Since the app was opened, the oldest first. */
    val downloads: StateFlow<List<YouTubeDownload>> = _downloads.asStateFlow()

    /** All that was ever saved, the last one first. */
    val history: Flow<List<YouTubeDownloadEntity>> = historyDao.observeAll()

    suspend fun clearHistory() = historyDao.clear()

    val isMetered: Boolean get() = context.getSystemService(ConnectivityManager::class.java).isActiveNetworkMetered

    @Synchronized
    fun download(video: YouTubeVideo, kind: YouTubeKind, quality: YouTubeQuality) {
        val row = YouTubeDownload(video, kind, quality)
        if (_downloads.value.any { it.isOf(row) && it.isPending }) return
        _downloads.update { all -> all.filterNot { it.isOf(row) } + row }
        if (worker == null) {
            ContextCompat.startForegroundService(context, Intent(context, YouTubeDownloadService::class.java))
            worker = scope.launch { work() }
        }
    }

    @Synchronized
    fun cancel(download: YouTubeDownload) {
        _downloads.update { all -> all.filterNot { it.isOf(download) && it.isPending } }
        current?.let { (row, job) -> if (row.isOf(download)) job.cancel() }
    }

    @Synchronized
    fun cancelAll() {
        _downloads.update { all -> all.filterNot { it.isPending } }
        current?.second?.cancel()
    }

    private suspend fun work() {
        val wakeLock = context.getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "XpiderMetal:youtube").apply { setReferenceCounted(false) }
        try {
            while (true) {
                val job = startNext() ?: break
                // Never held forever if something goes wrong
                wakeLock.acquire(WAKE_LOCK_MS)
                job.join()
            }
        } finally {
            if (wakeLock.isHeld) wakeLock.release()
        }
    }

    /** Null when nothing is left: one that is added from then on starts again. */
    @Synchronized
    private fun startNext(): Job? {
        val next = _downloads.value.find { it.outcome == YouTubeOutcome.WAITING }
        if (next == null) {
            worker = null
            current = null
            return null
        }
        change(next) { it.copy(outcome = YouTubeOutcome.DOWNLOADING) }
        return scope.launch { downloadRow(next) }.also { current = next to it }
    }

    private suspend fun downloadRow(row: YouTubeDownload) {
        val work = File(context.cacheDir, "youtube")
        val outcome = try {
            work.deleteRecursively()
            work.mkdirs()
            save(row, work)
        } catch (e: IOException) {
            currentCoroutineContext().ensureActive()
            fail(row, e.message.orEmpty())
            return
        } catch (e: RuntimeException) {
            // The storage answers with these, and so do the parts of the system that write the file
            currentCoroutineContext().ensureActive()
            fail(row, "")
            return
        } finally {
            work.deleteRecursively()
        }
        change(row) { it.copy(outcome = outcome, progress = 1f) }
        if (outcome == YouTubeOutcome.SAVED && row.kind == YouTubeKind.AUDIO) runCatching { libraryRepository.scanLibrary() }
    }

    private fun fail(row: YouTubeDownload, reason: String) = change(row) {
        val error = when {
            reason.isBlank() -> strings.get(R.string.youtube_failed)
            // What yt-dlp says then is only for who uses it in a terminal
            NOT_A_BOT.containsMatchIn(reason) -> strings.get(R.string.youtube_not_a_bot)
            else -> reason
        }
        it.copy(outcome = YouTubeOutcome.ERROR, error = error)
    }

    private suspend fun save(row: YouTubeDownload, work: File): YouTubeOutcome {
        val fileName = YouTubeFolder.fileName(row.video, row.kind, row.quality)
        if (folder.has(fileName)) return YouTubeOutcome.ALREADY_THERE
        val parts = ytDlp.download(row.video, row.kind, row.quality, File(work, "parts").apply { mkdirs() }) { progress ->
            // Whole percents: the screen draws each change
            change(row) { if ((it.progress * 100).toInt() == (progress * 100).toInt()) it else it.copy(progress = progress) }
        }
        val whole = File(work, "whole.${row.kind.extension}")
        val job = currentCoroutineContext()
        MediaJoiner.join(parts, row.kind, whole) { job.isActive }
        job.ensureActive()
        val quality = qualityOf(whole, row)
        if (row.kind == YouTubeKind.AUDIO) addTags(whole, row.video)
        folder.save(whole, fileName, row.kind)
        val saved = YouTubeDownloadEntity(
            row.video.id, row.kind == YouTubeKind.VIDEO, System.currentTimeMillis(), row.video.title, row.video.channel, quality, whole.length()
        )
        historyDao.add(listOf(saved))
        return YouTubeOutcome.SAVED
    }

    /** The one that it really has: a video may not come in the one that was asked for. */
    private fun qualityOf(file: File, row: YouTubeDownload): Int {
        val reader = MediaMetadataRetriever()
        return try {
            reader.setDataSource(file.path)
            fun number(key: Int) = reader.extractMetadata(key)?.toLongOrNull() ?: 0L
            if (row.kind == YouTubeKind.VIDEO) {
                YouTubeVideoQuality.linesOf(
                    number(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH).toInt(), number(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT).toInt()
                )
            } else {
                val durationMs = number(MediaMetadataRetriever.METADATA_KEY_DURATION)
                if (durationMs > 0) YouTubeAudioQuality.roundKbps(file.length() * 8_000 / durationMs) else 0
            }
        } catch (_: RuntimeException) {
            0
        } finally {
            reader.release()
        }
    }

    /** So that the library knows whose song it is. Without them it is still a good file. */
    private suspend fun addTags(file: File, video: YouTubeVideo) {
        val copy = File(file.parentFile, "tagged.${file.extension}")
        val (artist, title) = video.song()
        val cover = coverOf(video)
        try {
            file.copyTo(copy)
            tagHandler.write(copy, AudioFormat.M4A, mapOf(SongField.TITLE to title, SongField.ARTIST to artist), cover)
            if (tagHandler.read(copy, AudioFormat.M4A)[SongField.TITLE] == title) copy.copyTo(file, overwrite = true)
        } catch (e: Exception) {
            currentCoroutineContext().ensureActive()
        } finally {
            copy.delete()
        }
    }

    private suspend fun coverOf(video: YouTubeVideo): CoverImage? = try {
        val request = Request.Builder().url(video.thumbnailUrl).header("User-Agent", HttpHeaders.APP_USER_AGENT).build()
        runInterruptible(Dispatchers.IO) {
            client.newCall(request).execute().use { if (it.isSuccessful) it.body?.bytes()?.let(CoverImages::prepare) else null }
        }
    } catch (_: IOException) {
        null
    }

    private fun change(row: YouTubeDownload, how: (YouTubeDownload) -> YouTubeDownload) =
        _downloads.update { all -> all.map { if (it.isOf(row) && it.isPending) how(it) else it } }

    private companion object {
        val NOT_A_BOT = Regex("confirm you.{1,3}re not a bot", RegexOption.IGNORE_CASE)
        const val WAKE_LOCK_MS = 60 * 60 * 1000L
    }
}

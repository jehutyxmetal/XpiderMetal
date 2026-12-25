package com.jehutyx.apps.xpidermetal.data.download

import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.os.PowerManager
import androidx.core.content.ContextCompat
import com.jehutyx.apps.xpidermetal.R
import com.jehutyx.apps.xpidermetal.core.model.Track
import com.jehutyx.apps.xpidermetal.core.util.AppStrings
import com.jehutyx.apps.xpidermetal.core.util.JellyfinMedia
import com.jehutyx.apps.xpidermetal.data.jellyfin.JellyfinClient
import com.jehutyx.apps.xpidermetal.data.jellyfin.JellyfinException
import com.jehutyx.apps.xpidermetal.data.jellyfin.JellyfinFailure
import com.jehutyx.apps.xpidermetal.data.jellyfin.JellyfinHttp
import com.jehutyx.apps.xpidermetal.data.jellyfin.JellyfinMessages
import com.jehutyx.apps.xpidermetal.data.jellyfin.JellyfinRepository
import com.jehutyx.apps.xpidermetal.data.jellyfin.JellyfinSong
import com.jehutyx.apps.xpidermetal.data.repository.LibraryRepository
import com.jehutyx.apps.xpidermetal.data.tags.CoverImage
import com.jehutyx.apps.xpidermetal.data.tags.CoverImages
import com.jehutyx.apps.xpidermetal.data.tags.SongField
import com.jehutyx.apps.xpidermetal.data.tags.SongTagHandler
import com.jehutyx.apps.xpidermetal.data.tasks.TaskIds
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.updateAndGet
import kotlinx.coroutines.launch
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withContext
import okhttp3.Request
import okhttp3.Response
import java.io.File
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import javax.net.ssl.SSLException

enum class SongDownloadStep {
    /** Waiting for the user to accept that it uses mobile data. */
    CONFIRM,
    RUNNING,
    DONE
}

enum class SongDownloadOutcome { WAITING, DOWNLOADING, DOWNLOADED, ALREADY_THERE, ERROR }

data class SongDownloadRow(
    val track: Track,
    val itemId: String,
    val target: DownloadTarget? = null,
    val outcome: SongDownloadOutcome = SongDownloadOutcome.WAITING,
    val receivedBytes: Long = 0L,
    val error: String = ""
) {
    val isFinished: Boolean get() = outcome != SongDownloadOutcome.WAITING && outcome != SongDownloadOutcome.DOWNLOADING
}

data class SongDownloadState(
    val step: SongDownloadStep,
    val rows: List<SongDownloadRow>,
    /** It goes on without the dialog, only with its notification. */
    val isHidden: Boolean = false,
    val error: String? = null,
    val id: Long = TaskIds.next()
) {
    val totalBytes: Long get() = rows.sumOf { it.track.sizeBytes }
    val receivedBytes: Long get() = rows.sumOf { if (it.isFinished) it.track.sizeBytes else it.receivedBytes }
    val progress: Float get() = if (totalBytes > 0) (receivedBytes.toFloat() / totalBytes).coerceIn(0f, 1f) else 0f
    val downloaded: Int get() = rows.count { it.outcome == SongDownloadOutcome.DOWNLOADED }
    val hasFailed: Boolean get() = rows.any { it.outcome == SongDownloadOutcome.ERROR }
}

/**
 * Saves songs of Jellyfin in the phone, one after another. More can be added meanwhile. Outlives the
 * screen: [SongDownloadService] keeps the app alive.
 */
@Singleton
class SongDownloadManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val jellyfinRepository: JellyfinRepository,
    private val jellyfinClient: JellyfinClient,
    private val jellyfinHttp: JellyfinHttp,
    private val libraryRepository: LibraryRepository,
    private val folderWriter: MusicFolderWriter,
    private val tagHandler: SongTagHandler,
    private val strings: AppStrings
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var job: Job? = null

    /** Of the last album: its songs come one after the other. */
    private var lastCover: Pair<String, CoverImage?>? = null

    private val _state = MutableStateFlow<SongDownloadState?>(null)

    /** Null while there is nothing to show. */
    val state: StateFlow<SongDownloadState?> = _state.asStateFlow()

    @Synchronized
    fun download(tracks: List<Track>) {
        // One that is also on the phone plays from there
        val rows = tracks.filter { it.isRemote && it.isStreamed }.mapNotNull { track ->
            JellyfinMedia.parseSong(track.contentUri)?.let { SongDownloadRow(track, it.itemId) }
        }
        if (rows.isEmpty()) return
        val isMetered = context.getSystemService(ConnectivityManager::class.java).isActiveNetworkMetered
        val isUnderWay = _state.value?.step == SongDownloadStep.RUNNING
        val updated = _state.updateAndGet { current ->
            if (current != null && current.step != SongDownloadStep.DONE) {
                val known = current.rows.mapTo(HashSet()) { it.itemId }
                current.copy(rows = current.rows + rows.filter { it.itemId !in known })
            } else {
                // Nobody has to look at it, unless there is something to answer
                SongDownloadState(if (isMetered) SongDownloadStep.CONFIRM else SongDownloadStep.RUNNING, rows, isHidden = !isMetered)
            }
        }
        if (updated?.step == SongDownloadStep.RUNNING && !isUnderWay) start()
    }

    @Synchronized
    fun confirm() {
        if (_state.value?.step != SongDownloadStep.CONFIRM) return
        _state.update { it?.copy(step = SongDownloadStep.RUNNING, isHidden = true) }
        start()
    }

    /** Only those that failed. */
    @Synchronized
    fun retry() {
        val current = _state.value ?: return
        if (current.step != SongDownloadStep.DONE || !current.hasFailed) return
        _state.value = current.copy(
            id = TaskIds.next(),
            step = SongDownloadStep.RUNNING,
            isHidden = true,
            error = null,
            rows = current.rows.map { row ->
                if (row.outcome == SongDownloadOutcome.ERROR) SongDownloadRow(row.track, row.itemId) else row
            }
        )
        start()
    }

    fun hide() = _state.update { it?.copy(isHidden = true) }

    fun show() = _state.update { it?.copy(isHidden = false) }

    /** The songs that are already whole stay; half a song doesn't. */
    @Synchronized
    fun close() {
        job?.cancel()
        _state.value = null
    }

    private fun start() {
        val previous = job
        ContextCompat.startForegroundService(context, Intent(context, SongDownloadService::class.java))
        job = scope.launch {
            // It may still be putting away what was stopped
            previous?.join()
            run()
        }
    }

    private suspend fun run() {
        val folder = File(context.cacheDir, "downloads")
        val wakeLock = context.getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "XpiderMetal:download")
            .apply { setReferenceCounted(false) }
        try {
            // Also what was left if the app was closed in the middle
            folder.deleteRecursively()
            folder.mkdirs()
            while (true) {
                currentCoroutineContext().ensureActive()
                val row = _state.value?.rows?.find { it.outcome == SongDownloadOutcome.WAITING }
                if (row == null) {
                    if (finishIfNothingIsLeft()) return
                    continue
                }
                // Never held forever if something goes wrong
                wakeLock.acquire(WAKE_LOCK_MS)
                if (row.target == null) findTargets() else downloadRow(row, row.target, folder)
            }
        } catch (e: JellyfinException) {
            currentCoroutineContext().ensureActive()
            // With the others it would be the same
            val message = if (e.failure == JellyfinFailure.NOT_ALLOWED) {
                strings.get(R.string.download_not_allowed)
            } else {
                JellyfinMessages.describe(strings, e)
            }
            scan()
            _state.update { state ->
                state?.copy(
                    step = SongDownloadStep.DONE,
                    error = message,
                    rows = state.rows.map { if (it.isFinished) it else it.copy(outcome = SongDownloadOutcome.ERROR, error = "") }
                )
            }
        } finally {
            lastCover = null
            folder.deleteRecursively()
            if (wakeLock.isHeld) wakeLock.release()
            if (!currentCoroutineContext()[Job]!!.isActive) withContext(NonCancellable) { scan() }
        }
    }

    /** False if more songs were added meanwhile. */
    private suspend fun finishIfNothingIsLeft(): Boolean {
        scan()
        val state = _state.updateAndGet { state ->
            if (state == null || state.rows.any { it.outcome == SongDownloadOutcome.WAITING }) state
            else state.copy(step = SongDownloadStep.DONE)
        }
        return state?.step != SongDownloadStep.RUNNING
    }

    private suspend fun scan() {
        runCatching { libraryRepository.scanLibrary() }
    }

    /** Asks for what the catalog doesn't keep, such as the artist of the album. */
    private suspend fun findTargets() {
        val waiting = _state.value?.rows.orEmpty().filter { it.outcome == SongDownloadOutcome.WAITING && it.target == null }
        val songs = jellyfinRepository.withSession { session ->
            waiting.chunked(IDS_PER_CALL).flatMap { rows -> jellyfinClient.songs(session, rows.map { it.itemId }) }
        }
        val targets = DownloadTarget.of(
            songs, waiting.associate { it.itemId to it.track },
            strings.get(R.string.unknown_artist), strings.get(R.string.unknown_album)
        )
        val asked = waiting.mapTo(HashSet()) { it.itemId }
        updateRows { row ->
            if (row.itemId !in asked) return@updateRows row
            when (val target = targets[row.itemId]) {
                null -> row.copy(outcome = SongDownloadOutcome.ERROR, error = strings.get(R.string.download_missing))
                else -> if (target.format.isKnown) {
                    row.copy(target = target)
                } else {
                    row.copy(outcome = SongDownloadOutcome.ERROR, error = strings.get(R.string.download_unsupported))
                }
            }
        }
    }

    private suspend fun downloadRow(row: SongDownloadRow, target: DownloadTarget, folder: File) {
        fun finish(outcome: SongDownloadOutcome, error: String = "") = updateRows {
            if (it.itemId == row.itemId) it.copy(outcome = outcome, error = error) else it
        }
        if (folderWriter.exists(target.folder, target.name)) return finish(SongDownloadOutcome.ALREADY_THERE)
        finish(SongDownloadOutcome.DOWNLOADING)
        var file: File? = null
        try {
            file = fetch(row, target, folder) ?: return finish(SongDownloadOutcome.ERROR, strings.get(R.string.download_missing))
            currentCoroutineContext().ensureActive()
            val complete = withMissingTags(file, target, row.track)
            try {
                folderWriter.save(complete, target.folder, "${target.name}.${file.extension}")
            } finally {
                if (complete != file) complete.delete()
            }
            finish(SongDownloadOutcome.DOWNLOADED)
        } catch (e: JellyfinException) {
            throw e
        } catch (e: IOException) {
            currentCoroutineContext().ensureActive()
            finish(SongDownloadOutcome.ERROR, strings.get(R.string.download_not_saved))
        } catch (e: RuntimeException) {
            // MediaStore answers with these when it doesn't accept a file
            currentCoroutineContext().ensureActive()
            finish(SongDownloadOutcome.ERROR, strings.get(R.string.download_not_saved))
        } finally {
            file?.delete()
        }
    }

    /** The original file. Null if it is no longer in the server. */
    private suspend fun fetch(row: SongDownloadRow, target: DownloadTarget, folder: File): File? =
        get("https://${JellyfinMedia.HOST}/Items/${row.itemId}/Download") { response ->
            val extension = DownloadTarget.extensionOf(response.header("Content-Disposition"), target.format)
            val file = File(folder, "song.$extension")
            val input = response.body?.byteStream() ?: throw JellyfinException(JellyfinFailure.UNREACHABLE)
            file.outputStream().use { output ->
                val buffer = ByteArray(64 * 1024)
                var received = 0L
                while (true) {
                    val count = network { input.read(buffer) }
                    if (count < 0) break
                    output.write(buffer, 0, count)
                    // Not in every piece: the screen draws each change
                    val before = received / PROGRESS_STEP
                    received += count
                    if (received / PROGRESS_STEP != before) {
                        updateRows { if (it.itemId == row.itemId) it.copy(receivedBytes = received) else it }
                    }
                }
            }
            file
        }

    private suspend fun <T> get(url: String, read: (Response) -> T): T? = runInterruptible(Dispatchers.IO) {
        val response = network { jellyfinHttp.client.newCall(Request.Builder().url(url).build()).execute() }
        response.use {
            when {
                it.isSuccessful -> read(it)
                it.code == 404 -> null
                else -> throw JellyfinException(
                    when (it.code) {
                        401 -> JellyfinFailure.SIGNED_OUT
                        403 -> JellyfinFailure.NOT_ALLOWED
                        else -> JellyfinFailure.SERVER_ERROR
                    },
                    it.code.toString()
                )
            }
        }
    }

    /** So that a failure of the connection is not taken for one of the storage. */
    private inline fun <T> network(block: () -> T): T = try {
        block()
    } catch (e: SSLException) {
        throw JellyfinException(JellyfinFailure.CERTIFICATE, cause = e)
    } catch (e: IOException) {
        throw e as? JellyfinException ?: e.cause as? JellyfinException ?: JellyfinException(JellyfinFailure.UNREACHABLE, cause = e)
    }

    /** The server can know them from its folders. Without them the library would not recognize the song. */
    private suspend fun withMissingTags(file: File, target: DownloadTarget, track: Track): File {
        // The format of the file itself: a .opus says that it is Ogg
        val format = JellyfinMedia.formatOf(file.extension)
        val copy = File(file.parentFile, "tagged.${file.extension}")
        return try {
            val known = fieldsOf(target.song, track)
            val current = tagHandler.read(file, format)
            val missing = known.filter { (field, value) -> value.isNotBlank() && current[field].isNullOrBlank() }
            val cover = if (tagHandler.readCover(file, format) == null) coverOf(track) else null
            if (missing.isEmpty() && cover == null) return file
            file.copyTo(copy, overwrite = true)
            tagHandler.write(copy, format, missing, cover)
            // Reading it again is the proof that it was not damaged
            val written = tagHandler.read(copy, format)
            if (current.all { (field, value) -> value.isBlank() || written[field] == value }) copy else file
        } catch (e: Exception) {
            currentCoroutineContext().ensureActive()
            // As the server has it
            copy.delete()
            file
        }
    }

    private fun fieldsOf(song: JellyfinSong, track: Track) = mapOf(
        SongField.TITLE to track.title,
        SongField.ARTIST to song.artists.orEmpty().filter { it.isNotBlank() }.joinToString(", "),
        SongField.ALBUM to song.album.orEmpty(),
        SongField.ALBUM_ARTIST to song.albumArtist.orEmpty(),
        SongField.YEAR to song.year?.takeIf { it > 0 }?.toString().orEmpty(),
        SongField.TRACK to song.trackNumber?.takeIf { it > 0 }?.toString().orEmpty()
    )

    private suspend fun coverOf(track: Track): CoverImage? {
        val uri = track.albumArtUri?.takeIf(JellyfinMedia::isRemote) ?: return null
        lastCover?.let { (known, cover) -> if (known == uri) return cover }
        val cover = get(uri) { it.body?.bytes() }?.let(CoverImages::prepare)
        lastCover = uri to cover
        return cover
    }

    private fun updateRows(change: (SongDownloadRow) -> SongDownloadRow) {
        _state.update { state -> state?.copy(rows = state.rows.map(change)) }
    }

    private companion object {
        const val WAKE_LOCK_MS = 30 * 60 * 1000L
        const val IDS_PER_CALL = 50
        const val PROGRESS_STEP = 512 * 1024L
    }
}

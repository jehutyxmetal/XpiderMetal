package com.jehutyx.apps.xpidermetal.data.upload

import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.Uri
import android.os.PowerManager
import androidx.core.content.ContextCompat
import com.jehutyx.apps.xpidermetal.R
import com.jehutyx.apps.xpidermetal.core.model.SftpAccount
import com.jehutyx.apps.xpidermetal.core.model.SftpLibrary
import com.jehutyx.apps.xpidermetal.core.model.Track
import com.jehutyx.apps.xpidermetal.core.util.AppStrings
import com.jehutyx.apps.xpidermetal.data.jellyfin.JellyfinCatalogRepository
import com.jehutyx.apps.xpidermetal.data.jellyfin.JellyfinClient
import com.jehutyx.apps.xpidermetal.data.jellyfin.JellyfinException
import com.jehutyx.apps.xpidermetal.data.jellyfin.JellyfinRepository
import com.jehutyx.apps.xpidermetal.data.sftp.SftpClient
import com.jehutyx.apps.xpidermetal.data.sftp.SftpConnection
import com.jehutyx.apps.xpidermetal.data.sftp.SftpFailure
import com.jehutyx.apps.xpidermetal.data.sftp.SftpRepository
import com.jehutyx.apps.xpidermetal.data.sftp.SftpUploadException
import com.jehutyx.apps.xpidermetal.data.tasks.TaskIds
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

enum class SongUploadStep { CHECKING, REVIEW, UPLOADING, DONE }

enum class SongUploadOutcome { WAITING, UPLOADING, UPLOADED, SKIPPED, NOT_SENT, ERROR }

data class SongUploadRow(
    val upload: SongUpload,
    /** The answer for a song with a conflict: by default it is left out. */
    val isChosen: Boolean,
    val outcome: SongUploadOutcome = SongUploadOutcome.WAITING,
    val error: String = ""
) {
    val id: Long get() = upload.track.id
    val needsAnswer: Boolean get() = upload.conflict != null && !upload.isAlreadyThere
}

data class SongUploadState(
    val step: SongUploadStep = SongUploadStep.CHECKING,
    val tracks: List<Track> = emptyList(),
    val libraries: List<SftpLibrary> = emptyList(),
    val library: SftpLibrary? = null,
    val rows: List<SongUploadRow> = emptyList(),
    val sentBytes: Long = 0L,
    val isMetered: Boolean = false,
    /** It goes on without the dialog, only with its notification. */
    val isHidden: Boolean = false,
    val error: String? = null,
    /** What happens now in Jellyfin. */
    val note: String? = null,
    val id: Long = TaskIds.next()
) {
    val chosen: List<SongUploadRow> get() = rows.filter { it.isChosen }
    val totalBytes: Long get() = chosen.sumOf { it.upload.track.sizeBytes }
    val isRunning: Boolean get() = step == SongUploadStep.CHECKING || step == SongUploadStep.UPLOADING
    val progress: Float get() = if (totalBytes > 0) (sentBytes.toFloat() / totalBytes).coerceIn(0f, 1f) else 0f
}

/** Uploads songs one after another. Outlives the screen: [SongUploadService] keeps the app alive meanwhile. */
@Singleton
class SongUploadManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val sftpRepository: SftpRepository,
    private val planner: SongUploadPlanner,
    private val jellyfinRepository: JellyfinRepository,
    private val jellyfinCatalog: JellyfinCatalogRepository,
    private val jellyfinClient: JellyfinClient,
    private val strings: AppStrings
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var job: Job? = null

    private val _state = MutableStateFlow<SongUploadState?>(null)

    /** Null while there is nothing to show. */
    val state: StateFlow<SongUploadState?> = _state.asStateFlow()

    /** Only one at a time: with another under way, shows that one. */
    fun open(tracks: List<Track>) {
        val current = _state.value
        if (current != null && (current.isRunning || !current.isHidden)) return show()
        val local = tracks.filterNot { it.isRemote }
        val isMetered = context.getSystemService(ConnectivityManager::class.java).isActiveNetworkMetered
        _state.value = SongUploadState(tracks = local, isMetered = isMetered)
        job = scope.launch {
            val account = sftpRepository.account.first()
            _state.update { it?.copy(libraries = account?.libraries.orEmpty(), library = account?.libraries?.firstOrNull()) }
            check()
        }
    }

    fun setLibrary(library: SftpLibrary) {
        val current = _state.value ?: return
        if (current.step == SongUploadStep.UPLOADING || current.library == library) return
        job?.cancel()
        _state.value = current.copy(library = library, step = SongUploadStep.CHECKING, rows = emptyList(), error = null)
        job = scope.launch { check() }
    }

    fun setChosen(trackId: Long, isChosen: Boolean) = updateRows { row ->
        if (row.id == trackId && row.needsAnswer) row.copy(isChosen = isChosen) else row
    }

    fun setAllChosen(isChosen: Boolean) = updateRows { if (it.needsAnswer) it.copy(isChosen = isChosen) else it }

    fun start() {
        val current = _state.value ?: return
        if (current.step != SongUploadStep.REVIEW || current.chosen.isEmpty()) return
        _state.value = current.copy(step = SongUploadStep.UPLOADING, isHidden = true)
        ContextCompat.startForegroundService(context, Intent(context, SongUploadService::class.java))
        job = scope.launch { send() }
    }

    fun hide() = _state.update { it?.copy(isHidden = true) }

    fun show() = _state.update { it?.copy(isHidden = false) }

    /** What was already uploaded stays there; half a song doesn't. */
    fun close() {
        job?.cancel()
        _state.value = null
    }

    private suspend fun check() {
        val current = _state.value ?: return
        val library = current.library ?: return
        try {
            val uploads = connect { _, connection -> planner.plan(connection, library, current.tracks) }
            currentCoroutineContext().ensureActive()
            _state.update { state ->
                state?.copy(
                    step = SongUploadStep.REVIEW,
                    rows = uploads.map { SongUploadRow(it, isChosen = it.conflict == null) }
                )
            }
        } catch (e: SftpUploadException) {
            currentCoroutineContext().ensureActive()
            _state.update { it?.copy(step = SongUploadStep.DONE, error = describe(e)) }
        }
    }

    private suspend fun <T> connect(block: suspend (SftpAccount, SftpConnection) -> T): T {
        val account = sftpRepository.account.first() ?: throw SftpUploadException(SftpFailure.UNREACHABLE)
        return SftpClient.connect(account).use { block(account, it) }
    }

    private suspend fun send() {
        val current = _state.value ?: return
        val library = current.library ?: return
        updateRows { if (it.isChosen) it else it.copy(outcome = SongUploadOutcome.SKIPPED) }
        val changed = LinkedHashSet<String>()
        var stop: String? = null
        val wakeLock = context.getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "XpiderMetal:upload")
            // One release is enough, however many songs renewed it
            .apply { setReferenceCounted(false) }
        try {
            connect { _, connection ->
                var finishedBytes = 0L
                for (row in current.chosen) {
                    // Never held forever if something goes wrong
                    wakeLock.acquire(WAKE_LOCK_MS)
                    setOutcome(row.id, SongUploadOutcome.UPLOADING)
                    try {
                        val isUploaded = sendSong(connection, library, row.upload, finishedBytes)
                        if (isUploaded) changed += row.upload.folder
                        setOutcome(row.id, if (isUploaded) SongUploadOutcome.UPLOADED else SongUploadOutcome.SKIPPED)
                    } catch (e: SftpUploadException) {
                        currentCoroutineContext().ensureActive()
                        setOutcome(row.id, SongUploadOutcome.ERROR, describe(e))
                        // With the others it would be the same
                        if (e.failure != SftpFailure.NO_PERMISSION) throw e
                    } catch (e: IOException) {
                        setOutcome(row.id, SongUploadOutcome.ERROR, strings.get(R.string.save_error_read_audio))
                    } catch (e: SecurityException) {
                        setOutcome(row.id, SongUploadOutcome.ERROR, strings.get(R.string.save_error_read_audio))
                    }
                    finishedBytes += row.upload.track.sizeBytes
                    _state.update { it?.copy(sentBytes = finishedBytes) }
                }
            }
        } catch (e: SftpUploadException) {
            stop = describe(e)
        } finally {
            if (wakeLock.isHeld) wakeLock.release()
            // Also what was uploaded before the user stopped it
            if (changed.isNotEmpty()) scope.launch { tellJellyfin(library, changed) }
        }
        // If it was stopped, what is shown now may be another upload
        currentCoroutineContext().ensureActive()
        updateRows { if (it.outcome == SongUploadOutcome.WAITING) it.copy(outcome = SongUploadOutcome.NOT_SENT) else it }
        _state.update { it?.copy(step = SongUploadStep.DONE, error = stop) }
    }

    private suspend fun sendSong(connection: SftpConnection, library: SftpLibrary, upload: SongUpload, bytesBefore: Long): Boolean {
        val job = currentCoroutineContext().job
        val mustReplace = upload.conflict == SongConflict.SAME_NAME
        connection.makeFolders(library.path, upload.folder)
        val input = context.contentResolver.openInputStream(Uri.parse(upload.track.contentUri)) ?: throw IOException()
        val isUploaded = input.use { stream ->
            connection.upload(stream, "${library.path}/${upload.path}", mustReplace) { sent ->
                if (job.isActive) _state.update { it?.copy(sentBytes = bytesBefore + sent) }
                job.isActive
            }
        }
        job.ensureActive()
        if (isUploaded) sendLyrics(connection, library, upload, mustReplace)
        return isUploaded
    }

    /** The lyrics inside the song already went with it. */
    private fun sendLyrics(connection: SftpConnection, library: SftpLibrary, upload: SongUpload, mustReplace: Boolean) {
        val uri = upload.track.lrcFileUri ?: return
        val lyrics = try {
            context.contentResolver.openInputStream(Uri.parse(uri)) ?: return
        } catch (_: IOException) {
            return
        } catch (_: SecurityException) {
            return
        }
        val path = "${library.path}/${upload.path.substringBeforeLast('.')}.lrc"
        lyrics.use { connection.upload(it, path, mustReplace) { true } }
    }

    /** Asks it to look at the new songs, and reads the catalog again once it had time to. */
    private suspend fun tellJellyfin(library: SftpLibrary, folders: Set<String>) {
        val isTold = library.jellyfinPath.isNotEmpty() && try {
            jellyfinRepository.withSession { session ->
                jellyfinClient.reportChanges(session, folders.map { "${library.jellyfinPath.trimEnd('/')}/$it" })
            }
            true
        } catch (_: JellyfinException) {
            false
        }
        _state.update { it?.copy(note = strings.get(if (isTold) R.string.upload_told else R.string.upload_not_told)) }
        if (!isTold) return
        repeat(2) {
            delay(CATALOG_DELAY_MS)
            jellyfinCatalog.startSync(isAutomatic = true)
        }
    }

    private fun setOutcome(id: Long, outcome: SongUploadOutcome, error: String = "") = updateRows { row ->
        if (row.id == id) row.copy(outcome = outcome, error = error) else row
    }

    private fun updateRows(change: (SongUploadRow) -> SongUploadRow) {
        _state.update { state -> state?.copy(rows = state.rows.map(change)) }
    }

    private fun describe(e: SftpUploadException) = SftpMessages.describe(strings, e)

    private companion object {
        const val WAKE_LOCK_MS = 30 * 60 * 1000L

        /** Jellyfin waits a minute before looking at what changed. */
        const val CATALOG_DELAY_MS = 2 * 60 * 1000L
    }
}

package com.jehutyx.apps.xpidermetal.data.tags

import android.content.Context
import android.net.Uri
import com.jehutyx.apps.xpidermetal.R
import com.jehutyx.apps.xpidermetal.core.model.Track
import com.jehutyx.apps.xpidermetal.core.util.AppStrings
import com.jehutyx.apps.xpidermetal.data.audio.PlayingSongs
import com.jehutyx.apps.xpidermetal.data.lyrics.AudioWriteException
import com.jehutyx.apps.xpidermetal.data.lyrics.AudioWriteFailure
import com.jehutyx.apps.xpidermetal.data.lyrics.DocumentOpener
import com.jehutyx.apps.xpidermetal.data.lyrics.SafeFileReplacer
import com.jehutyx.apps.xpidermetal.data.scanner.SafFolderManager
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

/** [message] can be shown to the user. */
class AudioEditException(override val message: String, cause: Throwable? = null) : IOException(message, cause)

/** The only way in which the app changes audio files, one at a time and never leaving them damaged. */
@Singleton
class AudioFileWriter @Inject constructor(
    @ApplicationContext private val context: Context,
    private val safFolderManager: SafFolderManager,
    private val playingSongs: PlayingSongs,
    private val strings: AppStrings
) {
    private val mutex = Mutex()

    private val replacer = SafeFileReplacer(
        backupDir = File(context.noBackupFilesDir, "audio_write_backup"),
        opener = object : DocumentOpener {
            override fun openInput(uri: String) = context.contentResolver.openInputStream(Uri.parse(uri))
            override fun openOutput(uri: String) = context.contentResolver.openOutputStream(Uri.parse(uri), "wt")
        }
    )

    /** Restores files whose write was cut short, e.g. by the process being killed. */
    suspend fun recoverInterrupted() = exclusively {}

    /**
     * For moving or renaming files: a backup is restored to the address that the file had, so none can be
     * pending. [isPending] tells which addresses still have one.
     */
    suspend fun <T> exclusively(block: suspend (isPending: (Uri) -> Boolean) -> T): T = withContext(Dispatchers.IO) {
        mutex.withLock {
            replacer.recoverPending()
            block { replacer.isPending(it.toString()) }
        }
    }

    /**
     * Changes a copy of the file, and only replaces the original once [isRight] accepts it.
     * @throws AudioEditException if it could not be changed.
     */
    suspend fun edit(track: Track, change: (File) -> Unit, isRight: (File) -> Boolean) = exclusively {
        val document = safFolderManager.resolveTrackDirectory(track)?.find(track.fileName)
            ?: throw AudioEditException(strings.get(R.string.save_error_audio_not_found, track.fileName))
        change(document, track.fileName, track.contentUri, change, isRight)
    }

    /** One that doesn't have to be in the library. */
    suspend fun edit(document: Uri, fileName: String, change: (File) -> Unit, isRight: (File) -> Boolean) =
        exclusively { change(document, fileName, document.toString(), change, isRight) }

    private suspend fun change(document: Uri, fileName: String, playedAs: String, change: (File) -> Unit, isRight: (File) -> Boolean) {
        val workDir = File(context.cacheDir, "tag_work").apply { mkdirs() }
        val copy = File.createTempFile("edit", "." + fileName.substringAfterLast('.', "tmp"), workDir)
        try {
            context.contentResolver.openInputStream(document)?.use { input ->
                copy.outputStream().use { input.copyTo(it) }
            } ?: throw AudioEditException(strings.get(R.string.save_error_read_audio))
            if (copy.length() == 0L) throw AudioEditException(strings.get(R.string.save_error_empty_copy))
            playingSongs.whileRewriting(playedAs, copy) {
                change(copy)
                if (!isRight(copy)) throw AudioEditException(strings.get(R.string.save_error_verify))
                replacer.replace(document.toString(), copy)
            }
        } catch (e: AudioEditException) {
            throw e
        } catch (e: Exception) {
            throw AudioEditException(describe(e), e)
        } finally {
            copy.delete()
        }
    }

    private fun describe(e: Exception): String = when ((e as? AudioWriteException)?.failure) {
        AudioWriteFailure.RESTORE_PENDING -> strings.get(R.string.write_failure_restore_pending)
        AudioWriteFailure.BACKUP_FAILED -> strings.get(R.string.write_failure_backup_failed)
        AudioWriteFailure.ORIGINAL_RESTORED -> strings.get(R.string.write_failure_original_restored)
        AudioWriteFailure.BACKUP_KEPT -> strings.get(R.string.write_failure_backup_kept)
        null -> e.localizedMessage ?: e.javaClass.simpleName
    }
}

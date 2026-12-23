package com.xpidermetal.app.data.lyrics

import com.xpidermetal.app.R
import com.xpidermetal.app.core.model.LyricsKind
import com.xpidermetal.app.core.util.AppStrings
import android.content.Context
import android.net.Uri
import com.xpidermetal.app.core.model.LyricsSaveTarget
import com.xpidermetal.app.core.model.LyricsSourceType
import com.xpidermetal.app.core.model.LyricsStatus
import com.xpidermetal.app.core.model.ParsedLyrics
import com.xpidermetal.app.core.model.Track
import com.xpidermetal.app.core.util.LrcParser
import com.xpidermetal.app.data.db.TrackDao
import com.xpidermetal.app.data.scanner.SafFolderManager
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

sealed interface LyricsSaveResult {
    data class Success(val newStatus: LyricsStatus, val lrcUri: String?) : LyricsSaveResult
    data class NeedsSafPermission(val folderPath: String) : LyricsSaveResult
    data class Error(val message: String) : LyricsSaveResult
}

/**
 * Play Store compliant (SAF) lyrics reader & atomic writer:
 * - Read priority: external `.lrc` file > embedded audio tag
 * - Embedded tag writes via cache copy -> tag write -> read-back verification -> [SafeFileReplacer]
 */
@Singleton
class SafLyricsStorage @Inject constructor(
    @ApplicationContext private val context: Context,
    private val safFolderManager: SafFolderManager,
    private val tagHandler: AudioTagLyricsHandler,
    private val trackDao: TrackDao,
    private val strings: AppStrings
) {
    private val audioWriteMutex = Mutex()

    private val fileReplacer = SafeFileReplacer(
        backupDir = File(context.noBackupFilesDir, "audio_write_backup"),
        opener = object : DocumentOpener {
            override fun openInput(uri: String) = context.contentResolver.openInputStream(Uri.parse(uri))
            override fun openOutput(uri: String) = context.contentResolver.openOutputStream(Uri.parse(uri), "wt")
        }
    )

    /** Restores audio files whose tag write was cut short, e.g. by the process being killed. */
    suspend fun recoverInterruptedWrites() = withContext(Dispatchers.IO) {
        audioWriteMutex.withLock { fileReplacer.recoverPending() }
    }

    /**
     * Loads active lyrics for playback following the agreed priority:
     * external `.lrc` file first, then embedded audio tag fallback.
     */
    suspend fun loadLyricsForTrack(track: Track): ParsedLyrics? = withContext(Dispatchers.IO) {
        // 1. External .lrc priority
        val knownLrcUri = track.lrcFileUri?.let(Uri::parse)
            ?: safFolderManager.findSiblingLrcFile(track)?.uri

        if (knownLrcUri != null) {
            val lrcText = safFolderManager.readLrcText(knownLrcUri)?.trim()
            if (!lrcText.isNullOrBlank()) {
                return@withContext LrcParser.parse(lrcText, LyricsSourceType.LOCAL_LRC)
            }
        }

        // 2. Embedded tag fallback (copy contentUri stream to temp file so JAudioTagger/OpusTagCodec can inspect)
        val embeddedText = readEmbeddedLyricsViaTemp(track)
        if (!embeddedText.isNullOrBlank()) {
            return@withContext LrcParser.parse(embeddedText, LyricsSourceType.EMBEDDED_TAG)
        }

        null
    }

    suspend fun saveLyrics(
        track: Track,
        lyricsContent: String,
        target: LyricsSaveTarget,
        writeId3Sylt: Boolean
    ): LyricsSaveResult = withContext(Dispatchers.IO) {
        val cleanContent = lyricsContent.replace("\r\n", "\n").trim()
        if (cleanContent.isBlank()) {
            return@withContext LyricsSaveResult.Error(strings.get(R.string.save_error_empty_lyrics))
        }

        val dir = safFolderManager.resolveTrackDirectory(track)
            ?: return@withContext LyricsSaveResult.NeedsSafPermission(track.folderPath)

        var writtenLrcUri: String? = null
        val savedKind = if (LrcParser.isSynced(cleanContent)) LyricsKind.SYNCED else LyricsKind.PLAIN

        // Step A: Write external .lrc file if requested
        if (target == LyricsSaveTarget.LRC_FILE || target == LyricsSaveTarget.BOTH) {
            val lrcFileName = track.fileName.substringBeforeLast('.') + ".lrc"
            val existingLrc = dir.findFile(lrcFileName)
            val lrcDoc = existingLrc
                ?: dir.createFile("application/octet-stream", lrcFileName)
                ?: return@withContext LyricsSaveResult.Error(strings.get(R.string.save_error_create_lrc, lrcFileName))

            val writeOk = runCatching {
                context.contentResolver.openOutputStream(lrcDoc.uri, "wt")?.use { out ->
                    out.write(cleanContent.toByteArray(Charsets.UTF_8))
                    out.flush()
                } ?: error("openOutputStream returned null")
            }
            if (writeOk.isFailure) {
                return@withContext LyricsSaveResult.Error(
                    strings.get(R.string.save_error_write_lrc, writeOk.exceptionOrNull()?.localizedMessage.orEmpty())
                )
            }
            writtenLrcUri = lrcDoc.uri.toString()
            // Recorded now: the embedding below can still fail
            trackDao.updateLyrics(track.id, lrc = savedKind, lrcUri = writtenLrcUri, embedded = null)
        }

        // Step B: Embedded tag write via cache copy -> write -> verify -> protected SAF replace
        if (target == LyricsSaveTarget.EMBED_AUDIO || target == LyricsSaveTarget.BOTH) {
            audioWriteMutex.withLock {
                // Never derive the new file from audio that is still waiting to be restored
                fileReplacer.recoverPending()

                val audioDoc = dir.findFile(track.fileName)
                    ?: return@withContext LyricsSaveResult.Error(
                        strings.get(R.string.save_error_audio_not_found, track.fileName)
                    )

                val workDir = File(context.cacheDir, "tag_work").apply { mkdirs() }
                val tempFile = File(workDir, "${track.id}_${track.fileName}")
                try {
                    // 1. Copy original audio to temp file
                    context.contentResolver.openInputStream(audioDoc.uri)?.use { input ->
                        tempFile.outputStream().use { output -> input.copyTo(output) }
                    } ?: return@withContext LyricsSaveResult.Error(strings.get(R.string.save_error_read_audio))

                    if (tempFile.length() <= 0L) {
                        return@withContext LyricsSaveResult.Error(strings.get(R.string.save_error_empty_copy))
                    }

                    // 2. Write lyrics tags onto temp file
                    tagHandler.writeLyrics(
                        file = tempFile,
                        format = track.format,
                        lyricsContent = cleanContent,
                        writeId3Sylt = writeId3Sylt
                    )

                    // 3. Verify written tag before touching the original SAF file
                    val verified = tagHandler.readLyrics(tempFile, track.format)
                    if (verified.isNullOrBlank()) {
                        return@withContext LyricsSaveResult.Error(strings.get(R.string.save_error_verify))
                    }

                    // 4. Replace the original, keeping a backup until the result is verified
                    fileReplacer.replace(audioDoc.uri.toString(), tempFile)
                } catch (e: Exception) {
                    return@withContext LyricsSaveResult.Error(
                        strings.get(R.string.save_error_embed, track.format.displayLabel, describe(e))
                    )
                } finally {
                    tempFile.delete()
                }
            }
        }

        val newStatus = trackDao.updateLyrics(
            trackId = track.id,
            lrc = if (writtenLrcUri != null) savedKind else null,
            lrcUri = writtenLrcUri,
            embedded = if (target != LyricsSaveTarget.LRC_FILE) savedKind else null
        ) ?: track.lyricsStatus
        LyricsSaveResult.Success(newStatus, writtenLrcUri ?: track.lrcFileUri)
    }

    private fun describe(e: Exception): String = when ((e as? AudioWriteException)?.failure) {
        AudioWriteFailure.RESTORE_PENDING -> strings.get(R.string.write_failure_restore_pending)
        AudioWriteFailure.BACKUP_FAILED -> strings.get(R.string.write_failure_backup_failed)
        AudioWriteFailure.ORIGINAL_RESTORED -> strings.get(R.string.write_failure_original_restored)
        AudioWriteFailure.BACKUP_KEPT -> strings.get(R.string.write_failure_backup_kept)
        null -> e.localizedMessage ?: e.javaClass.simpleName
    }

    private fun readEmbeddedLyricsViaTemp(track: Track): String? {
        val workDir = File(context.cacheDir, "tag_read").apply { mkdirs() }
        // Its own name each time: the player and an upload can read the same song at once
        val tempFile = File.createTempFile("lyrics", "." + track.fileName.substringAfterLast('.', "tmp"), workDir)
        return try {
            context.contentResolver.openInputStream(Uri.parse(track.contentUri))?.use { input ->
                tempFile.outputStream().use { output -> input.copyTo(output) }
            } ?: return null
            tagHandler.readLyrics(tempFile, track.format)
        } catch (_: Exception) {
            null
        } finally {
            tempFile.delete()
        }
    }
}

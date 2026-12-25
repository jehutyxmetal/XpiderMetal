package com.jehutyx.apps.xpidermetal.data.lyrics

import com.jehutyx.apps.xpidermetal.R
import com.jehutyx.apps.xpidermetal.core.model.LyricsKind
import com.jehutyx.apps.xpidermetal.core.util.AppStrings
import android.content.Context
import android.net.Uri
import com.jehutyx.apps.xpidermetal.core.model.LyricsSaveTarget
import com.jehutyx.apps.xpidermetal.core.model.LyricsSourceType
import com.jehutyx.apps.xpidermetal.core.model.LyricsStatus
import com.jehutyx.apps.xpidermetal.core.model.ParsedLyrics
import com.jehutyx.apps.xpidermetal.core.model.Track
import com.jehutyx.apps.xpidermetal.core.util.LrcParser
import com.jehutyx.apps.xpidermetal.data.db.TrackDao
import com.jehutyx.apps.xpidermetal.data.scanner.SafFolderManager
import com.jehutyx.apps.xpidermetal.data.tags.AudioEditException
import com.jehutyx.apps.xpidermetal.data.tags.AudioFileWriter
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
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
 * - Embedded tag writes via [AudioFileWriter]
 */
@Singleton
class SafLyricsStorage @Inject constructor(
    @ApplicationContext private val context: Context,
    private val safFolderManager: SafFolderManager,
    private val tagHandler: AudioTagLyricsHandler,
    private val audioFileWriter: AudioFileWriter,
    private val trackDao: TrackDao,
    private val strings: AppStrings
) {
    /**
     * Loads active lyrics for playback following the agreed priority:
     * external `.lrc` file first, then embedded audio tag fallback.
     */
    suspend fun loadLyricsForTrack(track: Track): ParsedLyrics? = withContext(Dispatchers.IO) {
        // 1. External .lrc priority
        val knownLrcUri = track.lrcFileUri?.let(Uri::parse)
            ?: safFolderManager.findSiblingLrcFile(track)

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
            val lrcDoc = dir.find(lrcFileName)
                ?: dir.create(lrcFileName)
                ?: return@withContext LyricsSaveResult.Error(strings.get(R.string.save_error_create_lrc, lrcFileName))

            val writeOk = runCatching {
                context.contentResolver.openOutputStream(lrcDoc, "wt")?.use { out ->
                    out.write(cleanContent.toByteArray(Charsets.UTF_8))
                    out.flush()
                } ?: error("openOutputStream returned null")
            }
            if (writeOk.isFailure) {
                return@withContext LyricsSaveResult.Error(
                    strings.get(R.string.save_error_write_lrc, writeOk.exceptionOrNull()?.localizedMessage.orEmpty())
                )
            }
            writtenLrcUri = lrcDoc.toString()
            // Recorded now: the embedding below can still fail
            trackDao.updateLyrics(track.id, lrc = savedKind, lrcUri = writtenLrcUri, embedded = null)
        }

        // Step B: Embedded tag
        if (target == LyricsSaveTarget.EMBED_AUDIO || target == LyricsSaveTarget.BOTH) {
            try {
                audioFileWriter.edit(
                    track = track,
                    change = { tagHandler.writeLyrics(it, track.format, cleanContent, writeId3Sylt) },
                    isRight = { !tagHandler.readLyrics(it, track.format).isNullOrBlank() }
                )
            } catch (e: AudioEditException) {
                return@withContext LyricsSaveResult.Error(
                    strings.get(R.string.save_error_embed, track.format.displayLabel, e.message)
                )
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

    /** Both the .lrc file and those inside the song. */
    suspend fun deleteLyrics(track: Track): LyricsSaveResult = withContext(Dispatchers.IO) {
        val dir = safFolderManager.resolveTrackDirectory(track)
            ?: return@withContext LyricsSaveResult.NeedsSafPermission(track.folderPath)
        val lrc = dir.find(track.fileName.substringBeforeLast('.') + ".lrc")
        if (lrc != null && !safFolderManager.deleteDocument(lrc)) {
            return@withContext LyricsSaveResult.Error(strings.get(R.string.lyrics_delete_error))
        }
        trackDao.forgetLyrics(track.id, alsoEmbedded = false)

        if (!readEmbeddedLyricsViaTemp(track).isNullOrBlank()) {
            try {
                audioFileWriter.edit(
                    track = track,
                    change = { tagHandler.removeLyrics(it, track.format) },
                    isRight = { tagHandler.isWithoutLyrics(it, track.format) }
                )
            } catch (e: AudioEditException) {
                return@withContext LyricsSaveResult.Error("${strings.get(R.string.lyrics_delete_error)} ${e.message}")
            }
        }
        trackDao.forgetLyrics(track.id, alsoEmbedded = true)
        LyricsSaveResult.Success(LyricsStatus.NONE, null)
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

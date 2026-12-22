package com.xpidermetal.app.data.lyrics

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
 * - Atomic embedded tag writes via cache copy -> tag write -> read-back verification -> SAF write
 */
@Singleton
class SafLyricsStorage @Inject constructor(
    @ApplicationContext private val context: Context,
    private val safFolderManager: SafFolderManager,
    private val tagHandler: AudioTagLyricsHandler,
    private val trackDao: TrackDao
) {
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
            return@withContext LyricsSaveResult.Error("La letra está vacía.")
        }

        val dir = safFolderManager.resolveTrackDirectory(track)
            ?: return@withContext LyricsSaveResult.NeedsSafPermission(track.folderPath)

        var resultingLrcUri: String? = track.lrcFileUri
        val isSynced = LrcParser.isSynced(cleanContent)

        // Step A: Write external .lrc file if requested
        if (target == LyricsSaveTarget.LRC_FILE || target == LyricsSaveTarget.BOTH) {
            val lrcFileName = track.fileName.substringBeforeLast('.') + ".lrc"
            val existingLrc = dir.findFile(lrcFileName)
            val lrcDoc = existingLrc
                ?: dir.createFile("application/octet-stream", lrcFileName)
                ?: return@withContext LyricsSaveResult.Error("No se pudo crear $lrcFileName en la carpeta SAF.")

            val writeOk = runCatching {
                context.contentResolver.openOutputStream(lrcDoc.uri, "wt")?.use { out ->
                    out.write(cleanContent.toByteArray(Charsets.UTF_8))
                    out.flush()
                } ?: error("No se pudo abrir OutputStream para .lrc")
            }
            if (writeOk.isFailure) {
                return@withContext LyricsSaveResult.Error(
                    "Error al guardar .lrc: ${writeOk.exceptionOrNull()?.localizedMessage}"
                )
            }
            resultingLrcUri = lrcDoc.uri.toString()
        }

        // Step B: Atomic embedded tag write via cache copy -> write -> verify -> SAF copyback
        if (target == LyricsSaveTarget.EMBED_AUDIO || target == LyricsSaveTarget.BOTH) {
            val audioDoc = dir.findFile(track.fileName)
                ?: return@withContext LyricsSaveResult.Error(
                    "No se encontró ${track.fileName} dentro de la carpeta SAF autorizada."
                )

            val workDir = File(context.cacheDir, "tag_work").apply { mkdirs() }
            val tempFile = File(workDir, "${track.id}_${track.fileName}")
            try {
                // 1. Copy original audio to temp file
                context.contentResolver.openInputStream(audioDoc.uri)?.use { input ->
                    tempFile.outputStream().use { output -> input.copyTo(output) }
                } ?: return@withContext LyricsSaveResult.Error("No se pudo leer el archivo de audio para incrustar tags.")

                if (tempFile.length() <= 0L) {
                    return@withContext LyricsSaveResult.Error("Copia temporal vacía; se abortó la escritura para proteger el audio.")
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
                    return@withContext LyricsSaveResult.Error("Verificación fallida tras escribir el tag; archivo original intacto.")
                }

                // 4. Write verified file back to SAF DocumentFile
                context.contentResolver.openOutputStream(audioDoc.uri, "wt")?.use { out ->
                    tempFile.inputStream().use { inp -> inp.copyTo(out) }
                    out.flush()
                } ?: return@withContext LyricsSaveResult.Error("No se pudo escribir de vuelta al archivo SAF.")
            } catch (e: Exception) {
                return@withContext LyricsSaveResult.Error(
                    "Error al incrustar letra en ${track.format.displayLabel}: ${e.localizedMessage ?: e.javaClass.simpleName}"
                )
            } finally {
                tempFile.delete()
            }
        }

        val newStatus = computeNewLyricsStatus(track.lyricsStatus, target, isSynced)
        trackDao.updateLyricsStatus(track.id, newStatus.name, resultingLrcUri)
        LyricsSaveResult.Success(newStatus, resultingLrcUri)
    }

    private fun readEmbeddedLyricsViaTemp(track: Track): String? {
        val workDir = File(context.cacheDir, "tag_read").apply { mkdirs() }
        val tempFile = File(workDir, "${track.id}_${track.fileName}")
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

    private fun computeNewLyricsStatus(
        previous: LyricsStatus,
        target: LyricsSaveTarget,
        isSynced: Boolean
    ): LyricsStatus = when (target) {
        LyricsSaveTarget.BOTH -> if (isSynced) LyricsStatus.BOTH_SYNCED else LyricsStatus.PLAIN_LRC
        LyricsSaveTarget.LRC_FILE -> when {
            isSynced && previous.hasEmbeddedLyrics -> LyricsStatus.BOTH_SYNCED
            isSynced -> LyricsStatus.SYNCED_LRC
            else -> LyricsStatus.PLAIN_LRC
        }
        LyricsSaveTarget.EMBED_AUDIO -> when {
            isSynced && previous.hasLrcFile -> LyricsStatus.BOTH_SYNCED
            isSynced -> LyricsStatus.SYNCED_EMBEDDED
            else -> LyricsStatus.PLAIN_EMBEDDED
        }
    }
}

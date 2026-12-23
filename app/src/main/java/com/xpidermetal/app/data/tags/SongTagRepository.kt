package com.xpidermetal.app.data.tags

import android.content.Context
import android.net.Uri
import coil.imageLoader
import com.xpidermetal.app.core.model.Track
import com.xpidermetal.app.core.util.TagText
import com.xpidermetal.app.data.repository.LibraryRepository
import com.xpidermetal.app.data.scanner.MediaFileIndex
import com.xpidermetal.app.player.CarCovers
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

/** @property albumArtist blank if it has none. */
data class TaggedTrack(val track: Track, val albumArtist: String)

class SongTags(val fields: Map<SongField, String>, val cover: ByteArray?)

/** How many songs were changed, and why the others were not. */
data class TagSaveResult(val saved: Int, val errors: List<String>)

@Singleton
class SongTagRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val tagHandler: SongTagHandler,
    private val audioFileWriter: AudioFileWriter,
    private val mediaIndex: MediaFileIndex,
    private val libraryRepository: LibraryRepository
) {
    // Leaving the screen must not leave an album half done
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** Null if the file can't be read. */
    suspend fun load(track: Track): SongTags? = withContext(Dispatchers.IO) {
        val copy = File.createTempFile("tags", "." + track.fileName.substringAfterLast('.', "tmp"), context.cacheDir)
        try {
            context.contentResolver.openInputStream(Uri.parse(track.contentUri))?.use { input ->
                copy.outputStream().use { input.copyTo(it) }
            } ?: return@withContext null
            SongTags(tagHandler.read(copy, track.format), tagHandler.readCover(copy, track.format))
        } catch (_: Exception) {
            null
        } finally {
            copy.delete()
        }
    }

    /**
     * With what the files say. Android gets some accents wrong and doesn't find the year in every format,
     * which is not good enough for naming files.
     */
    suspend fun withFileTags(tracks: List<Track>): List<TaggedTrack> = withContext(Dispatchers.IO) {
        val paths = mediaIndex.paths(tracks.map { it.id })
        tracks.map { track ->
            ensureActive()
            val tags = paths[track.id]?.let { path -> runCatching { tagHandler.read(File(path), track.format) }.getOrNull() }
                ?: return@map TaggedTrack(track, albumArtist = "")
            fun text(field: SongField, known: String) = TagText.better(tags[field].orEmpty(), known) ?: known
            fun number(field: SongField, known: Int) = tags[field]?.let { DIGITS.find(it) }?.value?.toIntOrNull() ?: known
            TaggedTrack(
                track.copy(
                    title = text(SongField.TITLE, track.title),
                    artist = text(SongField.ARTIST, track.artist),
                    album = text(SongField.ALBUM, track.album),
                    genre = text(SongField.GENRE, track.genre),
                    year = number(SongField.YEAR, track.year),
                    trackNumber = number(SongField.TRACK, track.trackNumber)
                ),
                albumArtist = tags[SongField.ALBUM_ARTIST].orEmpty()
            )
        }
    }

    suspend fun readImage(uri: Uri): CoverImage? = withContext(Dispatchers.IO) {
        try {
            context.contentResolver.openInputStream(uri)?.use { it.readBytes() }?.let(CoverImages::prepare)
        } catch (_: IOException) {
            null
        } catch (_: SecurityException) {
            null
        }
    }

    /** The same change in each of the [tracks]. */
    suspend fun save(
        tracks: List<Track>,
        fields: Map<SongField, String>,
        cover: CoverImage?,
        onProgress: (Int) -> Unit = {}
    ): TagSaveResult = scope.async {
        val saved = mutableListOf<Track>()
        val errors = mutableListOf<String>()
        tracks.forEachIndexed { index, track ->
            onProgress(index)
            try {
                audioFileWriter.edit(
                    track = track,
                    change = { tagHandler.write(it, track.format, fields, cover) },
                    isRight = { file ->
                        val written = tagHandler.read(file, track.format)
                        fields.all { (field, value) -> isSame(field, written[field].orEmpty(), value.trim()) } &&
                            (cover == null || tagHandler.readCover(file, track.format)?.contentEquals(cover.bytes) == true)
                    }
                )
                saved += track
            } catch (e: AudioEditException) {
                errors += e.message
            }
        }
        if (saved.isNotEmpty()) {
            mediaIndex.filesChanged(mediaIndex.paths(saved.map { it.id }).values.toList())
            libraryRepository.scanLibrary()
            // The address of a cover stays the same when the image changes
            if (cover != null) {
                context.imageLoader.memoryCache?.clear()
                CarCovers.forgetDrawn(context)
            }
        }
        TagSaveResult(saved.size, errors.distinct())
    }.await()

    /** Some formats keep "03" as "3". */
    private fun isSame(field: SongField, written: String, wanted: String): Boolean =
        written == wanted || field.isNumber && written.toIntOrNull() != null && written.toIntOrNull() == wanted.toIntOrNull()

    private companion object {
        /** The year of a date, or the number of "3/12". */
        val DIGITS = Regex("""\d{1,4}""")
    }
}

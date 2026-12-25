package com.jehutyx.apps.xpidermetal.data.tags

import android.content.Context
import android.net.Uri
import coil.imageLoader
import com.jehutyx.apps.xpidermetal.core.model.Track
import com.jehutyx.apps.xpidermetal.core.util.TagText
import com.jehutyx.apps.xpidermetal.data.repository.LibraryRepository
import com.jehutyx.apps.xpidermetal.data.scanner.MediaFileIndex
import com.jehutyx.apps.xpidermetal.player.CarCovers
import com.jehutyx.apps.xpidermetal.R
import com.jehutyx.apps.xpidermetal.core.util.AppStrings
import com.jehutyx.apps.xpidermetal.data.tasks.TaskFailure
import com.jehutyx.apps.xpidermetal.data.tasks.TaskKind
import com.jehutyx.apps.xpidermetal.data.tasks.TaskQueue
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CompletableDeferred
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
    private val libraryRepository: LibraryRepository,
    private val queue: TaskQueue,
    private val strings: AppStrings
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
    ): TagSaveResult = editAll(tracks, isCoverChanged = cover != null, onProgress) { write(it, fields, cover) }

    /**
     * Another change in each song. A cover that can't be downloaded doesn't stop the rest of what is new for that song.
     * [coverOf] gives null when it has none.
     */
    suspend fun saveEach(
        changes: Map<Track, Map<SongField, String>>,
        title: String,
        coverOf: suspend (Track) -> CoverImage?,
        onProgress: (Int) -> Unit
    ): TagSaveResult = editAll(changes.keys.toList(), isCoverChanged = true, onProgress, title) { track ->
        val fields = changes.getValue(track)
        val cover = coverOf(track)
        if (fields.isEmpty() && cover == null) throw AudioEditException(strings.get(R.string.cover_failed))
        write(track, fields, cover)
    }

    private suspend fun write(track: Track, fields: Map<SongField, String>, cover: CoverImage?) = audioFileWriter.edit(
        track = track,
        change = { tagHandler.write(it, track.format, fields, cover) },
        isRight = { file ->
            val written = tagHandler.read(file, track.format)
            fields.all { (field, value) -> isSame(field, written[field].orEmpty(), value.trim()) } &&
                (cover == null || tagHandler.readCover(file, track.format)?.contentEquals(cover.bytes) == true)
        }
    )

    /** All the images inside the file, the cover first. Empty if it can't be read. */
    suspend fun pictures(track: Track): List<SongPicture> = withContext(Dispatchers.IO) {
        val path = mediaIndex.paths(listOf(track.id))[track.id] ?: return@withContext emptyList()
        runCatching { tagHandler.readPictures(File(path), track.format) }.getOrDefault(emptyList())
    }

    /** One more, which doesn't take the place of the cover. */
    suspend fun addPicture(track: Track, image: CoverImage): TagSaveResult =
        editPictures(listOf(track), {}) { SongPicture.with(it, image) }

    suspend fun addPictures(track: Track, images: List<CoverImage>): TagSaveResult =
        editPictures(listOf(track), {}) { images.fold(it, SongPicture::with) }

    suspend fun removePicture(track: Track, picture: SongPicture): TagSaveResult =
        editPictures(listOf(track), {}) { SongPicture.without(it, picture.image) }

    /** The cover of each of the [tracks]. The one that each had stays as one of its other images. */
    suspend fun setFrontCover(tracks: List<Track>, picture: SongPicture, onProgress: (Int) -> Unit): TagSaveResult =
        editPictures(tracks, onProgress) { SongPicture.withFront(it, picture.image) }

    private suspend fun editPictures(
        tracks: List<Track>,
        onProgress: (Int) -> Unit,
        arrange: (List<SongPicture>) -> List<SongPicture>
    ): TagSaveResult = editAll(tracks, isCoverChanged = true, onProgress) { track ->
        var wanted = emptyList<SongPicture>()
        audioFileWriter.edit(
            track = track,
            change = { file ->
                wanted = arrange(tagHandler.readPictures(file, track.format))
                tagHandler.writePictures(file, track.format, wanted)
            },
            isRight = { file ->
                val written = tagHandler.readPictures(file, track.format)
                written.size == wanted.size && written.zip(wanted).all { (a, b) -> a.image.bytes.contentEquals(b.image.bytes) }
            }
        )
    }

    /** One after another, also when some of them fail. */
    private suspend fun editAll(
        tracks: List<Track>,
        isCoverChanged: Boolean,
        onProgress: (Int) -> Unit,
        title: String = tracks.first().album,
        edit: suspend (Track) -> Unit
    ): TagSaveResult {
        if (tracks.size == 1) return scope.async { editEach(tracks, isCoverChanged, onProgress, edit) }.await()
        val result = CompletableDeferred<TagSaveResult>()
        // It can't be stopped: a file would be left half written
        queue.start(TaskKind.TAGS, title = title, canCancel = false) {
            val saved = editEach(
                tracks, isCoverChanged,
                onProgress = { done ->
                    show(strings.get(R.string.task_of, done, tracks.size), done.toFloat() / tracks.size)
                    onProgress(done)
                },
                edit
            ).also(result::complete)
            if (saved.errors.isNotEmpty()) throw TaskFailure(saved.errors.joinToString("\n"))
            strings.plural(R.plurals.songs, saved.saved)
        }
        return result.await()
    }

    private suspend fun editEach(
        tracks: List<Track>,
        isCoverChanged: Boolean,
        onProgress: (Int) -> Unit,
        edit: suspend (Track) -> Unit
    ): TagSaveResult = withContext(Dispatchers.IO) {
        val saved = mutableListOf<Track>()
        val errors = mutableListOf<String>()
        tracks.forEachIndexed { index, track ->
            onProgress(index)
            try {
                edit(track)
                saved += track
            } catch (e: AudioEditException) {
                errors += e.message
            }
        }
        if (saved.isNotEmpty()) {
            mediaIndex.filesChanged(mediaIndex.paths(saved.map { it.id }).values.toList())
            libraryRepository.scanLibrary()
            // The address of a cover stays the same when the image changes
            if (isCoverChanged) {
                context.imageLoader.memoryCache?.clear()
                CarCovers.forgetDrawn(context)
            }
        }
        TagSaveResult(saved.size, errors.distinct())
    }

    /** Some formats keep "03" as "3". */
    private fun isSame(field: SongField, written: String, wanted: String): Boolean =
        written == wanted || field.isNumber && written.toIntOrNull() != null && written.toIntOrNull() == wanted.toIntOrNull()

    private companion object {
        /** The year of a date, or the number of "3/12". */
        val DIGITS = Regex("""\d{1,4}""")
    }
}

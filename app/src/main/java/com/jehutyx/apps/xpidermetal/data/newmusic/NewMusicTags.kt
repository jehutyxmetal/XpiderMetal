package com.jehutyx.apps.xpidermetal.data.newmusic

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import com.jehutyx.apps.xpidermetal.core.model.AudioFormat
import com.jehutyx.apps.xpidermetal.core.model.Track
import com.jehutyx.apps.xpidermetal.core.util.AudioFormatDetector
import com.jehutyx.apps.xpidermetal.core.util.MissingInfo
import com.jehutyx.apps.xpidermetal.core.util.NewFile
import com.jehutyx.apps.xpidermetal.core.util.NewFileKind
import com.jehutyx.apps.xpidermetal.core.util.SongClue
import com.jehutyx.apps.xpidermetal.data.scanner.SafTree
import com.jehutyx.apps.xpidermetal.data.tags.AudioEditException
import com.jehutyx.apps.xpidermetal.data.tags.AudioFileWriter
import com.jehutyx.apps.xpidermetal.data.tags.CoverImage
import com.jehutyx.apps.xpidermetal.data.tags.CoverImages
import com.jehutyx.apps.xpidermetal.data.tags.IncompleteSong
import com.jehutyx.apps.xpidermetal.data.tags.SongField
import com.jehutyx.apps.xpidermetal.data.tags.SongTagHandler
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/** What a file says about itself. [isReadable] is false for one that is damaged: nothing could be written in it either. */
data class NewSongInfo(val tags: Map<SongField, String>, val hasCover: Boolean, val durationMs: Long, val isReadable: Boolean = true) {
    val missing: Set<MissingInfo> get() = if (isReadable) MissingInfo.of(tags, hasCover) else emptySet()

    fun text(field: SongField): String = tags[field].orEmpty()

    /** As the rest of the app knows the songs. It has no id of its own, because it may not be in the library. */
    fun asTrack(file: NewFile): Track = Track(
        id = 0L, contentUri = "", title = text(SongField.TITLE), artist = text(SongField.ARTIST), album = text(SongField.ALBUM), albumId = 0L,
        albumArtUri = null, genre = text(SongField.GENRE), durationMs = durationMs, trackNumber = number(SongField.TRACK), year = number(SongField.YEAR),
        folderPath = file.folder, fileName = file.name, format = formatOf(file), bitrateKbps = 0, sizeBytes = 0L, dateAddedSec = 0L
    )

    fun asIncomplete(file: NewFile) = IncompleteSong(asTrack(file), missing, SongClue.of(tags, file.name, file.folder, durationMs))

    /** The year of a date, or the number of "3/12". */
    private fun number(field: SongField): Int = DIGITS.find(text(field))?.value?.toIntOrNull() ?: 0

    companion object {
        private val DIGITS = Regex("""\d{1,4}""")

        fun formatOf(file: NewFile): AudioFormat = AudioFormatDetector.detect(file.name, null)
    }
}

/** Reads and writes the songs of the new music by their files, because the library doesn't have to know them. */
@Singleton
class NewMusicTags @Inject constructor(
    @ApplicationContext private val context: Context,
    private val tagHandler: SongTagHandler,
    private val audioFileWriter: AudioFileWriter
) {
    suspend fun read(tree: SafTree, file: NewFile): NewSongInfo = withContext(Dispatchers.IO) {
        val duration = durationOf(tree.uriOf(file.id))
        val found = runCatching { withFile(tree, file) { tagHandler.readWithCover(it, NewSongInfo.formatOf(file)) } }.getOrNull()
        NewSongInfo(found?.first.orEmpty(), found?.second == true, duration, isReadable = found != null)
    }

    /** An image, ready to go inside a song. Null if it is not one. */
    suspend fun image(tree: SafTree, file: NewFile): CoverImage? = withContext(Dispatchers.IO) {
        CoverImages.prepare(tree.openInput(file.id).use { it.readBytes() })
    }

    /** That of a song, or an image itself. Null if it has none. */
    suspend fun cover(tree: SafTree, file: NewFile, side: Int): Bitmap? = withContext(Dispatchers.IO) {
        runCatching {
            val bytes = when (file.kind) {
                NewFileKind.IMAGE -> tree.openInput(file.id).use { it.readBytes() }
                else -> withFile(tree, file) { tagHandler.readCover(it, NewSongInfo.formatOf(file)) } ?: return@runCatching null
            }
            val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
            options.inSampleSize = (minOf(options.outWidth, options.outHeight) / side).coerceAtLeast(1).takeHighestOneBit()
            options.inJustDecodeBounds = false
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
        }.getOrNull()
    }

    private fun <T> withFile(tree: SafTree, file: NewFile, read: (File) -> T): T {
        // Android lets it read the songs of the phone even in folders that it can't list
        tree.fileOf(file.id)?.takeIf { it.canRead() }?.let { return read(it) }
        val copy = File.createTempFile("new", "." + file.name.substringAfterLast('.', "tmp"), context.cacheDir)
        try {
            tree.openInput(file.id).use { input -> copy.outputStream().use { input.copyTo(it) } }
            return read(copy)
        } finally {
            copy.delete()
        }
    }

    private fun durationOf(uri: Uri): Long = runCatching {
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(context, uri)
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()
        } finally {
            retriever.release()
        }
    }.getOrNull() ?: 0L

    /** @throws AudioEditException if it could not be changed, and then the file is as it was */
    suspend fun write(tree: SafTree, file: NewFile, fields: Map<SongField, String>, cover: CoverImage?) {
        val format = NewSongInfo.formatOf(file)
        audioFileWriter.edit(
            document = tree.uriOf(file.id),
            fileName = file.name,
            change = { tagHandler.write(it, format, fields, cover) },
            isRight = { copy ->
                val written = tagHandler.read(copy, format)
                fields.all { (field, value) -> isSame(field, written[field].orEmpty(), value.trim()) } &&
                    (cover == null || tagHandler.readCover(copy, format)?.contentEquals(cover.bytes) == true)
            }
        )
    }

    /** Some formats keep "03" as "3". */
    private fun isSame(field: SongField, written: String, wanted: String): Boolean =
        written == wanted || field.isNumber && written.toIntOrNull() != null && written.toIntOrNull() == wanted.toIntOrNull()
}

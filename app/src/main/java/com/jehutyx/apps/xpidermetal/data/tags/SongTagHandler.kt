package com.jehutyx.apps.xpidermetal.data.tags

import com.jehutyx.apps.xpidermetal.core.model.AudioFormat
import com.jehutyx.apps.xpidermetal.data.lyrics.OpusTagCodec
import org.jaudiotagger.audio.AudioFileIO
import org.jaudiotagger.tag.FieldKey
import org.jaudiotagger.tag.Tag
import org.jaudiotagger.tag.TagField
import org.jaudiotagger.tag.TagOptionSingleton
import org.jaudiotagger.tag.flac.FlacTag
import org.jaudiotagger.tag.images.AndroidArtwork
import org.jaudiotagger.tag.vorbiscomment.VorbisCommentFieldKey
import org.jaudiotagger.tag.vorbiscomment.VorbisCommentTag
import java.io.File
import java.nio.ByteBuffer
import java.util.Base64
import java.util.logging.Level
import java.util.logging.Logger
import javax.inject.Inject
import javax.inject.Singleton

/** What can be edited of a song. The names are those of the Vorbis comments. */
enum class SongField(internal val key: FieldKey, internal val comment: String) {
    TITLE(FieldKey.TITLE, "TITLE"),
    ARTIST(FieldKey.ARTIST, "ARTIST"),
    ALBUM(FieldKey.ALBUM, "ALBUM"),
    ALBUM_ARTIST(FieldKey.ALBUM_ARTIST, "ALBUMARTIST"),
    YEAR(FieldKey.YEAR, "DATE"),
    TRACK(FieldKey.TRACK, "TRACKNUMBER"),
    GENRE(FieldKey.GENRE, "GENRE"),
    DISC(FieldKey.DISC_NO, "DISCNUMBER"),
    COMPOSER(FieldKey.COMPOSER, "COMPOSER"),
    LYRICIST(FieldKey.LYRICIST, "LYRICIST"),
    LABEL(FieldKey.RECORD_LABEL, "LABEL"),
    BPM(FieldKey.BPM, "BPM"),
    COMMENT(FieldKey.COMMENT, "COMMENT");

    val isNumber: Boolean get() = this == YEAR || this == TRACK || this == DISC || this == BPM

    /** Whether only the advanced editor shows it. */
    val isAdvanced: Boolean get() = ordinal > GENRE.ordinal
}

/** An image ready to go inside a file, always JPEG or PNG. */
class CoverImage(val bytes: ByteArray, val mimeType: String, val width: Int, val height: Int)

/** One of the images inside a file. [type] is what it shows, with the numbers of ID3; M4A doesn't tell it. */
class SongPicture(val image: CoverImage, val type: Int) {
    companion object {
        const val OTHER = 0
        const val FRONT = 3
        const val ILLUSTRATION = 18

        /** With [front] as the only front cover. None of the others is lost. */
        fun withFront(pictures: List<SongPicture>, front: CoverImage): List<SongPicture> =
            listOf(SongPicture(front, FRONT)) + pictures.filterNot { it.image.bytes.contentEquals(front.bytes) }
                .map { if (it.type == FRONT) SongPicture(it.image, OTHER) else it }

        /** After those that there are, or as the cover if there is none. */
        fun with(pictures: List<SongPicture>, image: CoverImage): List<SongPicture> = when {
            pictures.isEmpty() -> listOf(SongPicture(image, FRONT))
            pictures.any { it.image.bytes.contentEquals(image.bytes) } -> pictures
            else -> pictures + SongPicture(image, ILLUSTRATION)
        }

        /** If it was the cover, the next one takes its place. */
        fun without(pictures: List<SongPicture>, image: CoverImage): List<SongPicture> =
            pictures.filterNot { it.image.bytes.contentEquals(image.bytes) }.mapIndexed { index, picture ->
                if (index == 0 && picture.type != FRONT) SongPicture(picture.image, FRONT) else picture
            }
    }
}

/** Titles, names and covers inside MP3, FLAC, M4A, OGG and Opus files. Everything else in them is kept. */
@Singleton
class SongTagHandler @Inject constructor() {
    init {
        Logger.getLogger("org.jaudiotagger").level = Level.OFF
        TagOptionSingleton.getInstance().isAndroid = true
    }

    /** Blank for what the file doesn't have. */
    fun read(file: File, format: AudioFormat): Map<SongField, String> {
        if (format == AudioFormat.OPUS) {
            val comments = OpusTagCodec.readComments(file).orEmpty()
            return SongField.entries.associateWith { field ->
                comments.find { it.first.equals(field.comment, ignoreCase = true) }?.second.orEmpty().trim()
            }
        }
        val tag = AudioFileIO.read(file).tag
        return SongField.entries.associateWith { tag?.getFirst(it.key).orEmpty().trim() }
    }

    /** What [read] gives, and whether it has a cover, reading the file only once. */
    fun readWithCover(file: File, format: AudioFormat): Pair<Map<SongField, String>, Boolean> {
        if (format == AudioFormat.OPUS) return read(file, format) to (readCover(file, format) != null)
        val tag = AudioFileIO.read(file).tag
        val fields = SongField.entries.associateWith { tag?.getFirst(it.key).orEmpty().trim() }
        return fields to (runCatching { tag?.firstArtwork?.binaryData }.getOrNull()?.isNotEmpty() == true)
    }

    fun readCover(file: File, format: AudioFormat): ByteArray? = runCatching {
        if (format == AudioFormat.OPUS) {
            OpusTagCodec.readComments(file)?.find { it.first.equals(PICTURE, ignoreCase = true) }
                ?.let { pictureData(Base64.getMimeDecoder().decode(it.second)) }
        } else {
            AudioFileIO.read(file).tag?.firstArtwork?.binaryData
        }
    }.getOrNull()?.takeIf { it.isNotEmpty() }

    /** The front cover first, and the others in the order of the file. */
    fun readPictures(file: File, format: AudioFormat): List<SongPicture> {
        val pictures = if (format == AudioFormat.OPUS) {
            OpusTagCodec.readComments(file).orEmpty().filter { it.first.equals(PICTURE, ignoreCase = true) }
                .map { pictureOf(Base64.getMimeDecoder().decode(it.second)) }
        } else {
            AudioFileIO.read(file).tag?.artworkList.orEmpty().filter { !it.isLinked && it.binaryData != null }.map {
                SongPicture(CoverImage(it.binaryData, it.mimeType.orEmpty(), it.width, it.height), it.pictureType)
            }
        }
        return pictures.filter { it.image.bytes.isNotEmpty() }.sortedByDescending { it.type == SongPicture.FRONT }
    }

    /** Instead of those that there are. */
    fun writePictures(file: File, format: AudioFormat, pictures: List<SongPicture>) {
        if (format == AudioFormat.OPUS) {
            OpusTagCodec.updateComments(file) { comments ->
                comments.filterNot { it.first.uppercase() in OPUS_COVERS } +
                    pictures.map { PICTURE to Base64.getEncoder().encodeToString(pictureBlock(it.image, it.type)) }
            }
            return
        }
        val audio = AudioFileIO.read(file)
        val tag = audio.tagOrCreateAndSetDefault
        tag.deleteArtworkField()
        pictures.forEachIndexed { index, picture ->
            // ID3 wants a different description in each one
            tag.addField(pictureField(tag, picture.image, picture.type, if (index == 0) "" else "Image ${index + 1}"))
        }
        audio.commit()
    }

    /** Only touches what is in [fields]; a blank value removes that one. */
    fun write(file: File, format: AudioFormat, fields: Map<SongField, String>, cover: CoverImage?) {
        if (format == AudioFormat.OPUS) {
            OpusTagCodec.updateComments(file) { comments ->
                val replaced = fields.keys.mapTo(HashSet()) { it.comment }
                if (cover != null) replaced += OPUS_COVERS
                comments.filterNot { it.first.uppercase() in replaced } +
                    fields.filterValues { it.isNotBlank() }.map { (field, value) -> field.comment to value.trim() } +
                    listOfNotNull(cover?.let { PICTURE to Base64.getEncoder().encodeToString(pictureBlock(it)) })
            }
            return
        }
        val audio = AudioFileIO.read(file)
        val tag = audio.tagOrCreateAndSetDefault
        fields.forEach { (field, value) ->
            if (value.isBlank()) tag.deleteField(field.key) else tag.setField(field.key, value.trim())
        }
        cover?.let { putCover(tag, it) }
        audio.commit()
    }

    private fun putCover(tag: Tag, cover: CoverImage) {
        tag.deleteArtworkField()
        tag.setField(pictureField(tag, cover, SongPicture.FRONT, ""))
    }

    private fun pictureField(tag: Tag, image: CoverImage, type: Int, text: String): TagField = when (tag) {
        // The common way needs classes that Android doesn't have to find out the size of the image
        is FlacTag -> tag.createArtworkField(image.bytes, type, image.mimeType, text, image.width, image.height, 24, 0)
        is VorbisCommentTag -> tag.createField(
            VorbisCommentFieldKey.METADATA_BLOCK_PICTURE, Base64.getEncoder().encodeToString(pictureBlock(image, type))
        )
        else -> tag.createField(
            AndroidArtwork().apply {
                binaryData = image.bytes
                mimeType = image.mimeType
                description = text
                pictureType = type
            }
        )
    }

    internal companion object {
        private const val PICTURE = "METADATA_BLOCK_PICTURE"
        private val OPUS_COVERS = setOf(PICTURE, "COVERART", "COVERARTMIME")

        /** The picture block of FLAC, which OGG and Opus have inside a comment. */
        fun pictureBlock(cover: CoverImage, type: Int = SongPicture.FRONT): ByteArray {
            val mime = cover.mimeType.toByteArray(Charsets.US_ASCII)
            return ByteBuffer.allocate(32 + mime.size + cover.bytes.size)
                .putInt(type)
                .putInt(mime.size).put(mime)
                .putInt(0) // description
                .putInt(cover.width).putInt(cover.height).putInt(24).putInt(0)
                .putInt(cover.bytes.size).put(cover.bytes)
                .array()
        }

        fun pictureOf(block: ByteArray): SongPicture {
            val buffer = ByteBuffer.wrap(block)
            fun bytes() = ByteArray(buffer.getInt()).also(buffer::get)
            val type = buffer.getInt()
            val mimeType = bytes().toString(Charsets.US_ASCII)
            bytes() // description
            val width = buffer.getInt()
            val height = buffer.getInt()
            buffer.position(buffer.position() + 8)
            return SongPicture(CoverImage(bytes(), mimeType, width, height), type)
        }

        fun pictureData(block: ByteArray): ByteArray {
            val buffer = ByteBuffer.wrap(block)
            fun skip(count: Int) = buffer.position(buffer.position() + count)
            skip(4)
            skip(buffer.getInt())
            skip(buffer.getInt())
            skip(16)
            return ByteArray(buffer.getInt()).also(buffer::get)
        }
    }
}

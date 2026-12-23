package com.xpidermetal.app.data.tags

import com.xpidermetal.app.core.model.AudioFormat
import com.xpidermetal.app.data.lyrics.OpusTagCodec
import org.jaudiotagger.audio.AudioFileIO
import org.jaudiotagger.tag.FieldKey
import org.jaudiotagger.tag.Tag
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
    GENRE(FieldKey.GENRE, "GENRE");

    val isNumber: Boolean get() = this == YEAR || this == TRACK
}

/** An image ready to go inside a file, always JPEG or PNG. */
class CoverImage(val bytes: ByteArray, val mimeType: String, val width: Int, val height: Int)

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

    fun readCover(file: File, format: AudioFormat): ByteArray? = runCatching {
        if (format == AudioFormat.OPUS) {
            OpusTagCodec.readComments(file)?.find { it.first.equals(PICTURE, ignoreCase = true) }
                ?.let { pictureData(Base64.getMimeDecoder().decode(it.second)) }
        } else {
            AudioFileIO.read(file).tag?.firstArtwork?.binaryData
        }
    }.getOrNull()?.takeIf { it.isNotEmpty() }

    /** Only touches what is in [fields]; a blank value removes that one. */
    fun write(file: File, format: AudioFormat, fields: Map<SongField, String>, cover: CoverImage?) {
        if (format == AudioFormat.OPUS) {
            OpusTagCodec.updateComments(file) { comments ->
                val replaced = fields.keys.mapTo(HashSet()) { it.comment }
                if (cover != null) replaced += listOf(PICTURE, "COVERART", "COVERARTMIME")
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
        when (tag) {
            // The common way needs classes that Android doesn't have to find out the size of the image
            is FlacTag -> tag.setField(
                tag.createArtworkField(cover.bytes, FRONT_COVER, cover.mimeType, "", cover.width, cover.height, 24, 0)
            )
            is VorbisCommentTag -> tag.setField(
                tag.createField(VorbisCommentFieldKey.METADATA_BLOCK_PICTURE, Base64.getEncoder().encodeToString(pictureBlock(cover)))
            )
            else -> tag.setField(
                AndroidArtwork().apply {
                    binaryData = cover.bytes
                    mimeType = cover.mimeType
                    description = ""
                    pictureType = FRONT_COVER
                }
            )
        }
    }

    internal companion object {
        private const val PICTURE = "METADATA_BLOCK_PICTURE"
        private const val FRONT_COVER = 3

        /** The picture block of FLAC, which OGG and Opus have inside a comment. */
        fun pictureBlock(cover: CoverImage): ByteArray {
            val mime = cover.mimeType.toByteArray(Charsets.US_ASCII)
            return ByteBuffer.allocate(32 + mime.size + cover.bytes.size)
                .putInt(FRONT_COVER)
                .putInt(mime.size).put(mime)
                .putInt(0) // description
                .putInt(cover.width).putInt(cover.height).putInt(24).putInt(0)
                .putInt(cover.bytes.size).put(cover.bytes)
                .array()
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

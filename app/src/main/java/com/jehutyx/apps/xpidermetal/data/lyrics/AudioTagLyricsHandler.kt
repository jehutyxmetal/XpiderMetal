package com.jehutyx.apps.xpidermetal.data.lyrics

import com.jehutyx.apps.xpidermetal.core.model.AudioFormat
import com.jehutyx.apps.xpidermetal.core.model.LyricsSourceType
import com.jehutyx.apps.xpidermetal.core.util.LrcParser
import org.jaudiotagger.audio.AudioFile
import org.jaudiotagger.audio.AudioFileIO
import org.jaudiotagger.audio.mp3.MP3File
import org.jaudiotagger.tag.FieldKey
import org.jaudiotagger.tag.Tag
import org.jaudiotagger.tag.TagOptionSingleton
import org.jaudiotagger.tag.id3.AbstractID3v2Frame
import org.jaudiotagger.tag.id3.ID3v23Frame
import org.jaudiotagger.tag.id3.ID3v23Tag
import org.jaudiotagger.tag.id3.ID3v24Frame
import org.jaudiotagger.tag.id3.ID3v24Tag
import org.jaudiotagger.tag.id3.framebody.FrameBodySYLT
import org.jaudiotagger.tag.id3.framebody.FrameBodyTXXX
import org.jaudiotagger.tag.mp4.field.Mp4TagReverseDnsField
import org.jaudiotagger.tag.vorbiscomment.VorbisCommentTagField
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.logging.Level
import java.util.logging.Logger
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Multi-format embedded lyrics tag reader & writer:
 * - MP3: ID3v2 `USLT` (universal LRC/plain text) + optional binary `SYLT` synchronized frame
 * - FLAC: Vorbis Comment `LYRICS`
 * - M4A / AAC / ALAC: MP4 atom `©lyr`
 * - OGG Vorbis: Vorbis Comment `LYRICS`
 * - Opus: Ogg `OpusTags` Comment `LYRICS` via [OpusTagCodec]
 */
@Singleton
class AudioTagLyricsHandler @Inject constructor() {

    init {
        Logger.getLogger("org.jaudiotagger").level = Level.OFF
        runCatching {
            TagOptionSingleton.getInstance().isAndroid = true
        }
    }

    fun readLyrics(file: File, format: AudioFormat): String? {
        if (format == AudioFormat.OPUS) {
            return runCatching { OpusTagCodec.readLyrics(file) }.getOrNull()
        }

        return runCatching {
            lyricsOf(AudioFileIO.read(file), format)
        }.getOrNull()
    }

    private fun lyricsOf(audioFile: AudioFile, format: AudioFormat): String? {
        val tag = audioFile.tag ?: return null

        // Prefer standard USLT / LYRICS / ©lyr first (usually carries full LRC timestamps)
        val standard = tag.getFirst(FieldKey.LYRICS)?.trim()?.takeIf { it.isNotBlank() }
        if (standard != null && LrcParser.isSynced(standard)) return standard

        // For MP3, check binary SYLT frame if USLT is missing or unsynced
        if (format == AudioFormat.MP3 && audioFile is MP3File) {
            val sylt = extractSyltAsLrc(audioFile)
            if (!sylt.isNullOrBlank()) return sylt
        }
        return standard
    }

    /** Everything the library needs from the file's own tags. A file that can't be parsed has none. */
    fun readTagInfo(file: File, format: AudioFormat): EmbeddedTagInfo = runCatching {
        if (format == AudioFormat.OPUS) {
            val comments = OpusTagCodec.readComments(file).orEmpty()
            fun all(name: String) = comments.filter { it.first.equals(name, ignoreCase = true) }.map { it.second }
            return@runCatching EmbeddedTagInfo.of(
                OpusTagCodec.lyricsIn(comments), comments, TagNames.of(all("TITLE"), all("ARTIST"), all("ALBUM"), all("DATE"))
            )
        }
        val audioFile = AudioFileIO.read(file)
        val tag = audioFile.tag
        fun all(key: FieldKey) = runCatching { tag?.getAll(key) }.getOrNull().orEmpty()
        EmbeddedTagInfo.of(
            lyricsOf(audioFile, format),
            tag?.let(::freeFormFields).orEmpty(),
            TagNames.of(all(FieldKey.TITLE), all(FieldKey.ARTIST), all(FieldKey.ALBUM), all(FieldKey.YEAR))
        )
    }.getOrDefault(EmbeddedTagInfo())

    /** Name/value pairs of the fields that hold ReplayGain in each format. */
    private fun freeFormFields(tag: Tag): List<Pair<String, String>> = buildList {
        for (field in tag.fields) {
            when (field) {
                is AbstractID3v2Frame -> (field.body as? FrameBodyTXXX)?.let { add(it.description to it.text) }
                is Mp4TagReverseDnsField -> add(field.descriptor to field.content)
                is VorbisCommentTagField -> add(field.id to field.content)
            }
        }
    }

    fun writeLyrics(
        file: File,
        format: AudioFormat,
        lyricsContent: String,
        writeId3Sylt: Boolean
    ) {
        val clean = lyricsContent.replace("\r\n", "\n").trim()
        if (format == AudioFormat.OPUS) {
            OpusTagCodec.writeLyrics(file, clean)
            return
        }

        val audioFile = AudioFileIO.read(file)
        val tag = audioFile.tagOrCreateAndSetDefault
        tag.setField(FieldKey.LYRICS, clean)

        if (format == AudioFormat.MP3 && audioFile is MP3File) {
            val v2Tag = audioFile.iD3v2Tag ?: ID3v23Tag().also { audioFile.iD3v2Tag = it }
            if (writeId3Sylt && LrcParser.isSynced(clean)) {
                val syltPayload = buildSyltBinaryPayload(clean)
                if (syltPayload != null) {
                    val body = FrameBodySYLT(
                        /* textEncoding = */ 1, // UTF-16 with BOM (valid in both ID3v2.3 & v2.4)
                        /* language = */ "eng",
                        /* timeStampFormat = */ 2, // Absolute milliseconds
                        /* contentType = */ 1, // Lyrics
                        /* description = */ "",
                        /* lyrics = */ syltPayload
                    )
                    val frame: AbstractID3v2Frame = when (v2Tag) {
                        is ID3v24Tag -> ID3v24Frame("SYLT").apply { this.body = body }
                        else -> ID3v23Frame("SYLT").apply { this.body = body }
                    }
                    v2Tag.setFrame(frame)
                }
            }
            audioFile.save()
        } else {
            audioFile.commit()
        }
    }

    fun removeLyrics(file: File, format: AudioFormat) {
        if (format == AudioFormat.OPUS) return OpusTagCodec.removeLyrics(file)
        val audioFile = AudioFileIO.read(file)
        audioFile.tag?.deleteField(FieldKey.LYRICS)
        if (format == AudioFormat.MP3 && audioFile is MP3File) {
            audioFile.iD3v2Tag?.removeFrame("SYLT")
            audioFile.save()
        } else {
            audioFile.commit()
        }
    }

    /** Unlike a null of [readLyrics], a file that can't be read is an exception. */
    fun isWithoutLyrics(file: File, format: AudioFormat): Boolean = if (format == AudioFormat.OPUS) {
        OpusTagCodec.lyricsIn(checkNotNull(OpusTagCodec.readComments(file))).isNullOrBlank()
    } else {
        lyricsOf(AudioFileIO.read(file), format).isNullOrBlank()
    }

    private fun extractSyltAsLrc(mp3File: MP3File): String? {
        val v2Tag = mp3File.iD3v2Tag ?: return null
        val frame = v2Tag.getFirstField("SYLT") as? AbstractID3v2Frame ?: return null
        val body = frame.body as? FrameBodySYLT ?: return null
        val raw = body.lyrics ?: return null
        val encoding = body.textEncoding.toInt()
        return parseSyltBinaryToLrc(raw, encoding)
    }

    companion object {
        /**
         * Encodes parsed LRC lines into the ID3v2 SYLT binary lyric stream (UTF-16LE with BOM,
         * null-terminated text followed by 4-byte big-endian millisecond timestamp).
         */
        fun buildSyltBinaryPayload(lrcContent: String): ByteArray? {
            val parsed = LrcParser.parse(lrcContent, LyricsSourceType.LOCAL_LRC)
            if (!parsed.isSynced || parsed.lines.isEmpty()) return null

            val out = ByteArrayOutputStream()
            for (line in parsed.lines) {
                // UTF-16 with BOM (0xFF 0xFE + UTF-16LE bytes + 0x00 0x00 terminator)
                val lineText = "\n${line.text}"
                out.write(0xFF)
                out.write(0xFE)
                out.write(lineText.toByteArray(Charsets.UTF_16LE))
                out.write(0x00)
                out.write(0x00)

                val tsBytes = ByteBuffer.allocate(4)
                    .order(ByteOrder.BIG_ENDIAN)
                    .putInt(line.timestampMs.coerceAtLeast(0L).toInt())
                    .array()
                out.write(tsBytes)
            }
            return out.toByteArray()
        }

        fun parseSyltBinaryToLrc(raw: ByteArray, textEncoding: Int): String? {
            val isTwoByteNull = textEncoding == 1 || textEncoding == 2
            val lines = mutableListOf<String>()
            var pos = 0

            while (pos < raw.size) {
                val start = pos
                var nullPos = -1
                if (isTwoByteNull) {
                    var i = pos
                    while (i + 1 < raw.size) {
                        if (raw[i] == 0.toByte() && raw[i + 1] == 0.toByte()) {
                            nullPos = i
                            break
                        }
                        i += 2
                    }
                    if (nullPos < 0 || nullPos + 6 > raw.size) break
                    val textBytes = raw.copyOfRange(start, nullPos)
                    val decoded = decodeText(textBytes, textEncoding).trim()
                    val ts = ByteBuffer.wrap(raw, nullPos + 2, 4).order(ByteOrder.BIG_ENDIAN).int.toLong()
                    if (decoded.isNotEmpty()) {
                        lines.add("[${LrcParser.formatTimestampMs(ts)}]$decoded")
                    }
                    pos = nullPos + 6
                } else {
                    var i = pos
                    while (i < raw.size) {
                        if (raw[i] == 0.toByte()) {
                            nullPos = i
                            break
                        }
                        i++
                    }
                    if (nullPos < 0 || nullPos + 5 > raw.size) break
                    val textBytes = raw.copyOfRange(start, nullPos)
                    val decoded = decodeText(textBytes, textEncoding).trim()
                    val ts = ByteBuffer.wrap(raw, nullPos + 1, 4).order(ByteOrder.BIG_ENDIAN).int.toLong()
                    if (decoded.isNotEmpty()) {
                        lines.add("[${LrcParser.formatTimestampMs(ts)}]$decoded")
                    }
                    pos = nullPos + 5
                }
            }
            return lines.takeIf { it.isNotEmpty() }?.joinToString("\n")
        }

        private fun decodeText(bytes: ByteArray, encoding: Int): String = when (encoding) {
            0 -> String(bytes, Charsets.ISO_8859_1)
            1 -> String(bytes, Charsets.UTF_16)
            2 -> String(bytes, Charsets.UTF_16BE)
            else -> String(bytes, Charsets.UTF_8)
        }
    }
}

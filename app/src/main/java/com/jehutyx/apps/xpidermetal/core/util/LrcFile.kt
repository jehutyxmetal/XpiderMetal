package com.jehutyx.apps.xpidermetal.core.util

import com.jehutyx.apps.xpidermetal.core.model.LrcLine
import com.jehutyx.apps.xpidermetal.core.model.LyricsSourceType
import com.jehutyx.apps.xpidermetal.core.model.Track
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.Charset

/** The content of an .lrc file, the one of this app or that of any other. */
object LrcFile {
    /** Lyrics are never this long, not even word by word. */
    const val MAX_BYTES = 1024 * 1024
    private const val MAX_NAME = 100
    private val NOT_IN_NAMES = Regex("""[\\/:*?"<>|\p{Cntrl}]+""")

    fun nameFor(track: Track): String {
        val name = NOT_IN_NAMES.replace("${track.artist} - ${track.title}", " ").replace(Regex("""\s+"""), " ").trim().take(MAX_NAME).trim(' ', '.')
        return "${name.ifEmpty { "lyrics" }}.lrc"
    }

    /** With whose they are, which other players show. */
    fun of(track: Track, lines: List<LrcLine>): String {
        fun tag(name: String, value: String) = "[$name:${value.replace(Regex("""[\[\]\r\n]"""), " ").trim()}]"
        return listOfNotNull(
            tag("ti", track.title),
            tag("ar", track.artist),
            tag("al", track.album).takeIf { track.album.isNotBlank() },
            tag("length", DurationFormatter.formatMs(track.durationMs)).takeIf { track.durationMs > 0 },
            LrcParser.serialize(lines, synced = lines.any { it.timestampMs >= 0L })
        ).joinToString("\n", postfix = "\n")
    }

    /** Null if it isn't a text, or has no lyrics. Without times it is taken as lyrics that still have to be synced. */
    fun read(bytes: ByteArray): List<LrcLine>? {
        if (bytes.size > MAX_BYTES) return null
        val text = decode(bytes) ?: return null
        val parsed = LrcParser.parse(text, LyricsSourceType.CUSTOM_WEB)
        val lines = if (parsed.isSynced) parsed.lines else parsed.lines.filterNot { TAG.matches(it.text.trim()) }
        return lines.takeIf { all -> all.any { it.text.isNotBlank() } }
    }

    private val TAG = Regex("""\[[a-zA-Z]{2,6}:.*]""")

    private fun decode(bytes: ByteArray): String? {
        fun startsWith(vararg mark: Int) = bytes.size >= mark.size && mark.indices.all { bytes[it] == mark[it].toByte() }
        val text = when {
            startsWith(0xEF, 0xBB, 0xBF) -> String(bytes, 3, bytes.size - 3, Charsets.UTF_8)
            startsWith(0xFF, 0xFE) -> String(bytes, 2, bytes.size - 2, Charsets.UTF_16LE)
            startsWith(0xFE, 0xFF) -> String(bytes, 2, bytes.size - 2, Charsets.UTF_16BE)
            else -> try {
                Charsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes)).toString()
            } catch (_: CharacterCodingException) {
                // What old programs for Windows wrote
                String(bytes, Charset.forName("windows-1252"))
            }
        }
        // A song or a picture, chosen by mistake
        return text.takeUnless { '\u0000' in it }
    }
}

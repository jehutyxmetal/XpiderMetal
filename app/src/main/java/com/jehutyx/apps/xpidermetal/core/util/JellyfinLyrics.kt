package com.jehutyx.apps.xpidermetal.core.util

import com.jehutyx.apps.xpidermetal.core.model.LrcLine
import com.jehutyx.apps.xpidermetal.core.model.LrcWord
import com.jehutyx.apps.xpidermetal.core.model.LyricsSourceType
import com.jehutyx.apps.xpidermetal.core.model.ParsedLyrics
import kotlin.math.abs

/** Turns the lyrics of this app into those of Jellyfin and back. */
object JellyfinLyrics {

    /** A line as the server gives it, with times in milliseconds. [cues] are the words with their own time. */
    data class Line(val text: String, val startMs: Long?, val cues: List<Cue> = emptyList())

    data class Cue(val start: Int, val end: Int, val startMs: Long)

    /** Null if there is nothing to read in them. */
    fun parse(lines: List<Line>): ParsedLyrics? {
        if (lines.all { it.text.isBlank() }) return null
        // Text without times can also come with all of them at zero
        val isSynced = lines.any { (it.startMs ?: 0L) > 0L }
        val parsed = lines.mapNotNull { line ->
            when {
                !isSynced -> LrcLine(timestampMs = -1L, text = line.text.trimEnd())
                line.startMs == null -> null
                else -> LrcLine(line.startMs, line.text.trim(), wordsOf(line))
            }
        }
        return ParsedLyrics(parsed, isSynced, LrcParser.serialize(parsed, isSynced), LyricsSourceType.JELLYFIN)
    }

    private fun wordsOf(line: Line): List<LrcWord> {
        // A single one only repeats the time of the line
        if (line.cues.size < 2) return emptyList()
        return line.cues.mapNotNull { cue ->
            val start = cue.start.coerceIn(0, line.text.length)
            val word = line.text.substring(start, cue.end.coerceIn(start, line.text.length)).trim()
            if (word.isEmpty()) null else LrcWord(cue.startMs, word)
        }
    }

    /** Written again instead of sent as they are: the server ignores the [offset:] that some files have. */
    fun toFile(lyrics: ParsedLyrics): String = LrcParser.serialize(lyrics.lines, lyrics.isSynced) + "\n"

    /** Whether replacing one with the other would change nothing that can be seen or heard. */
    fun areSame(a: ParsedLyrics, b: ParsedLyrics): Boolean {
        if (a.isSynced != b.isSynced || a.isEnhanced != b.isEnhanced) return false
        val first = a.lines.filter { it.text.isNotBlank() }
        val second = b.lines.filter { it.text.isNotBlank() }
        return first.size == second.size && first.zip(second).all { (x, y) ->
            textOf(x) == textOf(y) && isSameTime(x.timestampMs, y.timestampMs) &&
                x.words.size == y.words.size &&
                x.words.zip(y.words).all { (v, w) -> isSameTime(v.timestampMs, w.timestampMs) }
        }
    }

    private fun textOf(line: LrcLine) = line.text.trim().replace(SPACES, " ")

    /** Files have hundredths of a second. */
    private fun isSameTime(a: Long, b: Long) = abs(a - b) <= 10L

    private val SPACES = Regex("\\s+")
}

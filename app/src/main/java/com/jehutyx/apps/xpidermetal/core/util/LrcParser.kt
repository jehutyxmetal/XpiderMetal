package com.jehutyx.apps.xpidermetal.core.util

import com.jehutyx.apps.xpidermetal.core.model.LrcLine
import com.jehutyx.apps.xpidermetal.core.model.LrcWord
import com.jehutyx.apps.xpidermetal.core.model.LyricsSourceType
import com.jehutyx.apps.xpidermetal.core.model.ParsedLyrics
import java.util.Locale

/**
 * Parses and serializes standard LRC (`[mm:ss.xx]`), Enhanced LRC (`<mm:ss.xx>` word-by-word),
 * and plain text lyrics, plus supports global offset shifting.
 */
object LrcParser {

    private val LINE_TAG_REGEX = Regex("""\[(\d{1,3}):(\d{2})(?:[.:](\d{1,3}))?]""")
    private val WORD_TAG_REGEX = Regex("""<(\d{1,3}):(\d{2})(?:[.:](\d{1,3}))?>""")
    private val OFFSET_META_REGEX = Regex("""\[offset:\s*([+-]?\d+)\s*]""", RegexOption.IGNORE_CASE)
    private val META_TAG_REGEX = Regex("""^\[(ar|ti|al|by|re|ve|length|offset):.*]$""", RegexOption.IGNORE_CASE)

    fun parse(raw: String, source: LyricsSourceType): ParsedLyrics {
        val cleaned = raw.replace("\r\n", "\n").replace('\r', '\n').trim()
        if (cleaned.isEmpty()) {
            return ParsedLyrics(emptyList(), isSynced = false, rawText = "", source = source)
        }

        // By convention a positive [offset:] shows the lyrics earlier
        val globalOffsetMs = -(OFFSET_META_REGEX.find(cleaned)?.groupValues?.getOrNull(1)?.toLongOrNull() ?: 0L)
        val syncedLines = mutableListOf<LrcLine>()

        for (rawLine in cleaned.lines()) {
            val trimmed = rawLine.trim()
            if (trimmed.isEmpty() || META_TAG_REGEX.matches(trimmed)) continue

            val matches = LINE_TAG_REGEX.findAll(trimmed).toList()
            if (matches.isNotEmpty()) {
                val contentAfterTags = LINE_TAG_REGEX.replace(trimmed, "").trim()
                val words = parseEnhancedWords(contentAfterTags, globalOffsetMs)
                val plainLineText = if (words.isNotEmpty()) {
                    words.joinToString(" ") { it.text }.trim()
                } else {
                    contentAfterTags
                }

                for (m in matches) {
                    val ts = (parseMatchToMs(m) + globalOffsetMs).coerceAtLeast(0L)
                    syncedLines.add(
                        LrcLine(
                            timestampMs = ts,
                            text = plainLineText,
                            words = words
                        )
                    )
                }
            }
        }

        if (syncedLines.isNotEmpty()) {
            val sorted = syncedLines.sortedBy { it.timestampMs }
            return ParsedLyrics(
                lines = sorted,
                isSynced = true,
                rawText = cleaned,
                source = source
            )
        }

        // Plain text fallback
        val plainLines = cleaned.lines().map { LrcLine(timestampMs = -1L, text = it.trimEnd()) }
        return ParsedLyrics(
            lines = plainLines,
            isSynced = false,
            rawText = cleaned,
            source = source
        )
    }

    fun isSynced(raw: String): Boolean = LINE_TAG_REGEX.containsMatchIn(raw)

    fun formatTimestampMs(ms: Long): String {
        val safe = ms.coerceAtLeast(0L)
        val minutes = safe / 60_000L
        val seconds = (safe % 60_000L) / 1000L
        val centis = (safe % 1000L) / 10L
        return String.format(Locale.US, "%02d:%02d.%02d", minutes, seconds, centis)
    }

    fun serialize(lines: List<LrcLine>, synced: Boolean): String {
        if (!synced) {
            return lines.joinToString("\n") { it.text }.trim()
        }
        return lines.sortedBy { it.timestampMs }.joinToString("\n") { line ->
            val tag = "[${formatTimestampMs(line.timestampMs)}]"
            if (line.words.isNotEmpty()) {
                val enhanced = line.words.joinToString(" ") { word ->
                    "<${formatTimestampMs(word.timestampMs)}>${word.text}"
                }
                "$tag$enhanced"
            } else {
                "$tag${line.text}"
            }
        }
    }

    fun shiftOffset(lines: List<LrcLine>, deltaMs: Long): List<LrcLine> =
        lines.map { line ->
            if (line.timestampMs < 0L) {
                line
            } else {
                line.copy(
                    timestampMs = (line.timestampMs + deltaMs).coerceAtLeast(0L),
                    words = line.words.map { w ->
                        w.copy(timestampMs = (w.timestampMs + deltaMs).coerceAtLeast(0L))
                    }
                )
            }
        }

    fun findActiveLineIndex(lines: List<LrcLine>, positionMs: Long): Int {
        if (lines.isEmpty()) return -1
        var active = -1
        for (i in lines.indices) {
            val ts = lines[i].timestampMs
            if (ts in 0L..positionMs) {
                active = i
            } else if (ts > positionMs) {
                break
            }
        }
        return active
    }

    /** When the next line or word begins after [positionMs], or null if there are no more. */
    fun nextChangeAfter(lines: List<LrcLine>, positionMs: Long): Long? {
        val active = findActiveLineIndex(lines, positionMs)
        val nextWord = lines.getOrNull(active)?.words?.firstOrNull { it.timestampMs > positionMs }?.timestampMs
        val nextLine = lines.getOrNull(active + 1)?.timestampMs?.takeIf { it > positionMs }
        return listOfNotNull(nextWord, nextLine).minOrNull()
    }

    /**
     * Returns the index of the currently active word inside an Enhanced LRC line, or -1 if none.
     */
    fun findActiveWordIndex(line: LrcLine, positionMs: Long): Int {
        if (line.words.isEmpty()) return -1
        var active = -1
        for (i in line.words.indices) {
            if (line.words[i].timestampMs <= positionMs) {
                active = i
            } else {
                break
            }
        }
        return active
    }

    /**
     * Generates evenly distributed word-level Enhanced LRC timestamps for a synced line
     * as a starting point for fine-grained word editing.
     */
    fun interpolateWordTimestamps(line: LrcLine, nextLineTimestampMs: Long?): LrcLine {
        if (line.timestampMs < 0L || line.text.isBlank()) return line
        val tokens = line.text.trim().split(Regex("""\s+""")).filter { it.isNotBlank() }
        if (tokens.isEmpty()) return line
        val spanMs = when {
            nextLineTimestampMs != null && nextLineTimestampMs > line.timestampMs + 300L ->
                (nextLineTimestampMs - line.timestampMs - 150L).coerceIn(400L, 12_000L)
            else -> (tokens.size * 380L).coerceIn(800L, 8_000L)
        }
        val step = spanMs.toDouble() / tokens.size.toDouble()
        val words = tokens.mapIndexed { idx, word ->
            LrcWord(
                timestampMs = line.timestampMs + (idx * step).toLong(),
                text = word
            )
        }
        return line.copy(words = words)
    }

    /**
     * Parses a user-entered timestamp like "01:23.45", "1:23", or "[01:23.45]" into milliseconds.
     */
    fun parseTimestampInput(input: String): Long? {
        val cleaned = input.trim().removePrefix("[").removeSuffix("]").trim()
        val match = Regex("""^(\d{1,3}):(\d{2})(?:[.:](\d{1,3}))?$""").matchEntire(cleaned)
            ?: return null
        return parseMatchToMs(match)
    }

    fun stripTimestamps(raw: String): String {
        val noLines = LINE_TAG_REGEX.replace(raw, "")
        val noWords = WORD_TAG_REGEX.replace(noLines, "")
        return noWords.lines()
            .filterNot { META_TAG_REGEX.matches(it.trim()) }
            .joinToString("\n") { it.trim() }
            .trim()
    }

    private fun parseEnhancedWords(content: String, offsetMs: Long): List<LrcWord> {
        val matches = WORD_TAG_REGEX.findAll(content).toList()
        if (matches.isEmpty()) return emptyList()

        val result = mutableListOf<LrcWord>()
        for (i in matches.indices) {
            val current = matches[i]
            val ts = (parseMatchToMs(current) + offsetMs).coerceAtLeast(0L)
            val textStart = current.range.last + 1
            val textEnd = if (i + 1 < matches.size) matches[i + 1].range.first else content.length
            val wordText = content.substring(textStart, textEnd).trim()
            if (wordText.isNotEmpty()) {
                result.add(LrcWord(timestampMs = ts, text = wordText))
            }
        }
        return result
    }

    private fun parseMatchToMs(match: MatchResult): Long {
        val mins = match.groupValues[1].toLongOrNull() ?: 0L
        val secs = match.groupValues[2].toLongOrNull() ?: 0L
        val fracRaw = match.groupValues.getOrNull(3).orEmpty()
        val ms = when (fracRaw.length) {
            0 -> 0L
            1 -> (fracRaw.toLongOrNull() ?: 0L) * 100L
            2 -> (fracRaw.toLongOrNull() ?: 0L) * 10L
            else -> (fracRaw.take(3).toLongOrNull() ?: 0L)
        }
        return mins * 60_000L + secs * 1000L + ms
    }
}

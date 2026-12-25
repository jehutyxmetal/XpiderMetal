package com.jehutyx.apps.xpidermetal.core.util

import com.jehutyx.apps.xpidermetal.core.model.LrcLine
import com.jehutyx.apps.xpidermetal.core.model.LyricsSourceType

/** Lets the lyrics be edited as plain text, without the user having to see or keep the times. */
object LyricsText {

    /** What each line without a time gets after the last one that has it. */
    private const val TAIL_LINE_MS = 4_000L

    fun toPlain(lines: List<LrcLine>): String = lines.joinToString("\n") { it.text }

    /** The lines of [text]. Those that were already in [old] keep their time, also if only their words were corrected. */
    fun apply(old: List<LrcLine>, text: String): List<LrcLine> {
        if (text.isBlank()) return emptyList()
        val pasted = LrcParser.parse(text, LyricsSourceType.LOCAL_LRC)
        if (pasted.isSynced) return pasted.lines
        val new = text.replace("\r\n", "\n").lines().map { it.trimEnd() }
        val result = new.map { LrcLine(timestampMs = -1L, text = it) }.toMutableList()

        var oldFrom = 0
        var newFrom = 0
        for ((oldIndex, newIndex) in commonLines(old.map { it.text.trimEnd() }, new) + (old.size to new.size)) {
            // As many lines as before between two that didn't change: they are the same ones, corrected
            if (oldIndex - oldFrom == newIndex - newFrom) {
                for (i in 0 until oldIndex - oldFrom) {
                    result[newFrom + i] = LrcLine(old[oldFrom + i].timestampMs, new[newFrom + i])
                }
            }
            if (oldIndex < old.size) result[newIndex] = old[oldIndex]
            oldFrom = oldIndex + 1
            newFrom = newIndex + 1
        }
        val isEmpty = { line: LrcLine -> line.text.isBlank() && line.timestampMs < 0L }
        return result.dropWhile(isEmpty).dropLastWhile(isEmpty)
    }

    /** Gives a time to the lines that have none, spread between their neighbors, so that none is lost or moved when saving. */
    fun fillTimes(lines: List<LrcLine>, durationMs: Long): List<LrcLine> {
        if (lines.none { it.timestampMs >= 0L }) return lines
        val result = lines.filter { it.text.isNotBlank() || it.timestampMs >= 0L }.toMutableList()
        var index = 0
        while (index < result.size) {
            if (result[index].timestampMs >= 0L) {
                index++
                continue
            }
            var end = index
            while (end < result.size && result[end].timestampMs < 0L) end++
            val count = end - index
            val start = result.getOrNull(index - 1)?.timestampMs ?: 0L
            val next = result.getOrNull(end)?.timestampMs
                ?: (start + TAIL_LINE_MS * (count + 1)).coerceAtMost(durationMs.coerceAtLeast(start))
            for (i in 0 until count) {
                result[index + i] = result[index + i].copy(timestampMs = start + (next - start).coerceAtLeast(0L) * (i + 1) / (count + 1))
            }
            index = end
        }
        return result
    }

    /** Longest common subsequence, as pairs of indices. */
    private fun commonLines(a: List<String>, b: List<String>): List<Pair<Int, Int>> {
        val length = Array(a.size + 1) { IntArray(b.size + 1) }
        for (i in a.indices.reversed()) {
            for (j in b.indices.reversed()) {
                length[i][j] = if (a[i] == b[j]) length[i + 1][j + 1] + 1 else maxOf(length[i + 1][j], length[i][j + 1])
            }
        }
        val pairs = mutableListOf<Pair<Int, Int>>()
        var i = 0
        var j = 0
        while (i < a.size && j < b.size) {
            when {
                a[i] == b[j] -> pairs += i++ to j++
                length[i + 1][j] >= length[i][j + 1] -> i++
                else -> j++
            }
        }
        return pairs
    }
}

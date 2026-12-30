package com.jehutyx.apps.xpidermetal.data.ai

import com.jehutyx.apps.xpidermetal.core.model.LrcLine
import com.jehutyx.apps.xpidermetal.core.model.LrcWord
import com.jehutyx.apps.xpidermetal.core.util.MetalQueryNormalizer
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

data class TimedWord(
    val text: String,
    val startMs: Long,
    val endMs: Long
) {
    companion object {
        /** The words of a text of which only the whole time is known. */
        fun spread(text: String, startMs: Long, endMs: Long): List<TimedWord> {
            val words = text.split(Regex("""\s+""")).filter { it.isNotBlank() }
            val step = (endMs - startMs).toDouble() / words.size.coerceAtLeast(1)
            return words.mapIndexed { index, word ->
                TimedWord(word, startMs + (index * step).toLong(), startMs + ((index + 1) * step).toLong())
            }
        }
    }
}

data class VocalRegion(
    val startMs: Long,
    val endMs: Long
) {
    val durationMs: Long get() = (endMs - startMs).coerceAtLeast(0L)
}

/**
 * Pure-Kotlin Forced Lyrics Alignment engine designed specifically for Metal/Rock/Pop/Rap:
 * 1. [alignTranscriptToKnownLyrics]: Uses Needleman-Wunsch fuzzy dynamic programming to align
 *    ASR word timestamps (from OpenAI Whisper, WhisperX, or local ASR) onto known plain-text lyrics
 *    (e.g. from Metal-Archives/Genius), cleanly interpolating growled/unmatched lines between anchors.
 * 2. [alignLyricsWithVocalEnvelope]: Offline acoustic forced aligner mapping known plain-text lyrics
 *    onto detected vocal-activity regions (skipping long metal intros, guitar solos, and outros).
 */
object ForcedLyricsAligner {

    private val NON_ALNUM_REGEX = Regex("""[^a-z0-9]""")

    private data class LyricWordRef(
        val lineIndex: Int,
        val wordInLineIndex: Int,
        val originalText: String,
        val normalized: String
    )

    fun alignTranscriptToKnownLyrics(
        knownPlainLyrics: String,
        timedWords: List<TimedWord>,
        trackDurationMs: Long,
        produceEnhancedLrc: Boolean = true
    ): List<LrcLine> {
        val rawLines = knownPlainLyrics
            .replace("\r\n", "\n")
            .lines()
            .map { it.trim() }
            .filter { it.isNotEmpty() }

        if (rawLines.isEmpty()) {
            // No known text: group ASR words directly into lines of ~7 words or >1.5s pause
            return groupRawTimedWordsIntoLines(timedWords, produceEnhancedLrc)
        }
        if (timedWords.isEmpty()) {
            return distributeUniformly(rawLines, trackDurationMs)
        }

        val lineWordLists = rawLines.map(::wordsOf)
        val knownRefs = wordRefs(lineWordLists)

        val asrNorm = timedWords.map { normalizeWord(it.text) }
        val anchorsByKnownIdx = needlemanWunschAnchor(knownRefs, asrNorm)

        // Compute per-line start timestamp from first anchored word in each line
        val lineAnchors = arrayOfNulls<Long>(rawLines.size)
        val wordTimestampsPerLine: List<Array<Long?>> = lineWordLists.map { Array(it.size) { null } }

        for ((knownIdx, asrIdx) in anchorsByKnownIdx) {
            val ref = knownRefs[knownIdx]
            val ts = timedWords[asrIdx].startMs.coerceAtLeast(0L)
            wordTimestampsPerLine[ref.lineIndex][ref.wordInLineIndex] = ts
            val existingLineTs = lineAnchors[ref.lineIndex]
            if (existingLineTs == null || ts < existingLineTs) {
                lineAnchors[ref.lineIndex] = ts
            }
        }

        // Fill unanchored lines smoothly by monotonic linear interpolation between anchors
        val resolvedLineStarts = interpolateMissingLineStarts(
            anchors = lineAnchors,
            rawLines = rawLines,
            firstSpeechMs = timedWords.first().startMs.coerceAtLeast(0L),
            lastSpeechMs = timedWords.last().endMs.coerceAtLeast(timedWords.last().startMs + 500L),
            trackDurationMs = trackDurationMs
        )

        return rawLines.mapIndexed { idx, lineText ->
            val startMs = resolvedLineStarts[idx]
            val nextStartMs = resolvedLineStarts.getOrNull(idx + 1)
                ?: min(startMs + 4500L, trackDurationMs.coerceAtLeast(startMs + 1000L))

            val words = if (produceEnhancedLrc) {
                buildEnhancedWordsForLine(
                    tokens = lineWordLists[idx],
                    anchoredWordTs = wordTimestampsPerLine[idx],
                    lineStartMs = startMs,
                    lineEndMs = max(startMs + 300L, nextStartMs - 100L)
                )
            } else {
                emptyList()
            }

            LrcLine(
                timestampMs = startMs,
                text = lineText,
                words = words
            )
        }
    }

    /** How much of the lyrics, from 0 to 1, is among the recognized words and in the same order. */
    fun recognizedFraction(knownPlainLyrics: String, timedWords: List<TimedWord>): Float {
        val known = wordRefs(knownPlainLyrics.lines().map(::wordsOf))
        if (known.isEmpty()) return 0f
        return needlemanWunschAnchor(known, timedWords.map { normalizeWord(it.text) }).size / known.size.toFloat()
    }

    private fun wordsOf(line: String): List<String> = line.split(Regex("""\s+""")).filter { it.isNotBlank() }

    /** The words of all the lines, one after the other, with their place. */
    private fun wordRefs(lines: List<List<String>>): List<LyricWordRef> =
        lines.flatMapIndexed { lineIndex, words ->
            words.mapIndexedNotNull { wordIndex, word ->
                normalizeWord(word).takeIf { it.isNotEmpty() }?.let { LyricWordRef(lineIndex, wordIndex, word, it) }
            }
        }

    /**
     * Offline vocal-activity forced alignment:
     * Detects vocal regions from frame-level vocal-band energy / VAD probabilities (0f..1f),
     * skips instrumental intros/solos/outros, and maps known lyric lines proportionally by syllable weight.
     */
    fun alignLyricsWithVocalEnvelope(
        knownPlainLyrics: String,
        vocalScores: FloatArray,
        frameStepMs: Int,
        trackDurationMs: Long,
        produceEnhancedLrc: Boolean = false
    ): List<LrcLine> {
        val rawLines = knownPlainLyrics
            .replace("\r\n", "\n")
            .lines()
            .map { it.trim() }
            .filter { it.isNotEmpty() }

        if (rawLines.isEmpty()) return emptyList()
        if (vocalScores.isEmpty() || frameStepMs <= 0) {
            return distributeUniformly(rawLines, trackDurationMs)
        }

        val regions = detectVocalRegions(vocalScores, frameStepMs, trackDurationMs)
        val effectiveRegions = if (regions.isEmpty()) {
            val safeDur = trackDurationMs.coerceAtLeast(rawLines.size * 2500L)
            listOf(VocalRegion(startMs = (safeDur * 0.05).toLong(), endMs = (safeDur * 0.95).toLong()))
        } else {
            regions
        }

        val totalVocalMs = effectiveRegions.sumOf { it.durationMs }.coerceAtLeast(1L)
        val lineWeights = rawLines.map { estimateLineWeight(it) }
        val totalWeight = lineWeights.sum().coerceAtLeast(1.0)

        var cumulativeWeight = 0.0
        val lineStarts = LongArray(rawLines.size)

        for (i in rawLines.indices) {
            val fraction = cumulativeWeight / totalWeight
            val vocalOffsetMs = (fraction * totalVocalMs).toLong()
            lineStarts[i] = mapVocalOffsetToTimelineMs(vocalOffsetMs, effectiveRegions)
            cumulativeWeight += lineWeights[i]
        }

        // Enforce strict monotonicity (at least 150ms spacing)
        for (i in 1 until lineStarts.size) {
            if (lineStarts[i] <= lineStarts[i - 1]) {
                lineStarts[i] = lineStarts[i - 1] + 150L
            }
        }

        return rawLines.mapIndexed { idx, lineText ->
            val start = lineStarts[idx]
            val next = lineStarts.getOrNull(idx + 1) ?: (start + 3000L)
            val words = if (produceEnhancedLrc) {
                val tokens = lineText.split(Regex("""\s+""")).filter { it.isNotBlank() }
                buildEnhancedWordsForLine(
                    tokens = tokens,
                    anchoredWordTs = arrayOfNulls(tokens.size),
                    lineStartMs = start,
                    lineEndMs = max(start + 300L, next - 120L)
                )
            } else {
                emptyList()
            }
            LrcLine(timestampMs = start, text = lineText, words = words)
        }
    }

    fun detectVocalRegions(
        scores: FloatArray,
        frameStepMs: Int,
        trackDurationMs: Long
    ): List<VocalRegion> {
        if (scores.isEmpty()) return emptyList()

        // Smooth with 5-frame moving average to remove drum transients
        val smoothed = FloatArray(scores.size)
        for (i in scores.indices) {
            var sum = 0f
            var count = 0
            for (k in (i - 2).coerceAtLeast(0)..(i + 2).coerceAtMost(scores.lastIndex)) {
                sum += scores[k]
                count++
            }
            smoothed[i] = sum / count
        }

        // Adaptive threshold based on 35th percentile + margin (handles quiet acoustic vs wall-of-sound metal)
        val sorted = smoothed.sortedArray()
        val p35 = sorted[(sorted.size * 0.35).toInt().coerceIn(0, sorted.lastIndex)]
        val p85 = sorted[(sorted.size * 0.85).toInt().coerceIn(0, sorted.lastIndex)]
        val threshold = (p35 + (p85 - p35) * 0.35f).coerceIn(0.15f, 0.75f)

        val rawRegions = mutableListOf<VocalRegion>()
        var inRegion = false
        var regionStartFrame = 0

        for (i in smoothed.indices) {
            val active = smoothed[i] >= threshold
            if (active && !inRegion) {
                inRegion = true
                regionStartFrame = i
            } else if (!active && inRegion) {
                inRegion = false
                val startMs = regionStartFrame.toLong() * frameStepMs
                val endMs = i.toLong() * frameStepMs
                rawRegions.add(VocalRegion(startMs, endMs))
            }
        }
        if (inRegion) {
            val startMs = regionStartFrame.toLong() * frameStepMs
            val endMs = min(smoothed.size.toLong() * frameStepMs, trackDurationMs.coerceAtLeast(startMs + 500L))
            rawRegions.add(VocalRegion(startMs, endMs))
        }

        // Merge short gaps (< 1200ms) and discard micro-blips (< 400ms)
        val merged = mutableListOf<VocalRegion>()
        for (r in rawRegions) {
            if (merged.isNotEmpty() && r.startMs - merged.last().endMs <= 1200L) {
                val prev = merged.removeAt(merged.lastIndex)
                merged.add(VocalRegion(prev.startMs, r.endMs))
            } else {
                merged.add(r)
            }
        }
        return merged.filter { it.durationMs >= 400L }
    }

    private fun mapVocalOffsetToTimelineMs(offsetMs: Long, regions: List<VocalRegion>): Long {
        var rem = offsetMs.coerceAtLeast(0L)
        for (r in regions) {
            if (rem <= r.durationMs) {
                return r.startMs + rem
            }
            rem -= r.durationMs
        }
        return regions.last().endMs
    }

    private fun needlemanWunschAnchor(
        known: List<LyricWordRef>,
        asr: List<String>
    ): Map<Int, Int> {
        val n = known.size
        val m = asr.size
        if (n == 0 || m == 0) return emptyMap()

        // Guard memory for extremely long epic tracks (>1200 words): use banded/windowed DP if huge
        if (n.toLong() * m.toLong() > 1_600_000L) {
            return greedyWindowAnchor(known, asr)
        }

        val dp = Array(n + 1) { FloatArray(m + 1) }
        val trace = Array(n + 1) { ByteArray(m + 1) } // 1=diag, 2=up(skip known), 3=left(skip asr)
        val gapPenalty = -0.35f

        for (i in 1..n) {
            dp[i][0] = i * gapPenalty
            trace[i][0] = 2
        }
        for (j in 1..m) {
            dp[0][j] = j * gapPenalty
            trace[0][j] = 3
        }

        for (i in 1..n) {
            val kw = known[i - 1].normalized
            for (j in 1..m) {
                val sim = wordSimilarity(kw, asr[j - 1])
                val diagScore = dp[i - 1][j - 1] + (if (sim >= 0.6f) sim * 2.0f else -0.8f)
                val upScore = dp[i - 1][j] + gapPenalty
                val leftScore = dp[i][j - 1] + gapPenalty

                if (diagScore >= upScore && diagScore >= leftScore) {
                    dp[i][j] = diagScore
                    trace[i][j] = 1
                } else if (upScore >= leftScore) {
                    dp[i][j] = upScore
                    trace[i][j] = 2
                } else {
                    dp[i][j] = leftScore
                    trace[i][j] = 3
                }
            }
        }

        val anchors = LinkedHashMap<Int, Int>()
        var i = n
        var j = m
        while (i > 0 && j > 0) {
            when (trace[i][j].toInt()) {
                1 -> {
                    val sim = wordSimilarity(known[i - 1].normalized, asr[j - 1])
                    if (sim >= 0.62f) {
                        anchors[i - 1] = j - 1
                    }
                    i--; j--
                }
                2 -> i--
                else -> j--
            }
        }
        return anchors
    }

    private fun greedyWindowAnchor(known: List<LyricWordRef>, asr: List<String>): Map<Int, Int> {
        val anchors = LinkedHashMap<Int, Int>()
        var asrPos = 0
        for (i in known.indices) {
            val kw = known[i].normalized
            val searchEnd = (asrPos + 35).coerceAtMost(asr.size)
            var bestJ = -1
            var bestSim = 0.65f
            for (j in asrPos until searchEnd) {
                val sim = wordSimilarity(kw, asr[j])
                if (sim > bestSim) {
                    bestSim = sim
                    bestJ = j
                }
            }
            if (bestJ >= 0) {
                anchors[i] = bestJ
                asrPos = bestJ + 1
            }
        }
        return anchors
    }

    private fun interpolateMissingLineStarts(
        anchors: Array<Long?>,
        rawLines: List<String>,
        firstSpeechMs: Long,
        lastSpeechMs: Long,
        trackDurationMs: Long
    ): LongArray {
        val n = rawLines.size
        val result = LongArray(n)
        val anchorIndices = anchors.indices.filter { anchors[it] != null }

        if (anchorIndices.isEmpty()) {
            val fallback = distributeUniformly(rawLines, trackDurationMs)
            return LongArray(n) { fallback[it].timestampMs }
        }

        // Fill anchored positions
        for (idx in anchorIndices) {
            result[idx] = anchors[idx]!!
        }

        // Fill leading lines before first anchor
        val firstAnchorIdx = anchorIndices.first()
        if (firstAnchorIdx > 0) {
            val endMs = result[firstAnchorIdx]
            val startMs = min(firstSpeechMs, (endMs - firstAnchorIdx * 2200L).coerceAtLeast(0L))
            val step = (endMs - startMs).toDouble() / firstAnchorIdx.toDouble()
            for (i in 0 until firstAnchorIdx) {
                result[i] = (startMs + i * step).toLong().coerceAtLeast(0L)
            }
        }

        // Fill gaps between consecutive anchors weighted by line length
        for (k in 0 until anchorIndices.lastIndex) {
            val left = anchorIndices[k]
            val right = anchorIndices[k + 1]
            if (right - left <= 1) continue
            val leftMs = result[left]
            val rightMs = max(leftMs + (right - left) * 200L, result[right])
            val weights = (left until right).map { estimateLineWeight(rawLines[it]) }
            val sumW = weights.sum().coerceAtLeast(1.0)
            var acc = 0.0
            for (i in left + 1 until right) {
                acc += weights[i - left - 1]
                result[i] = leftMs + ((acc / sumW) * (rightMs - leftMs)).toLong()
            }
        }

        // Fill trailing lines after last anchor
        val lastAnchorIdx = anchorIndices.last()
        if (lastAnchorIdx < n - 1) {
            val startMs = result[lastAnchorIdx]
            val endMs = max(
                startMs + (n - 1 - lastAnchorIdx) * 1800L,
                min(lastSpeechMs, trackDurationMs.coerceAtLeast(lastSpeechMs))
            )
            val remaining = n - 1 - lastAnchorIdx
            val step = (endMs - startMs).toDouble() / (remaining + 1).toDouble()
            for (i in lastAnchorIdx + 1 until n) {
                result[i] = (startMs + (i - lastAnchorIdx) * step).toLong()
            }
        }

        // Guarantee monotonic timestamps
        for (i in 1 until n) {
            if (result[i] <= result[i - 1]) {
                result[i] = result[i - 1] + 150L
            }
        }
        return result
    }

    private fun buildEnhancedWordsForLine(
        tokens: List<String>,
        anchoredWordTs: Array<Long?>,
        lineStartMs: Long,
        lineEndMs: Long
    ): List<LrcWord> {
        if (tokens.isEmpty()) return emptyList()
        val span = (lineEndMs - lineStartMs).coerceAtLeast(tokens.size * 120L)
        val step = span.toDouble() / tokens.size.toDouble()
        var lastTs = lineStartMs
        return tokens.mapIndexed { idx, word ->
            val rawTs = anchoredWordTs.getOrNull(idx) ?: (lineStartMs + (idx * step).toLong())
            val clamped = max(lastTs, rawTs)
            lastTs = clamped + 40L
            LrcWord(timestampMs = clamped, text = word)
        }
    }

    private fun groupRawTimedWordsIntoLines(
        timedWords: List<TimedWord>,
        produceEnhancedLrc: Boolean
    ): List<LrcLine> {
        if (timedWords.isEmpty()) return emptyList()
        val lines = mutableListOf<LrcLine>()
        val bucket = mutableListOf<TimedWord>()

        for (w in timedWords) {
            val shouldBreak = bucket.isNotEmpty() && (
                w.startMs - bucket.last().endMs > 1200L ||
                    bucket.size >= 8 ||
                    bucket.last().text.endsWith(".") ||
                    bucket.last().text.endsWith("!") ||
                    bucket.last().text.endsWith("?")
                )
            if (shouldBreak) {
                lines.add(bucketToLine(bucket, produceEnhancedLrc))
                bucket.clear()
            }
            bucket.add(w)
        }
        if (bucket.isNotEmpty()) {
            lines.add(bucketToLine(bucket, produceEnhancedLrc))
        }
        return lines
    }

    private fun bucketToLine(bucket: List<TimedWord>, enhanced: Boolean): LrcLine {
        val text = bucket.joinToString(" ") { it.text }.trim()
        val words = if (enhanced) bucket.map { LrcWord(it.startMs.coerceAtLeast(0L), it.text) } else emptyList()
        return LrcLine(timestampMs = bucket.first().startMs.coerceAtLeast(0L), text = text, words = words)
    }

    private fun distributeUniformly(lines: List<String>, trackDurationMs: Long): List<LrcLine> {
        val safeDur = trackDurationMs.coerceAtLeast(lines.size * 2500L)
        val start = (safeDur * 0.05).toLong()
        val span = (safeDur * 0.88).toLong().coerceAtLeast(1000L)
        val weights = lines.map { estimateLineWeight(it) }
        val totalW = weights.sum().coerceAtLeast(1.0)
        var acc = 0.0
        return lines.mapIndexed { idx, line ->
            val ts = start + ((acc / totalW) * span).toLong()
            acc += weights[idx]
            LrcLine(timestampMs = ts, text = line)
        }
    }

    private fun estimateLineWeight(line: String): Double {
        val chars = line.count { it.isLetterOrDigit() }.coerceAtLeast(4)
        return chars.toDouble()
    }

    private fun normalizeWord(raw: String): String =
        NON_ALNUM_REGEX.replace(MetalQueryNormalizer.foldDiacritics(raw).lowercase(), "")

    private fun wordSimilarity(a: String, b: String): Float {
        if (a.isEmpty() || b.isEmpty()) return 0f
        if (a == b) return 1f
        val maxLen = max(a.length, b.length)
        if (abs(a.length - b.length) > maxLen / 2 + 1) return 0f
        val dist = levenshtein(a, b)
        return (1f - dist.toFloat() / maxLen.toFloat()).coerceAtLeast(0f)
    }

    private fun levenshtein(a: String, b: String): Int {
        var prev = IntArray(b.length + 1) { it }
        var curr = IntArray(b.length + 1)
        for (i in 1..a.length) {
            curr[0] = i
            for (j in 1..b.length) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                curr[j] = min(min(curr[j - 1] + 1, prev[j] + 1), prev[j - 1] + cost)
            }
            val tmp = prev; prev = curr; curr = tmp
        }
        return prev[b.length]
    }
}

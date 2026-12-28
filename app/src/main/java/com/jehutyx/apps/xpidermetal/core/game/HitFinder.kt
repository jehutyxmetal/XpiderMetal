package com.jehutyx.apps.xpidermetal.core.game

import com.jehutyx.apps.xpidermetal.core.util.SpectrumAnalyzer
import kotlin.math.max
import kotlin.math.roundToInt

/** A moment of a song in which something begins to sound. */
data class SoundHit(
    val timeMs: Int,
    /** How much the sound grows, compared only with the other hits of the song. */
    val strength: Float,
    /** From 0, where only low sounds begin, to 1. */
    val height: Float,
    /** How long it goes on sounding, until another hit takes its place. */
    val sustainMs: Int
)

/**
 * Finds the hits of a whole song, which comes in pieces. It listens to all the instruments together, so in a dense song
 * the drums count as much as the guitar.
 *
 * @param startMs the moment of the song of the first sample
 */
class HitFinder(private val sampleRate: Float, private val startMs: Float = 0f) {
    private val analyzer = SpectrumAnalyzer(BANDS)
    private val ring = FloatArray(SpectrumAnalyzer.WINDOW)
    private val current = FloatArray(BANDS)
    private var written = 0L

    /** The levels of each frame, one byte for each band: a long song has many. */
    private var levels = ByteArray(BANDS * 8_192)
    private var frames = 0

    private val hopMs = HOP * 1000f / sampleRate

    /** Mono samples, from -1 to 1. */
    fun add(samples: FloatArray, count: Int) {
        for (index in 0 until count) {
            ring[(written++ and (ring.size - 1L)).toInt()] = samples[index]
            if (written % HOP == 0L) addFrame()
        }
    }

    private fun addFrame() {
        analyzer.analyze(ring, (written and (ring.size - 1L)).toInt(), sampleRate, current)
        val from = frames * BANDS
        if (from + BANDS > levels.size) levels = levels.copyOf(levels.size * 2)
        for (band in 0 until BANDS) levels[from + band] = (current[band] * 255f).roundToInt().toByte()
        frames++
    }

    private fun level(frame: Int, band: Int): Float = (levels[frame * BANDS + band].toInt() and 0xFF) / 255f

    private fun growth(frame: Int, band: Int): Float =
        max(0f, level(frame, band) - if (frame < LAG) 0f else level(frame - LAG, band))

    /** All the hits, in order. */
    fun finish(): List<SoundHit> {
        val growths = FloatArray(frames) { frame ->
            var sum = 0f
            for (band in 0 until BANDS) sum += growth(frame, band)
            sum / BANDS
        }
        val peaks = peaks(growths)
        return peaks.mapIndexed { index, frame ->
            var weighted = 0f
            for (band in 0 until BANDS) weighted += growth(frame, band) * band
            // What is much weaker sounds over it, but does not end it
            val next = (index + 1 until peaks.size).firstOrNull { growths[peaks[it]] >= growths[frame] * REPLACES }
            SoundHit(
                timeMs = (startMs + (frame + 1) * hopMs - LATE_MS).roundToInt().coerceAtLeast(0),
                strength = growths[frame],
                height = weighted / (growths[frame] * BANDS * (BANDS - 1)),
                sustainMs = ((sustainEnd(frame, next?.let { peaks[it] } ?: frames) - frame) * hopMs).roundToInt()
            )
        }
    }

    /** Where the sound grows more than around it. */
    private fun peaks(growths: FloatArray): List<Int> {
        val sums = DoubleArray(growths.size + 1)
        for (index in growths.indices) sums[index + 1] = sums[index] + growths[index]
        val around = (AROUND_MS / hopMs).roundToInt()
        val apart = (APART_MS / hopMs).roundToInt().coerceAtLeast(1)
        val peaks = ArrayList<Int>()
        for (frame in growths.indices) {
            val value = growths[frame]
            val from = max(0, frame - around)
            val to = minOf(growths.size, frame + around + 1)
            if (value < (sums[to] - sums[from]) / (to - from) * ABOVE + LEAST) continue
            // The first one, if several are the same
            val isHighest = (max(0, frame - apart) until frame).all { growths[it] < value } &&
                (frame + 1..minOf(growths.size - 1, frame + apart)).all { growths[it] <= value }
            if (isHighest) peaks += frame
        }
        return peaks
    }

    /** Until when what begins at [frame] is heard, not later than [limit]. */
    private fun sustainEnd(frame: Int, limit: Int): Int {
        // Only in the bands where it began
        val weights = FloatArray(BANDS) { growth(frame, it) }
        fun loudness(at: Int): Float {
            var sum = 0f
            for (band in 0 until BANDS) sum += weights[band] * level(at, band)
            return sum
        }
        val last = minOf(limit, frames, frame + (MAX_SUSTAIN_MS / hopMs).toInt())
        // The window needs some frames to be full of the new sound
        val full = frame + SpectrumAnalyzer.WINDOW / HOP
        if (full >= last) return last
        val enough = loudness(full) * STILL_SOUNDS
        var quiet = 0
        for (at in full until last) {
            quiet = if (loudness(at) < enough) quiet + 1 else 0
            if (quiet == MAX_QUIET) return at - MAX_QUIET + 1
        }
        return last
    }

    private companion object {
        const val BANDS = 32
        const val HOP = 512

        /** In frames. A sound takes more than one to grow. */
        const val LAG = 2

        /** A hit is noticed when this much of it is already in the window, as measured with sounds of known times. */
        const val LATE_MS = 22f

        const val AROUND_MS = 750f
        const val APART_MS = 45f
        const val ABOVE = 1.5f
        const val LEAST = 0.015f

        const val REPLACES = 0.5f
        const val STILL_SOUNDS = 0.75f
        const val MAX_QUIET = 4
        const val MAX_SUSTAIN_MS = 4_000f
    }
}

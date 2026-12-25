package com.jehutyx.apps.xpidermetal.core.audio

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** The beats of a piece of sound: one at [beatMs] from its beginning, and the others every [periodMs]. */
data class BeatGrid(val bpm: Float, val beatMs: Float, val confidence: Float) {
    val periodMs: Float get() = 60_000f / bpm
}

/** Mono sound, from -1 to 1. */
class MonoSound(val samples: FloatArray, val sampleRate: Int) {
    val durationMs: Long get() = samples.size * 1000L / sampleRate.coerceAtLeast(1)
}

/** Finds the beats by looking at where the sound grows all of a sudden, in several bands. */
object TempoDetector {
    private const val HOP_MS = 10f
    private const val MIN_BPM = 60f
    private const val MAX_BPM = 200f

    /** Where a doubt between a tempo and its double is settled. */
    private const val USUAL_BPM = 125f

    /** Null if it is too short, or if nothing repeats in it. */
    fun detect(sound: MonoSound): BeatGrid? {
        val hop = (sound.sampleRate * HOP_MS / 1000f).roundToInt()
        if (hop <= 0) return null
        val onsets = onsets(sound.samples, sound.sampleRate, hop)
        val hopMs = hop * 1000f / sound.sampleRate
        if (onsets.size * hopMs < 5_000f) return null
        val mean = onsets.average().toFloat()
        if (mean < 1e-4f) return null

        val shortest = 60_000f / MAX_BPM / hopMs
        val longest = 60_000f / MIN_BPM / hopMs
        val centered = FloatArray(onsets.size) { onsets[it] - mean }
        val scores = (shortest.toInt()..longest.roundToInt()).associateWith { lag ->
            val repeated = correlation(centered, lag) + 0.5f * correlation(centered, lag * 2) + 0.25f * correlation(centered, lag * 4)
            val octaves = ln(60_000f / (lag * hopMs) / USUAL_BPM) / ln(2f)
            repeated * exp(-0.5f * octaves * octaves)
        }
        val best = scores.maxByOrNull { it.value }?.takeIf { it.value > 0f }?.key ?: return null

        // The exact one matters: a small error grows with each beat
        var period = best.toFloat()
        var phase = 0f
        var strength = 0f
        for (step in -100..100) {
            val candidate = best + step * 0.01f
            if (candidate < shortest * 0.98f || candidate > longest * 1.02f) continue
            var start = 0f
            while (start < candidate) {
                val value = strengthAt(onsets, candidate, start)
                if (value > strength) {
                    strength = value
                    period = candidate
                    phase = start
                }
                start += 1f
            }
        }
        // How much more happens in the beats than in any other moment
        val confidence = ((strength / mean - 1f) / 3f).coerceIn(0f, 1f)
        return BeatGrid(bpm = 60_000f / (period * hopMs), beatMs = phase * hopMs, confidence = confidence)
    }

    private fun correlation(values: FloatArray, lag: Int): Float {
        val count = values.size - lag
        if (count < values.size / 4) return 0f
        var sum = 0f
        for (index in 0 until count) sum += values[index] * values[index + lag]
        return sum / count
    }

    private fun strengthAt(onsets: FloatArray, period: Float, start: Float): Float {
        var sum = 0f
        var count = 0
        var position = start
        while (position < onsets.size) {
            val index = position.roundToInt()
            if (index >= onsets.size) break
            val before = if (index > 0) onsets[index - 1] else 0f
            val after = if (index + 1 < onsets.size) onsets[index + 1] else 0f
            sum += onsets[index] * 0.6f + (before + after) * 0.2f
            count++
            position += period
        }
        return if (count == 0) 0f else sum / count
    }

    /** How much the sound grows in each hop, adding the low, the middle and the high part. */
    internal fun onsets(samples: FloatArray, sampleRate: Int, hop: Int): FloatArray {
        val lowPass = 1f - exp(-2f * Math.PI.toFloat() * 150f / sampleRate)
        val midPass = 1f - exp(-2f * Math.PI.toFloat() * 2_000f / sampleRate)
        val frames = samples.size / hop
        val onsets = FloatArray(frames)
        val previous = FloatArray(3)
        var low = 0f
        var mid = 0f
        for (frame in 0 until frames) {
            var lowSum = 0f
            var midSum = 0f
            var highSum = 0f
            for (index in frame * hop until (frame + 1) * hop) {
                val sample = samples[index]
                low += lowPass * (sample - low)
                mid += midPass * (sample - mid)
                val middle = mid - low
                val high = sample - mid
                lowSum += low * low
                midSum += middle * middle
                highSum += high * high
            }
            var growth = 0f
            for ((band, sum) in floatArrayOf(lowSum, midSum, highSum).withIndex()) {
                val level = log10(1e-3f + sqrt(sum / hop))
                if (frame > 0) growth += max(0f, level - previous[band])
                previous[band] = level
            }
            onsets[frame] = growth
        }
        return onsets
    }
}

/** What fits between two songs whose beats go together. */
data class TempoMatch(
    /** How fast the song that ends has to play. */
    val speed: Float,
    /** In real time, how often both have a beat. */
    val periodMs: Float
) {
    /**
     * How much time the ending song has to gain, or to lose if it is negative, for its beats to sound with the others.
     * Both are the time since any beat of each song, in the time of the song.
     */
    fun delayMs(endingMs: Float, startingMs: Float): Float {
        val difference = (startingMs - endingMs / speed).mod(periodMs)
        return if (difference > periodMs / 2) difference - periodMs else difference
    }

    companion object {
        /** More than this is heard as a change in the song. */
        const val MAX_CHANGE = 0.08f
        private const val MIN_CONFIDENCE = 0.12f

        /** Null if they are too different. A song twice as fast as the other also fits. */
        fun of(ending: BeatGrid?, starting: BeatGrid?): TempoMatch? {
            if (ending == null || starting == null) return null
            if (ending.confidence < MIN_CONFIDENCE || starting.confidence < MIN_CONFIDENCE) return null
            val speed = listOf(0.5f, 1f, 2f).map { starting.bpm / (ending.bpm * it) }.minBy { abs(it - 1f) }
            if (abs(speed - 1f) > MAX_CHANGE) return null
            return TempoMatch(speed, minOf(starting.periodMs, ending.periodMs / speed))
        }
    }
}

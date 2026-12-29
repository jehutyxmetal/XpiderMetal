package com.jehutyx.apps.xpidermetal.core.game

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** Finds the beats of a song from how much its sound grows in each frame. The tempo can change little by little. */
internal object BeatTracker {
    private const val PIECE_S = 8f
    private const val SLOWEST_BPM = 55f
    private const val FASTEST_BPM = 210f
    private const val USUAL_BPM = 115f

    /** How much a beat has to be where it is expected, next to being loud. */
    private const val STEADY = 400f

    /** Returns the frames of the beats, in order. Empty if the song is too short to have any. */
    fun beats(growths: FloatArray, framesPerSecond: Float): IntArray {
        if (growths.size < framesPerSecond * PIECE_S / 2) return IntArray(0)
        val clean = normalized(growths, framesPerSecond)
        val periods = periods(clean, framesPerSecond) ?: return IntArray(0)
        val score = FloatArray(clean.size)
        val before = IntArray(clean.size) { -1 }
        for (frame in clean.indices) {
            val period = periods[frame]
            var best = 0f
            for (at in max(0, (frame - period * 1.8f).toInt())..(frame - period * 0.55f).toInt()) {
                val off = ln((frame - at) / period)
                val value = score[at] - STEADY * off * off
                if (value > best) {
                    best = value
                    before[frame] = at
                }
            }
            score[frame] = clean[frame] + best
        }
        var at = (max(0, clean.size - periods.last().roundToInt()) until clean.size).maxBy { score[it] }
        val beats = ArrayList<Int>()
        while (at >= 0) {
            beats += at
            at = before[at]
        }
        return beats.reversed().toIntArray()
    }

    /** A quiet part counts as much as a loud one. */
    private fun normalized(growths: FloatArray, framesPerSecond: Float): FloatArray {
        val around = (framesPerSecond * PIECE_S / 2).toInt()
        val sums = DoubleArray(growths.size + 1)
        val squares = DoubleArray(growths.size + 1)
        for (index in growths.indices) {
            sums[index + 1] = sums[index] + growths[index]
            squares[index + 1] = squares[index] + growths[index] * growths[index]
        }
        return FloatArray(growths.size) {
            val from = max(0, it - around)
            val to = minOf(growths.size, it + around + 1)
            val mean = (sums[to] - sums[from]) / (to - from)
            val spread = sqrt(((squares[to] - squares[from]) / (to - from) - mean * mean).coerceAtLeast(0.0)) + 1e-3
            ((growths[it] - mean) / spread).toFloat().coerceIn(0f, 6f)
        }
    }

    /** How many frames there are from one beat to the next one, around each frame. */
    private fun periods(clean: FloatArray, framesPerSecond: Float): FloatArray? {
        val shortest = (framesPerSecond * 60f / FASTEST_BPM).toInt()
        val longest = (framesPerSecond * 60f / SLOWEST_BPM).toInt() + 1
        val size = (framesPerSecond * PIECE_S).toInt()
        val pieces = (0..max(0, (clean.size - size / 2) / (size / 2))).map { piece ->
            val from = piece * size / 2
            val to = minOf(clean.size, from + size)
            // Twice and four times as long too: a beat that is really there is also heard then
            fun alike(lag: Int): Float {
                var sum = 0f
                for (at in from + lag until to) sum += clean[at] * maxOf(clean[at - lag], if (at - lag > from) clean[at - lag - 1] else 0f, clean[at - lag + 1])
                return sum / max(1, to - from - lag)
            }
            FloatArray(longest + 1) { lag ->
                if (lag < shortest) 0f else {
                    val usual = ln(framesPerSecond * 60f / lag / USUAL_BPM) / 0.7f
                    (alike(lag) + 0.5f * alike(lag * 2)) * exp(-0.5f * usual * usual)
                }
            }
        }
        if (pieces.all { piece -> piece.all { it <= 0f } }) return null
        // The whole song says which tempo it is, and then it can only change a little from one piece to the next one
        val step = 1.12f
        val scores = pieces.map { it.copyOf() }
        val came = pieces.map { IntArray(longest + 1) }
        for (piece in 1 until pieces.size) for (lag in shortest..longest) {
            val near = max(shortest, (lag / step).toInt())..minOf(longest, (lag * step).toInt() + 1)
            val best = near.maxBy { scores[piece - 1][it] - abs(it - lag) * 1e-3f }
            came[piece][lag] = best
            scores[piece][lag] += scores[piece - 1][best]
        }
        val lags = IntArray(pieces.size)
        lags[pieces.lastIndex] = (shortest..longest).maxBy { scores.last()[it] }
        for (piece in pieces.lastIndex downTo 1) lags[piece - 1] = came[piece][lags[piece]]
        return FloatArray(clean.size) { frame ->
            val place = (frame.toFloat() / (size / 2) - 1f).coerceIn(0f, pieces.lastIndex.toFloat())
            val one = place.toInt()
            val other = minOf(one + 1, pieces.lastIndex)
            lags[one] + (lags[other] - lags[one]) * (place - one)
        }
    }
}

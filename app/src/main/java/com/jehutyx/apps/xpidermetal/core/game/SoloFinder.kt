package com.jehutyx.apps.xpidermetal.core.game

import kotlin.math.max
import kotlin.math.sqrt

/** Finds where an instrument stands out for a while, compared with the rest of the same song. */
internal object SoloFinder {
    private const val MOST = 3
    private const val STANDS_OUT = 1.2f

    /** What changes less than this is the same all the time. */
    private const val LEAST_SPREAD = 0.02f
    private const val JOINED_MS = 2_000f

    /**
     * @param own how much the instrument sounds in each step, and [rest] the others. Both from 0 to 1
     * @param minMs what lasts less is only a break
     */
    fun find(own: FloatArray, rest: FloatArray, stepMs: Float, minMs: Int, startMs: Float = 0f): List<GameSolo> {
        if (own.isEmpty()) return emptyList()
        val around = (minMs / stepMs / 4).toInt().coerceAtLeast(1)
        val ownScores = scores(own, around)
        val restScores = scores(rest, around)
        val ownMean = own.average().toFloat()
        val ownSmooth = smooth(own, around)
        val found = ArrayList<IntRange>()
        var from = -1
        for (step in 0..own.size) {
            val stands = step < own.size && ownScores[step] - restScores[step] > STANDS_OUT && ownSmooth[step] >= ownMean * 0.8f && ownMean > LEAST_SPREAD
            if (stands && from < 0) from = step
            if (!stands && from >= 0) {
                val last = found.lastOrNull()
                if (last != null && (from - last.last) * stepMs <= JOINED_MS) found[found.lastIndex] = last.first until step else found += from until step
                from = -1
            }
        }
        return found.filter { (it.last + 1 - it.first) * stepMs >= minMs }
            .sortedByDescending { range -> range.sumOf { (ownScores[it] - restScores[it]).toDouble() } }.take(MOST)
            .map { GameSolo((startMs + it.first * stepMs).toInt(), (startMs + (it.last + 1) * stepMs).toInt()) }.sortedBy { it.startMs }
    }

    /** How far each one is from what is usual. */
    private fun scores(values: FloatArray, around: Int): FloatArray {
        val smooth = smooth(values, around)
        val mean = smooth.average().toFloat()
        var sum = 0f
        for (value in smooth) sum += (value - mean) * (value - mean)
        val spread = max(LEAST_SPREAD, sqrt(sum / smooth.size))
        return FloatArray(smooth.size) { (smooth[it] - mean) / spread }
    }

    private fun smooth(values: FloatArray, around: Int): FloatArray {
        val sums = DoubleArray(values.size + 1)
        for (index in values.indices) sums[index + 1] = sums[index] + values[index]
        return FloatArray(values.size) {
            val from = max(0, it - around)
            val to = minOf(values.size, it + around + 1)
            ((sums[to] - sums[from]) / (to - from)).toFloat()
        }
    }
}

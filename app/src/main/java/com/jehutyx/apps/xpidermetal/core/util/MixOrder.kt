package com.jehutyx.apps.xpidermetal.core.util

import kotlin.math.abs
import kotlin.math.log2

object MixOrder {
    /**
     * From the first song on, always the one with the closest tempo of those that are left. A song twice as fast is not
     * far, because its beats also fit. Those of unknown tempo go last.
     */
    fun <T> byTempo(songs: List<T>, bpmOf: (T) -> Float?): List<T> {
        val (known, unknown) = songs.partition { bpmOf(it) != null }
        if (known.isEmpty()) return songs
        val left = known.toMutableList()
        val ordered = mutableListOf(left.removeAt(0))
        while (left.isNotEmpty()) {
            val bpm = bpmOf(ordered.last())!!
            val next = left.minBy { distance(bpm, bpmOf(it)!!) }
            left.remove(next)
            ordered += next
        }
        return ordered + unknown
    }

    internal fun distance(a: Float, b: Float): Float {
        val octaves = abs(log2(a / b))
        return minOf(octaves, abs(octaves - 1f) + 0.02f)
    }
}

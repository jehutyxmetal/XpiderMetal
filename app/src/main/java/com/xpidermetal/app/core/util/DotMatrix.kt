package com.xpidermetal.app.core.util

import kotlin.math.hypot

/** Turns a picture into the brightness of each dot of a square dot matrix, from 0 (off) to 1. */
object DotMatrix {

    /** @param argb the pixels of a square picture whose side is [cells] * [samples]. */
    fun levels(argb: IntArray, cells: Int, samples: Int): FloatArray {
        val side = cells * samples
        require(argb.size == side * side) { "Expected ${side * side} pixels, got ${argb.size}" }
        val levels = FloatArray(cells * cells)
        argb.forEachIndexed { index, color ->
            val cell = index / side / samples * cells + index % side / samples
            levels[cell] += luminance(color) / (samples * samples)
        }
        return stretchContrast(levels)
    }

    /** A record, for the songs without a cover. */
    fun record(cells: Int): FloatArray {
        val center = (cells - 1) / 2f
        return FloatArray(cells * cells) { index ->
            val radius = hypot(index % cells - center, index / cells - center) / (cells / 2f)
            when {
                radius < 0.07f -> 0f
                radius < 0.3f -> 1f
                radius < 0.4f || radius > 0.92f -> 0f
                else -> 0.6f
            }
        }
    }

    /** Many covers of metal are almost black: without this they would be an empty grid. */
    private fun stretchContrast(levels: FloatArray): FloatArray {
        val sorted = levels.sortedArray()
        val low = sorted[(sorted.lastIndex * 0.02f).toInt()]
        val high = sorted[(sorted.lastIndex * 0.98f).toInt()]
        // A flat picture has nothing to stretch, only noise
        if (high - low < MIN_RANGE) return levels
        return FloatArray(levels.size) { ((levels[it] - low) / (high - low)).coerceIn(0f, 1f) }
    }

    private fun luminance(color: Int): Float {
        val red = color shr 16 and 0xFF
        val green = color shr 8 and 0xFF
        val blue = color and 0xFF
        return (0.2126f * red + 0.7152f * green + 0.0722f * blue) / 255f
    }

    private const val MIN_RANGE = 0.04f
}

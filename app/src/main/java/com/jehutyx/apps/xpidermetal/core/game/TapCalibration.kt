package com.jehutyx.apps.xpidermetal.core.game

import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.roundToInt
import kotlin.math.sin

/** Measures how late the sound is heard, from somebody who touches along with clicks. */
class TapCalibration {
    private val offs = ArrayList<Float>()

    /** The first ones are only to catch the rhythm. */
    val count: Int get() = offs.size
    val isComplete: Boolean get() = offs.size >= TAPS

    /** @param timeMs of the clicks, as the player tells it */
    fun tap(timeMs: Float) {
        if (isComplete || timeMs < FIRST_MS - EARLIEST_MS) return
        // Bluetooth can be much later than its click, but nobody is much earlier
        offs += (timeMs - FIRST_MS + EARLIEST_MS).mod(EVERY_MS.toFloat()) - EARLIEST_MS
    }

    /** Null if the touches don't follow the clicks. */
    fun delayMs(): Int? {
        val counted = offs.drop(WARM_UP)
        if (counted.isEmpty()) return null
        val middle = median(counted)
        if (median(counted.map { abs(it - middle) }) > UNSTEADY_MS) return null
        return (middle / 5f).roundToInt() * 5
    }

    private fun median(values: List<Float>): Float {
        val sorted = values.sorted()
        return (sorted[(sorted.size - 1) / 2] + sorted[sorted.size / 2]) / 2f
    }

    companion object {
        const val TAPS = 16
        const val FIRST_MS = 1_200
        const val EVERY_MS = 600
        private const val EARLIEST_MS = 150
        private const val WARM_UP = 4
        private const val UNSTEADY_MS = 45f

        /** Enough to miss some. */
        private const val CLICKS = 32
        private const val RATE = 44_100

        /** The clicks as a WAV file. */
        fun clicks(): ByteArray {
            val samples = ShortArray((FIRST_MS + CLICKS * EVERY_MS) * (RATE / 100) / 10)
            for (click in 0 until CLICKS) {
                val from = (FIRST_MS + click * EVERY_MS) * (RATE / 100) / 10
                for (index in 0 until RATE / 25) {
                    val time = index / RATE.toFloat()
                    samples[from + index] = (24_000 * exp(-time * 120f) * sin(2 * PI.toFloat() * 1_500f * time)).toInt().toShort()
                }
            }
            val size = samples.size * 2
            val file = ByteBuffer.allocate(44 + size).order(ByteOrder.LITTLE_ENDIAN)
            file.put("RIFF".toByteArray()).putInt(36 + size).put("WAVEfmt ".toByteArray()).putInt(16)
            file.putShort(1).putShort(1).putInt(RATE).putInt(RATE * 2).putShort(2).putShort(16)
            file.put("data".toByteArray()).putInt(size)
            samples.forEach(file::putShort)
            return file.array()
        }
    }
}

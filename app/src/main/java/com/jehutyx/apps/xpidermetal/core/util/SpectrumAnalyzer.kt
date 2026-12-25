package com.jehutyx.apps.xpidermetal.core.util

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/** How loud each band of a piece of sound is, from low to high. Not thread safe: it reuses its buffers. */
class SpectrumAnalyzer(private val bands: Int) {
    private val real = FloatArray(WINDOW)
    private val imaginary = FloatArray(WINDOW)
    private val hann = FloatArray(WINDOW) { (0.5 - 0.5 * cos(2 * PI * it / WINDOW)).toFloat() }
    private val cosines = FloatArray(WINDOW / 2) { cos(2 * PI * it / WINDOW).toFloat() }
    private val sines = FloatArray(WINDOW / 2) { sin(2 * PI * it / WINDOW).toFloat() }

    /**
     * Fills [levels] with values from 0 to 1. [samples] is a ring of [WINDOW] mono samples from -1 to 1
     * whose oldest one is at [start].
     */
    fun analyze(samples: FloatArray, start: Int, sampleRate: Float, levels: FloatArray) {
        for (i in 0 until WINDOW) {
            real[i] = samples[(start + i) and (WINDOW - 1)] * hann[i]
            imaginary[i] = 0f
        }
        transform()

        val binHz = sampleRate / WINDOW
        for (band in 0 until bands) {
            val fromHz = edgeHz(band)
            val toHz = edgeHz(band + 1)
            val first = (fromHz / binHz).toInt().coerceIn(1, WINDOW / 2 - 1)
            val last = (toHz / binHz).toInt().coerceIn(first, WINDOW / 2 - 1)
            var loudest = 0f
            for (bin in first..last) {
                loudest = max(loudest, real[bin] * real[bin] + imaginary[bin] * imaginary[bin])
            }
            // The window halves the amplitude, which is split between two halves of the spectrum
            val amplitude = sqrt(loudest) / (WINDOW / 4)
            // Music has less energy the higher it sounds
            val tilt = TILT_DB_PER_OCTAVE * (ln(sqrt(fromHz * toHz) / LOWEST_HZ) / ln(2f))
            val db = 20f * log10(amplitude + 1e-7f) + tilt
            levels[band] = ((db - FLOOR_DB) / (CEILING_DB - FLOOR_DB)).coerceIn(0f, 1f)
        }
    }

    private fun edgeHz(edge: Int): Float = LOWEST_HZ * (HIGHEST_HZ / LOWEST_HZ).pow(edge.toFloat() / bands)

    /** In place radix-2 FFT. */
    private fun transform() {
        var j = 0
        for (i in 1 until WINDOW) {
            var bit = WINDOW shr 1
            while (j and bit != 0) {
                j = j xor bit
                bit = bit shr 1
            }
            j = j or bit
            if (i < j) {
                val swapped = real[i]
                real[i] = real[j]
                real[j] = swapped
            }
        }
        var size = 2
        while (size <= WINDOW) {
            val half = size / 2
            val step = WINDOW / size
            for (block in 0 until WINDOW step size) {
                for (k in 0 until half) {
                    val a = block + k
                    val b = a + half
                    val wr = cosines[k * step]
                    val wi = -sines[k * step]
                    val re = real[b] * wr - imaginary[b] * wi
                    val im = real[b] * wi + imaginary[b] * wr
                    real[b] = real[a] - re
                    imaginary[b] = imaginary[a] - im
                    real[a] += re
                    imaginary[a] += im
                }
            }
            size *= 2
        }
    }

    companion object {
        /** A power of two. */
        const val WINDOW = 2048
        private const val LOWEST_HZ = 45f
        private const val HIGHEST_HZ = 14_000f
        private const val FLOOR_DB = -46f
        private const val CEILING_DB = -4f
        private const val TILT_DB_PER_OCTAVE = 2.5f
    }
}

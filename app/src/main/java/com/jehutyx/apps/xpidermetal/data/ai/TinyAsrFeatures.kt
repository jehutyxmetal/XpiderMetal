package com.jehutyx.apps.xpidermetal.data.ai

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

/** What TinyASR hears: the energy of 80 mel bands each 10 ms, as Kaldi calculates it. */
object TinyAsrFeatures {
    const val BANDS = 80
    const val HOP = 160
    private const val WINDOW = 400
    private const val FFT = 512
    private const val PAD_LEFT = WINDOW / 2 - HOP / 2
    private const val PRE_EMPHASIS = 0.97
    private const val LOWEST_HZ = 20.0
    private const val HIGHEST_HZ = 7_600.0
    private const val FLOOR = 1.1920929e-7

    private val window = DoubleArray(WINDOW) { (0.5 - 0.5 * cos(2 * PI * it / (WINDOW - 1))).pow(0.85) }
    private val cosines = DoubleArray(FFT / 2) { cos(2 * PI * it / FFT) }
    private val sines = DoubleArray(FFT / 2) { -sin(2 * PI * it / FFT) }

    private class Band(val first: Int, val weights: DoubleArray)

    private val bands: List<Band> = run {
        val low = mel(LOWEST_HZ)
        val step = (mel(HIGHEST_HZ) - low) / (BANDS + 1)
        List(BANDS) { band ->
            val left = low + band * step
            val weights = DoubleArray(FFT / 2 + 1) { bin ->
                val at = mel(bin * AudioPcmDecoder.TARGET_SAMPLE_RATE.toDouble() / FFT)
                max(0.0, min((at - left) / step, (left + 2 * step - at) / step))
            }
            val first = weights.indexOfFirst { it > 0 }.coerceAtLeast(0)
            Band(first, weights.copyOfRange(first, weights.indexOfLast { it > 0 }.coerceAtLeast(first) + 1))
        }
    }

    private fun mel(hz: Double) = 1127.0 * ln(1 + hz / 700)

    fun frameCount(samples: Int): Int = (samples + HOP / 2) / HOP

    /** The [BANDS] of each frame, one after the other. */
    fun of(samples: FloatArray): FloatArray {
        val frames = if (samples.size < WINDOW) 0 else frameCount(samples.size)
        val result = FloatArray(frames * BANDS)
        val cut = DoubleArray(WINDOW)
        val real = DoubleArray(FFT)
        val imaginary = DoubleArray(FFT)
        for (frame in 0 until frames) {
            val start = frame * HOP - PAD_LEFT
            var mean = 0.0
            for (i in 0 until WINDOW) {
                cut[i] = samples[mirrored(start + i, samples.size)].toDouble()
                mean += cut[i]
            }
            mean /= WINDOW
            real.fill(0.0)
            imaginary.fill(0.0)
            for (i in 0 until WINDOW) {
                val previous = cut[max(0, i - 1)] - mean
                real[i] = (cut[i] - mean - PRE_EMPHASIS * previous) * window[i]
            }
            transform(real, imaginary)
            for (band in 0 until BANDS) {
                var energy = 0.0
                val (first, weights) = bands[band].let { it.first to it.weights }
                for (i in weights.indices) {
                    val bin = first + i
                    energy += weights[i] * (real[bin] * real[bin] + imaginary[bin] * imaginary[bin])
                }
                result[frame * BANDS + band] = ln(max(energy, FLOOR)).toFloat()
            }
        }
        return result
    }

    /** Before the start and after the end, the sound is repeated backwards. */
    private fun mirrored(index: Int, size: Int): Int = when {
        index < 0 -> -index - 1
        index >= size -> 2 * size - 1 - index
        else -> index
    }

    /** Fast Fourier transform, in place. */
    private fun transform(real: DoubleArray, imaginary: DoubleArray) {
        var j = 0
        for (i in 1 until FFT) {
            var bit = FFT shr 1
            while (j and bit != 0) {
                j = j xor bit
                bit = bit shr 1
            }
            j = j or bit
            if (i < j) {
                real[i] = real[j].also { real[j] = real[i] }
                imaginary[i] = imaginary[j].also { imaginary[j] = imaginary[i] }
            }
        }
        var length = 2
        while (length <= FFT) {
            val half = length / 2
            val step = FFT / length
            for (start in 0 until FFT step length) {
                for (k in 0 until half) {
                    val a = start + k
                    val b = a + half
                    val c = cosines[k * step]
                    val s = sines[k * step]
                    val r = real[b] * c - imaginary[b] * s
                    val i = real[b] * s + imaginary[b] * c
                    real[b] = real[a] - r
                    imaginary[b] = imaginary[a] - i
                    real[a] += r
                    imaginary[a] += i
                }
            }
            length *= 2
        }
    }
}

package com.jehutyx.apps.xpidermetal.core.audio

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** How loud each song is during a mix, so that together they sound as loud as one. */
object FadeCurve {
    fun ending(progress: Float): Float = cos(progress.coerceIn(0f, 1f) * PI.toFloat() / 2)
    fun starting(progress: Float): Float = sin(progress.coerceIn(0f, 1f) * PI.toFloat() / 2)
}

/**
 * Puts songs one after another. The last [fadeFrames] of each are kept until the next one comes, to mix them.
 * Everything is interleaved stereo at the same rate.
 */
class SongJoiner(fadeFrames: Int, private val output: (FloatArray, sampleCount: Int) -> Unit) {
    private val fadeSamples = fadeFrames * 2

    /** What has not gone out yet, up to [pendingSize]. */
    private var pending = FloatArray(fadeSamples + 16_384)
    private var pendingSize = 0

    /** The end of the last song, and how much of it is already mixed. */
    private var tail = FloatArray(0)
    private var mixed = 0

    fun beginSong() {
        endTail()
        send(pendingSize - fadeSamples)
        tail = pending.copyOf(pendingSize)
        pendingSize = 0
        mixed = 0
    }

    fun add(samples: FloatArray, count: Int) {
        if (pendingSize + count > pending.size) pending = pending.copyOf((pendingSize + count) * 2)
        for (index in 0 until count) {
            pending[pendingSize++] = if (mixed < tail.size) {
                val progress = progress()
                val before = tail[mixed++]
                before * FadeCurve.ending(progress) + samples[index] * FadeCurve.starting(progress)
            } else {
                samples[index]
            }
        }
        // Not every time: what stays has to be moved
        if (pendingSize - fadeSamples >= SEND_SAMPLES) send(pendingSize - fadeSamples)
    }

    fun finish() {
        endTail()
        send(pendingSize)
    }

    /** A song shorter than the mix: the one before it goes on. */
    private fun endTail() {
        val left = tail.size - mixed
        if (left <= 0) return
        if (pendingSize + left > pending.size) pending = pending.copyOf(pendingSize + left)
        while (mixed < tail.size) {
            val gain = FadeCurve.ending(progress())
            pending[pendingSize++] = tail[mixed++] * gain
        }
    }

    /** The same one for both channels. */
    private fun progress(): Float = (mixed / 2 * 2).toFloat() / tail.size

    private fun send(count: Int) {
        if (count <= 0) return
        output(pending, count)
        pending.copyInto(pending, 0, count, pendingSize)
        pendingSize -= count
    }

    private companion object {
        const val SEND_SAMPLES = 1 shl 16
    }
}

/** Brings interleaved sound with any number of channels to stereo at [toRate]. For one song. */
class StereoResampler(private val fromRate: Int, private val toRate: Int, private val channels: Int) {
    private val step = fromRate.toDouble() / toRate

    /** The last four frames, to draw a curve through them. */
    private val left = FloatArray(4)
    private val right = FloatArray(4)

    /** Where the next frame goes after the second of those. */
    private var position = 1.0
    private var output = FloatArray(0)

    /** Valid until the next call, only up to [size]. */
    var size = 0
        private set

    fun convert(samples: FloatArray, count: Int): FloatArray {
        val frames = count / channels
        val needed = ((frames / step).toInt() + 4) * 2
        if (output.size < needed) output = FloatArray(needed)
        size = 0
        for (frame in 0 until frames) {
            val base = frame * channels
            val l = samples[base]
            val r = if (channels > 1) samples[base + 1] else l
            if (fromRate == toRate) {
                output[size++] = l
                output[size++] = r
                continue
            }
            push(left, l)
            push(right, r)
            position -= 1.0
            while (position < 1.0) {
                val t = position.toFloat()
                output[size++] = curve(left, t)
                output[size++] = curve(right, t)
                position += step
            }
        }
        return output
    }

    private fun push(values: FloatArray, value: Float) {
        values[0] = values[1]
        values[1] = values[2]
        values[2] = values[3]
        values[3] = value
    }

    private fun curve(v: FloatArray, t: Float): Float {
        val a = 0.5f * (v[3] - v[0]) + 1.5f * (v[1] - v[2])
        val b = v[0] - 2.5f * v[1] + 2f * v[2] - 0.5f * v[3]
        val c = 0.5f * (v[2] - v[0])
        return ((a * t + b) * t + c) * t + v[1]
    }
}

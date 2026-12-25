package com.jehutyx.apps.xpidermetal.player

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.tanh

object ReplayGainMath {
    const val MIN_GAIN_DB = -24f
    const val MAX_GAIN_DB = 18f

    fun dbToLinear(db: Float): Float {
        val clamped = db.coerceIn(MIN_GAIN_DB, MAX_GAIN_DB)
        return 10.0.pow(clamped / 20.0).toFloat()
    }

    /** Soft-knee limiter above 0.95 amplitude to prevent harsh digital clipping on loud metal masters. */
    fun softLimit(sample: Float): Float {
        val a = abs(sample)
        if (a <= 0.95f) return sample
        val sign = if (sample >= 0f) 1f else -1f
        val excess = (a - 0.95f) / 0.05f
        return sign * (0.95f + 0.05f * tanh(excess.toDouble()).toFloat())
    }
}

@OptIn(UnstableApi::class)
class ReplayGainAudioProcessor : BaseAudioProcessor() {

    @Volatile
    private var linearGain: Float = 1.0f

    fun setGainDb(db: Float) {
        linearGain = if (abs(db) < 0.05f) 1.0f else ReplayGainMath.dbToLinear(db)
    }

    fun copyGainOf(other: ReplayGainAudioProcessor) {
        linearGain = other.linearGain
    }

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        return when (inputAudioFormat.encoding) {
            C.ENCODING_PCM_16BIT, C.ENCODING_PCM_FLOAT -> inputAudioFormat
            else -> AudioProcessor.AudioFormat.NOT_SET
        }
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val gain = linearGain
        val remaining = inputBuffer.remaining()
        if (remaining == 0) return

        val outputBuffer = replaceOutputBuffer(remaining)

        if (abs(gain - 1.0f) < 0.001f) {
            outputBuffer.put(inputBuffer)
            outputBuffer.flip()
            return
        }

        when (inputAudioFormat.encoding) {
            C.ENCODING_PCM_16BIT -> {
                while (inputBuffer.remaining() >= 2) {
                    val sample = inputBuffer.short.toFloat() / 32768f
                    val scaled = ReplayGainMath.softLimit(sample * gain)
                    val out = (scaled * 32767f).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                    outputBuffer.putShort(out.toShort())
                }
            }
            C.ENCODING_PCM_FLOAT -> {
                while (inputBuffer.remaining() >= 4) {
                    val sample = inputBuffer.float
                    outputBuffer.putFloat(ReplayGainMath.softLimit(sample * gain))
                }
            }
            else -> outputBuffer.put(inputBuffer)
        }

        outputBuffer.flip()
    }
}

package com.jehutyx.apps.xpidermetal.data.ai

import com.jehutyx.apps.xpidermetal.R
import com.jehutyx.apps.xpidermetal.core.util.AppStrings
import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.nio.ByteOrder
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

data class DecodedAudio16k(
    val samples: FloatArray,
    val sampleRate: Int = 16_000,
    val durationMs: Long
)

/**
 * Decodes local MP3/FLAC/M4A/OGG/Opus tracks into 16 kHz mono float PCM using Android's native
 * MediaExtractor + MediaCodec, and extracts vocal-band (300–3200 Hz) energy envelopes.
 */
@Singleton
class AudioPcmDecoder @Inject constructor(
    @ApplicationContext private val context: Context,
    private val strings: AppStrings
) {
    companion object {
        const val TARGET_SAMPLE_RATE = 16_000
        // Cap at 15 minutes (~14.4M float samples ~ 57 MB) to stay memory-safe on mobile
        private const val MAX_SAMPLES = TARGET_SAMPLE_RATE * 60 * 15
    }

    suspend fun decodeToMono16k(contentUri: Uri): DecodedAudio16k = withContext(Dispatchers.IO) {
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        try {
            extractor.setDataSource(context, contentUri, null)
            var trackIndex = -1
            var inputFormat: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val fmt = extractor.getTrackFormat(i)
                val mime = fmt.getString(MediaFormat.KEY_MIME).orEmpty()
                if (mime.startsWith("audio/")) {
                    trackIndex = i
                    inputFormat = fmt
                    break
                }
            }
            require(trackIndex >= 0 && inputFormat != null) { strings.get(R.string.ai_error_not_decodable) }

            extractor.selectTrack(trackIndex)
            val mime = inputFormat.getString(MediaFormat.KEY_MIME)!!
            val srcRate = inputFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            val channels = inputFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceAtLeast(1)

            codec = MediaCodec.createDecoderByType(mime)
            codec.configure(inputFormat, null, null, 0)
            codec.start()

            val bufferInfo = MediaCodec.BufferInfo()
            val outSamples = FloatArrayBuilder(initialCapacity = TARGET_SAMPLE_RATE * 60)
            val ratio = srcRate.toDouble() / TARGET_SAMPLE_RATE.toDouble()
            var resampleAcc = 0.0
            // The mean of the samples that become one: skipping them would add noise from the cymbals
            var sum = 0f
            var summed = 0
            var inputDone = false
            var outputDone = false

            while (!outputDone && outSamples.size < MAX_SAMPLES) {
                if (!inputDone) {
                    val inIdx = codec.dequeueInputBuffer(10_000L)
                    if (inIdx >= 0) {
                        val inBuf = codec.getInputBuffer(inIdx)!!
                        val sampleSize = extractor.readSampleData(inBuf, 0)
                        if (sampleSize < 0) {
                            codec.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            codec.queueInputBuffer(inIdx, 0, sampleSize, extractor.sampleTime, 0)
                            extractor.advance()
                        }
                    }
                }

                val outIdx = codec.dequeueOutputBuffer(bufferInfo, 10_000L)
                if (outIdx >= 0) {
                    if (bufferInfo.size > 0) {
                        val outBuf = codec.getOutputBuffer(outIdx)!!
                        outBuf.position(bufferInfo.offset)
                        outBuf.limit(bufferInfo.offset + bufferInfo.size)
                        val shortBuf = outBuf.order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
                        val frameCount = shortBuf.remaining() / channels

                        for (f in 0 until frameCount) {
                            var mono = 0f
                            for (c in 0 until channels) {
                                mono += shortBuf.get().toFloat() / 32768f
                            }
                            mono /= channels

                            sum += mono
                            summed++
                            resampleAcc += 1.0
                            if (resampleAcc >= ratio) {
                                val mean = sum / summed
                                sum = 0f
                                summed = 0
                                while (resampleAcc >= ratio && outSamples.size < MAX_SAMPLES) {
                                    outSamples.add(mean)
                                    resampleAcc -= ratio
                                }
                            }
                        }
                    }
                    codec.releaseOutputBuffer(outIdx, false)
                    if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                        outputDone = true
                    }
                }
            }

            val pcm = outSamples.toFloatArray()
            val durationMs = (pcm.size.toLong() * 1000L) / TARGET_SAMPLE_RATE
            DecodedAudio16k(pcm, TARGET_SAMPLE_RATE, durationMs)
        } finally {
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
            runCatching { extractor.release() }
        }
    }

    /**
     * Computes normalized vocal-band (300–3200 Hz) RMS energy per frame (default 32ms = 512 samples @ 16kHz),
     * suppressing sub-bass double-kick drums and ultra-high cymbal fizz common in extreme metal.
     */
    fun computeVocalBandEnvelope(samples: FloatArray, frameSamples: Int = 512): FloatArray {
        if (samples.size < frameSamples) return FloatArray(0)
        // Simple biquad bandpass centered at ~1200 Hz (Q = 0.8) @ 16 kHz
        val f0 = 1200.0
        val fs = TARGET_SAMPLE_RATE.toDouble()
        val w0 = 2.0 * PI * f0 / fs
        val alpha = sin(w0) / (2.0 * 0.8)
        val b0 = (alpha / (1.0 + alpha)).toFloat()
        val b2 = (-alpha / (1.0 + alpha)).toFloat()
        val a1 = ((-2.0 * cos(w0)) / (1.0 + alpha)).toFloat()
        val a2 = ((1.0 - alpha) / (1.0 + alpha)).toFloat()

        val frameCount = samples.size / frameSamples
        val energies = FloatArray(frameCount)
        var x1 = 0f; var x2 = 0f; var y1 = 0f; var y2 = 0f
        var maxEnergy = 1e-6f

        for (f in 0 until frameCount) {
            val base = f * frameSamples
            var sumSq = 0.0
            for (i in 0 until frameSamples) {
                val x0 = samples[base + i]
                val y0 = b0 * x0 + b2 * x2 - a1 * y1 - a2 * y2
                x2 = x1; x1 = x0
                y2 = y1; y1 = y0
                sumSq += (y0 * y0).toDouble()
            }
            val rms = sqrt(sumSq / frameSamples).toFloat()
            energies[f] = rms
            if (rms > maxEnergy) maxEnergy = rms
        }

        for (i in energies.indices) {
            energies[i] = (energies[i] / maxEnergy).coerceIn(0f, 1f)
        }
        return energies
    }

    private class FloatArrayBuilder(initialCapacity: Int) {
        private var data = FloatArray(initialCapacity.coerceAtLeast(1024))
        var size: Int = 0
            private set

        fun add(v: Float) {
            if (size == data.size) {
                data = data.copyOf(data.size + (data.size / 2).coerceAtLeast(16_000))
            }
            data[size++] = v
        }

        fun toFloatArray(): FloatArray = data.copyOf(size)
    }
}

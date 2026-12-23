package com.xpidermetal.app.player

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.ForwardingAudioSink
import com.xpidermetal.app.core.util.SpectrumAnalyzer
import java.nio.ByteBuffer
import java.util.concurrent.atomic.AtomicInteger
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.roundToInt

/**
 * The spectrum of what is heard at this moment. It comes from the player's own samples, so it needs no
 * permission to record. They reach the sink up to a second before they sound: each spectrum is kept with
 * its time until then.
 */
@Singleton
class AudioSpectrum @Inject constructor() {
    private val watchers = AtomicInteger()
    private val times = LongArray(FRAMES)
    private val frames = Array(FRAMES) { FloatArray(BANDS) }
    private var next = 0
    private var count = 0
    private var positionUs = 0L
    private var positionReadAtNs = 0L

    /** Nothing is analyzed while nobody is looking. */
    val isWatched: Boolean get() = watchers.get() > 0

    fun watch() {
        watchers.incrementAndGet()
    }

    fun unwatch() {
        watchers.decrementAndGet()
    }

    @Synchronized
    internal fun add(timeUs: Long, levels: FloatArray) {
        times[next] = timeUs
        levels.copyInto(frames[next])
        next = (next + 1) % FRAMES
        count = (count + 1).coerceAtMost(FRAMES)
    }

    @Synchronized
    internal fun clear() {
        count = 0
    }

    @Synchronized
    internal fun onPosition(timeUs: Long) {
        positionUs = timeUs
        positionReadAtNs = System.nanoTime()
    }

    /** Copies what sounds now into [levels], or returns false if that is not known. */
    @Synchronized
    fun read(levels: FloatArray): Boolean {
        val nowUs = positionUs + ((System.nanoTime() - positionReadAtNs) / 1_000L).coerceIn(0L, 100_000L)
        for (age in 1..count) {
            val index = (next - age + FRAMES) % FRAMES
            if (times[index] > nowUs) continue
            if (nowUs - times[index] > STALE_US) return false
            frames[index].copyInto(levels)
            return true
        }
        return false
    }

    companion object {
        const val BANDS = 32
        private const val FRAMES = 256
        private const val STALE_US = 250_000L
    }
}

/** Hands the samples to [spectrum] on their way to [sink], without changing them. */
@OptIn(UnstableApi::class)
class SpectrumAudioSink(sink: AudioSink, private val spectrum: AudioSpectrum) : ForwardingAudioSink(sink) {
    private val analyzer = SpectrumAnalyzer(AudioSpectrum.BANDS)
    private val window = FloatArray(SpectrumAnalyzer.WINDOW)
    private val levels = FloatArray(AudioSpectrum.BANDS)
    private var position = 0
    private var untilNext = HOP

    private var encoding = C.ENCODING_INVALID
    private var channels = 0
    private var sampleRate = 0

    /** The same buffer comes again when the sink had no room for all of it. */
    private var lastTimeUs = C.TIME_UNSET

    override fun configure(inputFormat: Format, specifiedBufferSize: Int, outputChannels: IntArray?) {
        super.configure(inputFormat, specifiedBufferSize, outputChannels)
        val isPcm = inputFormat.sampleMimeType == MimeTypes.AUDIO_RAW
        encoding = if (isPcm) inputFormat.pcmEncoding else C.ENCODING_INVALID
        channels = inputFormat.channelCount
        sampleRate = inputFormat.sampleRate
    }

    override fun handleBuffer(buffer: ByteBuffer, presentationTimeUs: Long, encodedAccessUnitCount: Int): Boolean {
        if (presentationTimeUs != lastTimeUs) {
            lastTimeUs = presentationTimeUs
            if (spectrum.isWatched) analyze(buffer.duplicate().order(buffer.order()), presentationTimeUs)
        }
        return super.handleBuffer(buffer, presentationTimeUs, encodedAccessUnitCount)
    }

    override fun getCurrentPositionUs(sourceEnded: Boolean): Long =
        super.getCurrentPositionUs(sourceEnded).also {
            if (it != AudioSink.CURRENT_POSITION_NOT_SET) spectrum.onPosition(it)
        }

    override fun flush() {
        forget()
        super.flush()
    }

    override fun reset() {
        forget()
        super.reset()
    }

    private fun forget() {
        lastTimeUs = C.TIME_UNSET
        window.fill(0f)
        spectrum.clear()
    }

    private fun analyze(buffer: ByteBuffer, timeUs: Long) {
        val sampleBytes = when (encoding) {
            C.ENCODING_PCM_16BIT -> 2
            C.ENCODING_PCM_24BIT -> 3
            C.ENCODING_PCM_32BIT, C.ENCODING_PCM_FLOAT -> 4
            else -> return
        }
        if (channels <= 0 || sampleRate <= 0) return
        // High resolution files are brought near 48 kHz, so that every window lasts about the same
        val joined = (sampleRate / 48_000f).roundToInt().coerceAtLeast(1)
        val rate = sampleRate.toFloat() / joined
        val values = joined * channels
        var read = 0
        while (buffer.remaining() >= values * sampleBytes) {
            var sum = 0f
            repeat(values) { sum += sample(buffer) }
            window[position] = sum / values
            position = (position + 1) and (SpectrumAnalyzer.WINDOW - 1)
            read++
            if (--untilNext == 0) {
                untilNext = HOP
                analyzer.analyze(window, position, rate, levels)
                spectrum.add(timeUs + (read * 1_000_000f / rate).toLong(), levels)
            }
        }
    }

    private fun sample(buffer: ByteBuffer): Float = when (encoding) {
        C.ENCODING_PCM_16BIT -> buffer.short / 32_768f
        C.ENCODING_PCM_24BIT -> {
            val low = buffer.get().toInt() and 0xFF
            val middle = buffer.get().toInt() and 0xFF
            ((buffer.get().toInt() shl 16) or (middle shl 8) or low) / 8_388_608f
        }
        C.ENCODING_PCM_32BIT -> buffer.int / 2_147_483_648f
        else -> buffer.float
    }

    private companion object {
        const val HOP = 1024
    }
}

package com.jehutyx.apps.xpidermetal.player

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.ForwardingAudioSink
import com.jehutyx.apps.xpidermetal.core.util.SpectrumAnalyzer
import java.nio.ByteBuffer
import java.util.concurrent.atomic.AtomicInteger
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.roundToInt

/**
 * The spectrum of what is heard at this moment. It comes from the player's own samples, so it needs no
 * permission to record. They reach the sink up to a second before they sound: each spectrum is kept with
 * its time until then.
 *
 * Nothing is analyzed while nobody is looking, but the last samples are kept: the ones that have not sounded yet are
 * analyzed as soon as somebody looks, instead of waiting for new ones to sound.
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
    private val recent = FloatArray(RECENT)
    private val window = FloatArray(SpectrumAnalyzer.WINDOW)
    private val levels = FloatArray(AudioSpectrum.BANDS)

    /** How many samples came since the last interruption, and how many of them are analyzed. */
    private var written = 0L
    private var analyzed = 0L
    private var recentRate = 0f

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
            keep(buffer.duplicate().order(buffer.order()), presentationTimeUs)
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
        restart()
        spectrum.clear()
    }

    private fun restart() {
        recent.fill(0f)
        written = 0L
        analyzed = 0L
    }

    private fun keep(buffer: ByteBuffer, timeUs: Long) {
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
        if (rate != recentRate) {
            restart()
            recentRate = rate
        }
        val values = joined * channels
        val before = written
        while (buffer.remaining() >= values * sampleBytes) {
            var sum = 0f
            repeat(values) { sum += sample(buffer) }
            recent[(written++ and (RECENT - 1L)).toInt()] = sum / values
        }
        if (spectrum.isWatched) analyze(rate, endUs = timeUs + ((written - before) * 1_000_000.0 / rate).toLong())
    }

    /** All that is pending and still kept. [endUs] is the time of the last sample. */
    private fun analyze(rate: Float, endUs: Long) {
        analyzed = maxOf(analyzed, (written - (RECENT - SpectrumAnalyzer.WINDOW)) / HOP * HOP)
        while (written - analyzed >= HOP) {
            analyzed += HOP
            val start = analyzed - SpectrumAnalyzer.WINDOW
            for (index in window.indices) window[index] = recent[((start + index) and (RECENT - 1L)).toInt()]
            analyzer.analyze(window, 0, rate, levels)
            spectrum.add(endUs - ((written - analyzed) * 1_000_000.0 / rate).toLong(), levels)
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

        /** A power of two. More than a second, which is as early as they come. */
        const val RECENT = 1 shl 17
    }
}

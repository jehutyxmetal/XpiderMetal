package com.jehutyx.apps.xpidermetal.player

import android.content.Context
import android.os.Handler
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.Timeline
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.audio.AudioRendererEventListener
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.MediaCodecAudioRenderer
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector
import androidx.media3.exoplayer.source.MediaSource
import com.jehutyx.apps.xpidermetal.core.model.AudioSettings
import com.jehutyx.apps.xpidermetal.core.model.ReplayGainMode
import com.jehutyx.apps.xpidermetal.core.model.Track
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

/** The gain of each song, ready before it plays: looking it up once the song sounds would change its volume at the beginning. */
class TrackGains {
    @Volatile
    private var byTrack: Map<Long, Float> = emptyMap()

    /** 0 for what is not a song of the library, such as the radio. */
    fun dbOf(trackId: Long?): Float = trackId?.let(byTrack::get) ?: 0f

    fun setAll(gains: Map<Long, Float>) {
        byTrack = gains
    }

    /** For a song that plays before the library is read. */
    fun addIfMissing(trackId: Long, gainDb: Float) {
        if (trackId !in byTrack) byTrack = byTrack + (trackId to gainDb)
    }

    companion object {
        fun of(track: Track, settings: AudioSettings): Float {
            val tagGain = when (settings.replayGainMode) {
                ReplayGainMode.TRACK -> track.replayGainTrackDb ?: track.replayGainAlbumDb
                ReplayGainMode.ALBUM -> track.replayGainAlbumDb ?: track.replayGainTrackDb
                ReplayGainMode.OFF -> return 0f
            }
            return (tagGain ?: settings.replayGainFallbackDb) + settings.replayGainPreampDb
        }
    }
}

/**
 * Applies to each song its own gain from its first sample. The samples come here some time before they are heard, so what
 * tells which song they are of is the player, through [trackId], and not the song that is shown.
 */
@OptIn(UnstableApi::class)
class ReplayGainAudioProcessor(private val gainDbOf: (trackId: Long?) -> Float) : BaseAudioProcessor() {

    /** The song of the samples that come next. */
    @Volatile
    var trackId: Long? = null
        set(value) {
            field = value
            startsAnew = true
        }

    /** The next samples have their gain at once, instead of going to it little by little. */
    @Volatile
    private var startsAnew = true
    private var gain = 1f

    override fun onFlush() {
        startsAnew = true
    }

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        return when (inputAudioFormat.encoding) {
            C.ENCODING_PCM_16BIT, C.ENCODING_PCM_FLOAT -> inputAudioFormat
            else -> AudioProcessor.AudioFormat.NOT_SET
        }
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining == 0) return
        val db = gainDbOf(trackId)
        val target = if (abs(db) < 0.05f) 1f else ReplayGainMath.dbToLinear(db)
        if (startsAnew) {
            startsAnew = false
            gain = target
        }

        val outputBuffer = replaceOutputBuffer(remaining)

        if (gain == 1f && target == 1f) {
            outputBuffer.put(inputBuffer)
            outputBuffer.flip()
            return
        }

        // Changed in the middle of a song, in the settings: a jump would be heard
        val step = 1f / (GLIDE_SECONDS * inputAudioFormat.sampleRate * inputAudioFormat.channelCount)
        fun nextGain(): Float {
            if (gain != target) gain = if (abs(target - gain) <= step) target else if (target > gain) gain + step else gain - step
            return gain
        }

        when (inputAudioFormat.encoding) {
            C.ENCODING_PCM_16BIT -> {
                while (inputBuffer.remaining() >= 2) {
                    val sample = inputBuffer.short.toFloat() / 32768f
                    val scaled = ReplayGainMath.softLimit(sample * nextGain())
                    val out = (scaled * 32767f).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                    outputBuffer.putShort(out.toShort())
                }
            }
            C.ENCODING_PCM_FLOAT -> {
                while (inputBuffer.remaining() >= 4) {
                    val sample = inputBuffer.float
                    outputBuffer.putFloat(ReplayGainMath.softLimit(sample * nextGain()))
                }
            }
            else -> outputBuffer.put(inputBuffer)
        }

        outputBuffer.flip()
    }

    private companion object {
        /** From silence to the usual volume. */
        const val GLIDE_SECONDS = 0.5f
    }
}

/** Tells [gain] which song the samples are of, also when the next one follows without a pause. */
@OptIn(UnstableApi::class)
class SongAudioRenderer(
    context: Context,
    selector: MediaCodecSelector,
    enableDecoderFallback: Boolean,
    handler: Handler,
    listener: AudioRendererEventListener,
    sink: AudioSink,
    private val gain: ReplayGainAudioProcessor
) : MediaCodecAudioRenderer(context, selector, enableDecoderFallback, handler, listener, sink) {
    /** The songs that are being decoded, by where each one begins for the player. */
    private val songs = LinkedHashMap<Long, Long?>()

    override fun onStreamChanged(formats: Array<Format>, startPositionUs: Long, offsetUs: Long, mediaPeriodId: MediaSource.MediaPeriodId) {
        songs.remove(offsetUs)
        songs[offsetUs] = songOf(mediaPeriodId)
        if (songs.size > MAX_SONGS) songs.remove(songs.keys.first())
        super.onStreamChanged(formats, startPositionUs, offsetUs, mediaPeriodId)
    }

    /** From here on the samples are of the next song. */
    override fun onOutputStreamOffsetUsChanged(outputStreamOffsetUs: Long) {
        super.onOutputStreamOffsetUsChanged(outputStreamOffsetUs)
        gain.trackId = songs[outputStreamOffsetUs]
    }

    private fun songOf(period: MediaSource.MediaPeriodId): Long? {
        val timeline = timeline
        if (timeline.getIndexOfPeriod(period.periodUid) == C.INDEX_UNSET) return null
        val window = timeline.getPeriodByUid(period.periodUid, Timeline.Period()).windowIndex
        return AutoMediaTree.extractTrackId(timeline.getWindow(window, Timeline.Window()).mediaItem.mediaId)
    }

    private companion object {
        const val MAX_SONGS = 8
    }
}

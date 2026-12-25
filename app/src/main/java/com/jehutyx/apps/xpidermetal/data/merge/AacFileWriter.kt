package com.jehutyx.apps.xpidermetal.data.merge

import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import com.jehutyx.apps.xpidermetal.player.ReplayGainMath
import java.io.Closeable
import java.io.File
import java.io.IOException
import java.nio.ByteOrder

/** Writes stereo sound in an M4A file. It blocks. */
class AacFileWriter(file: File, private val sampleRate: Int) : Closeable {
    private val codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
    private val muxer = MediaMuxer(file.path, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
    private val info = MediaCodec.BufferInfo()
    private var track = -1
    private var writtenFrames = 0L
    private var isFinished = false

    init {
        try {
            val format = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, sampleRate, 2).apply {
                setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
                setInteger(MediaFormat.KEY_BIT_RATE, BIT_RATE)
                setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 64 * 1024)
            }
            codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            codec.start()
        } catch (e: RuntimeException) {
            codec.release()
            muxer.release()
            throw IOException(e)
        }
    }

    fun write(samples: FloatArray, count: Int) {
        var done = 0
        while (done < count) {
            val index = codec.dequeueInputBuffer(WAIT_US)
            if (index >= 0) {
                val buffer = codec.getInputBuffer(index)!!.order(ByteOrder.nativeOrder())
                // Whole frames, of four bytes
                val size = minOf(count - done, buffer.capacity() / 4 * 2)
                repeat(size) {
                    // Two loud songs together can go over the limit
                    val sample = ReplayGainMath.softLimit(samples[done++])
                    buffer.putShort((sample * 32_767f).toInt().coerceIn(-32_768, 32_767).toShort())
                }
                codec.queueInputBuffer(index, 0, size * 2, timeUs(), 0)
                writtenFrames += size / 2
            }
            drain(waitUs = 0L)
        }
    }

    fun finish() {
        while (true) {
            val index = codec.dequeueInputBuffer(WAIT_US)
            if (index >= 0) {
                codec.queueInputBuffer(index, 0, 0, timeUs(), MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                break
            }
            drain(waitUs = 0L)
        }
        var turns = 0
        while (!drain(WAIT_US)) if (++turns > MAX_TURNS) throw IOException("The encoder does not finish")
        if (track < 0) throw IOException("Nothing was written")
        muxer.stop()
        isFinished = true
    }

    /** True at the end of the stream. */
    private fun drain(waitUs: Long): Boolean {
        while (true) {
            val index = codec.dequeueOutputBuffer(info, waitUs)
            if (index == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                track = muxer.addTrack(codec.outputFormat)
                muxer.start()
            } else if (index >= 0) {
                val isConfig = info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0
                if (info.size > 0 && !isConfig) muxer.writeSampleData(track, codec.getOutputBuffer(index)!!, info)
                codec.releaseOutputBuffer(index, false)
                if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) return true
            } else {
                return false
            }
        }
    }

    private fun timeUs() = writtenFrames * 1_000_000L / sampleRate

    override fun close() {
        runCatching { codec.stop() }
        codec.release()
        // One that was not finished can't be closed well, and it is thrown away
        runCatching { if (!isFinished && track >= 0) muxer.stop() }
        muxer.release()
    }

    private companion object {
        const val BIT_RATE = 256_000
        const val WAIT_US = 10_000L
        const val MAX_TURNS = 1_000
    }
}

package com.jehutyx.apps.xpidermetal.data.youtube

import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import java.io.File
import java.io.IOException
import java.nio.ByteBuffer

/** Puts the picture and the sound of a video in one file, as they are: nothing is encoded again. */
internal object MediaJoiner {
    private const val MIN_BUFFER = 4 * 1024 * 1024

    private class Source(val extractor: MediaExtractor, val format: MediaFormat, var target: Int = -1)

    /**
     * Also for the sound alone: YouTube sends it in pieces, and the readers of tags want a file with an index.
     * Stops between two samples when [isActive] says so.
     */
    @Throws(IOException::class)
    fun join(files: List<File>, kind: YouTubeKind, target: File, isActive: () -> Boolean) {
        val sources = mutableListOf<Source>()
        try {
            if (kind == YouTubeKind.VIDEO) sources += open(files, "video/") ?: throw IOException("No picture")
            sources += open(files, "audio/") ?: throw IOException("No sound")
            write(sources, target, isActive)
        } catch (e: IllegalStateException) {
            throw IOException(e)
        } catch (e: IllegalArgumentException) {
            throw IOException(e)
        } finally {
            sources.forEach { it.extractor.release() }
        }
    }

    private fun open(files: List<File>, type: String): Source? = files.firstNotNullOfOrNull { file ->
        val extractor = MediaExtractor()
        extractor.setDataSource(file.path)
        val index = (0 until extractor.trackCount).firstOrNull {
            extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith(type) == true
        }
        if (index == null) {
            extractor.release()
            null
        } else {
            extractor.selectTrack(index)
            Source(extractor, extractor.getTrackFormat(index))
        }
    }

    private fun write(sources: List<Source>, target: File, isActive: () -> Boolean) {
        val muxer = MediaMuxer(target.path, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        try {
            sources.forEach { it.target = muxer.addTrack(it.format) }
            val size = sources.maxOf {
                if (it.format.containsKey(MediaFormat.KEY_MAX_INPUT_SIZE)) it.format.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE) else 0
            }
            val buffer = ByteBuffer.allocateDirect(maxOf(size, MIN_BUFFER))
            val info = MediaCodec.BufferInfo()
            muxer.start()
            // In the order they are played, so that a player doesn't have to jump around the file
            while (isActive()) {
                val next = sources.filter { it.extractor.sampleTime >= 0 }.minByOrNull { it.extractor.sampleTime } ?: break
                val count = next.extractor.readSampleData(buffer, 0)
                if (count < 0) break
                val isKey = next.extractor.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC != 0
                info.set(0, count, next.extractor.sampleTime, if (isKey) MediaCodec.BUFFER_FLAG_KEY_FRAME else 0)
                muxer.writeSampleData(next.target, buffer, info)
                next.extractor.advance()
            }
            muxer.stop()
        } finally {
            muxer.release()
        }
    }
}

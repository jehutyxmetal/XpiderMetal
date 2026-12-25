package com.jehutyx.apps.xpidermetal.core.audio

import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Cuts a song in short pieces, since some models tell what is sung but not when. */
object VoicePieces {
    /** Under this, of the loudest moment, nobody sings. */
    private const val QUIET = 0.08f

    /**
     * Frames of [voice], which goes from 0 to 1. Each piece has between [shortest] and [longest] frames and ends where
     * there is least voice. Those without voice are left out.
     */
    fun cut(voice: FloatArray, shortest: Int, longest: Int): List<IntRange> {
        val pieces = mutableListOf<IntRange>()
        var from = 0
        while (from < voice.size) {
            val to = if (voice.size - from <= longest) voice.size else {
                (from + shortest..from + longest).minBy { voice[it - 1] + voice[it] }
            }
            // Only where there is voice, so that the words are not spread over the silence
            val first = (from until to).firstOrNull { voice[it] > QUIET }
            val last = (from until to).lastOrNull { voice[it] > QUIET }
            if (first != null && last != null) pieces += first..last
            from = to
        }
        return pieces
    }

    /** Mono, of 16 bits. */
    fun wav(samples: FloatArray, from: Int, to: Int, sampleRate: Int): ByteArray {
        val size = (to - from) * 2
        val buffer = ByteBuffer.allocate(44 + size).order(ByteOrder.LITTLE_ENDIAN)
        buffer.put("RIFF".toByteArray()).putInt(36 + size).put("WAVEfmt ".toByteArray())
        buffer.putInt(16).putShort(1).putShort(1).putInt(sampleRate).putInt(sampleRate * 2).putShort(2).putShort(16)
        buffer.put("data".toByteArray()).putInt(size)
        for (index in from until to) buffer.putShort((samples[index].coerceIn(-1f, 1f) * 32_767f).toInt().toShort())
        return buffer.array()
    }
}

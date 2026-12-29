package com.jehutyx.apps.xpidermetal.core.game

import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream

/** The hits of a song as they are kept in a file. */
class SongHits(val durationMs: Long, val hits: List<SoundHit>) {

    fun write(output: OutputStream) = DataOutputStream(output.buffered()).run {
        writeInt(VERSION)
        writeLong(durationMs)
        writeInt(hits.size)
        for (hit in hits) {
            writeInt(hit.timeMs)
            writeFloat(hit.strength)
            writeFloat(hit.height)
            writeInt(hit.sustainMs)
        }
        flush()
    }

    companion object {
        /** Raise it when [HitFinder] finds other hits: the old ones are measured again. */
        private const val VERSION = 3

        /** Null if it is damaged or of another version. */
        fun read(input: InputStream): SongHits? = try {
            DataInputStream(input.buffered()).run {
                if (readInt() != VERSION) return null
                val durationMs = readLong()
                val count = readInt()
                if (count < 0) return null
                val hits = ArrayList<SoundHit>()
                repeat(count) { hits += SoundHit(readInt(), readFloat(), readFloat(), readInt()) }
                SongHits(durationMs, hits)
            }
        } catch (_: IOException) {
            null
        }
    }
}

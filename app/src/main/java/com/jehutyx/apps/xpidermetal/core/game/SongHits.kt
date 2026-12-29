package com.jehutyx.apps.xpidermetal.core.game

import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream

/** The hits of a song as they are kept in a file. */
class SongHits(
    val durationMs: Long,
    val parts: Map<GameInstrument, List<SoundHit>>,
    val lead: List<SoundHit> = emptyList(),
    val solos: Map<GameInstrument, List<GameSolo>> = emptyMap()
) {
    constructor(durationMs: Long, found: FoundHits) : this(durationMs, found.parts, found.lead, found.solos)

    fun write(output: OutputStream) = DataOutputStream(output.buffered()).run {
        writeInt(VERSION)
        writeLong(durationMs)
        for (instrument in GameInstrument.entries) write(parts[instrument].orEmpty())
        write(lead)
        for (instrument in GameInstrument.entries) {
            val some = solos[instrument].orEmpty()
            writeInt(some.size)
            for (solo in some) {
                writeInt(solo.startMs)
                writeInt(solo.endMs)
            }
        }
        flush()
    }

    private fun DataOutputStream.write(hits: List<SoundHit>) {
        writeInt(hits.size)
        for (hit in hits) {
            writeInt(hit.timeMs)
            writeFloat(hit.strength)
            writeFloat(hit.height)
            writeInt(hit.sustainMs)
        }
    }

    companion object {
        /** Raise it when [HitFinder] finds other hits, or [GameInstrument] changes: the old ones are measured again. */
        private const val VERSION = 2

        /** Null if it is damaged or of another version. */
        fun read(input: InputStream): SongHits? = try {
            DataInputStream(input.buffered()).run {
                if (readInt() != VERSION) return null
                val durationMs = readLong()
                val parts = GameInstrument.entries.associateWith { readHits() }
                val lead = readHits()
                val solos = GameInstrument.entries.associateWith { some { GameSolo(readInt(), readInt()) } }
                SongHits(durationMs, parts, lead, solos)
            }
        } catch (_: IOException) {
            null
        }

        private fun DataInputStream.readHits() = some { SoundHit(readInt(), readFloat(), readFloat(), readInt()) }

        private inline fun <T> DataInputStream.some(read: () -> T): List<T> {
            val count = readInt()
            if (count < 0) throw IOException("Damaged")
            val all = ArrayList<T>()
            repeat(count) { all += read() }
            return all
        }
    }
}

package com.jehutyx.apps.xpidermetal.core.game

import com.jehutyx.apps.xpidermetal.core.model.LrcLine
import com.jehutyx.apps.xpidermetal.core.util.LyricsCue
import com.jehutyx.apps.xpidermetal.core.util.LyricsCues

/** Which sounds of the song are the notes. All but the first one are a guess: a song has its instruments mixed. */
enum class GameInstrument {
    ALL, GUITAR, BASS, DRUMS, VOICE,

    /** What sounds over them, such as keyboards. */
    OTHERS;

    /** The name that a level has in the records. The one of the whole song has nothing else, as before there were instruments. */
    fun recordOf(level: GameLevel): String = if (this == ALL) level.name else "${level.name}/$name"

    companion object {
        /** Null for something that this version doesn't know. */
        fun ofRecord(name: String): Pair<GameLevel, GameInstrument>? {
            val level = GameLevel.entries.find { it.name == name.substringBefore('/') } ?: return null
            val instrument = if ('/' in name) GameInstrument.entries.find { it.name == name.substringAfter('/') } ?: return null else ALL
            return level to instrument
        }
    }
}

/** A part of the song in which one instrument stands out. */
data class GameSolo(val startMs: Int, val endMs: Int) {
    operator fun contains(timeMs: Float): Boolean = timeMs >= startMs && timeMs < endMs
    operator fun contains(timeMs: Int): Boolean = timeMs in startMs until endMs
}

/** What is played of a song with one instrument. */
class GamePart(val hits: List<SoundHit>, val solos: List<GameSolo> = emptyList()) {
    companion object {
        /** A mark without anything after it says nothing of when the solo ends. */
        private const val MAX_SOLO_MS = 60_000
        private const val MIN_SOLO_MS = 3_000

        /** How much of a solo can be sung: more than this, and it was the voice that stood out. */
        private const val MAX_SUNG = 0.3f

        /** @param lyrics those that are synced, which know when somebody sings and often where the solos are. Empty if there are none */
        fun of(song: SongHits, instrument: GameInstrument, lyrics: List<LrcLine> = emptyList()): GamePart {
            val hits = song.parts[instrument].orEmpty()
            val sung = { timeMs: Int -> LyricsCues.at(lyrics, lyrics.indexOfLast { it.timestampMs <= timeMs }, timeMs.toLong()) == LyricsCue.VOICE }
            if (instrument == GameInstrument.VOICE) return GamePart(if (lyrics.isEmpty()) hits else hits.filter { sung(it.timeMs) })
            var solos = song.solos[instrument].orEmpty()
            if (lyrics.isNotEmpty()) {
                solos = solos.filter { solo ->
                    val moments = (solo.startMs until solo.endMs step 500).toList()
                    moments.count(sung) <= moments.size * MAX_SUNG
                }
            }
            if (instrument != GameInstrument.GUITAR) return GamePart(hits, solos)
            solos = marked(lyrics, song.durationMs).ifEmpty { solos }
            // The guitar of a solo is in the middle, and not at the sides as the others
            return GamePart((hits.filter { hit -> solos.none { hit.timeMs in it } } + song.lead.filter { hit -> solos.any { hit.timeMs in it } }).sortedBy { it.timeMs }, solos)
        }

        private fun marked(lyrics: List<LrcLine>, durationMs: Long): List<GameSolo> = lyrics.mapIndexedNotNull { index, line ->
            if (LyricsCues.of(line.text) != LyricsCue.GUITAR_SOLO) return@mapIndexedNotNull null
            val start = line.timestampMs.toInt()
            val end = minOf((lyrics.getOrNull(index + 1)?.timestampMs ?: durationMs).toInt(), start + MAX_SOLO_MS)
            GameSolo(start, end).takeIf { end - start >= MIN_SOLO_MS }
        }
    }
}

package com.jehutyx.apps.xpidermetal.core.game

import java.util.TreeSet
import kotlin.math.ceil

/** How hard a song is to play. */
enum class GameLevel(
    val lanes: Int,
    /** The closest that two notes can be. */
    internal val minGapMs: Int,
    internal val maxNotesPerSecond: Float,
    /** How many of the notes are chords, at most. */
    internal val chords: Float
) {
    EASY(lanes = 3, minGapMs = 420, maxNotesPerSecond = 1.5f, chords = 0.05f),
    NORMAL(lanes = 4, minGapMs = 240, maxNotesPerSecond = 2.75f, chords = 0.1f),
    HARD(lanes = 5, minGapMs = 140, maxNotesPerSecond = 4.5f, chords = 0.15f)
}

/** @property lengthMs 0 if it is only tapped, or for how long it is held. Both notes of a chord have the same time. */
data class GameNote(val timeMs: Int, val lane: Int, val lengthMs: Int = 0) {
    val isLong: Boolean get() = lengthMs > 0
    val endMs: Int get() = timeMs + lengthMs
}

/** Turns the hits of a song into notes. The same song always has the same ones. */
object NoteChart {
    private const val PIECE_MS = 4_000
    private const val AROUND = 16
    private const val MAX_REPEATS = 3
    private const val MIN_LONG_MS = 450

    /** To have time to touch the last one. */
    private const val LAST_TOUCH_MS = 200

    /** To lift the finger before the next note. */
    private const val REST_MS = 130

    /** Two fingers need more time to get to their place. */
    private const val CHORD_GAP_MS = 300

    fun of(hits: List<SoundHit>, level: GameLevel): List<GameNote> {
        val chosen = choose(hits, level)
        val lanes = lanes(chosen, level)
        val chords = chords(chosen, level)
        return chosen.flatMapIndexed { index, hit ->
            val room = chosen.getOrNull(index + 1)?.let { it.timeMs - hit.timeMs - REST_MS } ?: Int.MAX_VALUE
            val length = minOf(hit.sustainMs, room).takeIf { it >= MIN_LONG_MS } ?: 0
            val lane = lanes[index]
            val both = if (index in chords) listOf(lane, (lane + level.lanes / 2) % level.lanes).sorted() else listOf(lane)
            both.map { GameNote(hit.timeMs, it, length) }
        }
    }

    /** Only the ones from [fromMs] to [toMs]. A long one ends with that part. */
    fun part(notes: List<GameNote>, fromMs: Int, toMs: Int): List<GameNote> {
        val last = toMs - LAST_TOUCH_MS
        return notes.filter { it.timeMs in fromMs..last }.map { note ->
            if (note.endMs <= last) note else note.copy(lengthMs = (last - note.timeMs).takeIf { it >= MIN_LONG_MS } ?: 0)
        }
    }

    /** The strongest of each piece of the song, so that the quiet parts have notes too. */
    private fun choose(hits: List<SoundHit>, level: GameLevel): List<SoundHit> {
        val most = ceil(level.maxNotesPerSecond * PIECE_MS / 1000f).toInt()
        val times = TreeSet<Int>()
        val counts = HashMap<Int, Int>()
        return hits.sortedWith(compareByDescending<SoundHit> { it.strength }.thenBy { it.timeMs }).filter { hit ->
            val piece = hit.timeMs / PIECE_MS
            val before = times.floor(hit.timeMs)
            val after = times.ceiling(hit.timeMs)
            val fits = (before == null || hit.timeMs - before >= level.minGapMs) &&
                (after == null || after - hit.timeMs >= level.minGapMs) && (counts[piece] ?: 0) < most
            if (fits) {
                times += hit.timeMs
                counts[piece] = (counts[piece] ?: 0) + 1
            }
            fits
        }.sortedBy { it.timeMs }
    }

    /** From the lowest sounds, on the left, to the highest ones, compared with those that are near. */
    private fun lanes(hits: List<SoundHit>, level: GameLevel): IntArray {
        val lanes = IntArray(hits.size)
        var repeats = 0
        for (index in hits.indices) {
            val near = hits.subList(maxOf(0, index - AROUND), minOf(hits.size, index + AROUND + 1))
            val height = hits[index].height
            // In the middle of those that sound the same
            val place = (near.count { it.height < height } + near.count { it.height == height } / 2f) / near.size
            var lane = (place * level.lanes).toInt().coerceIn(0, level.lanes - 1)
            if (index > 0 && lane == lanes[index - 1]) {
                if (++repeats >= MAX_REPEATS) {
                    lane = if (lane + 1 < level.lanes) lane + 1 else lane - 1
                    repeats = 0
                }
            } else {
                repeats = 0
            }
            lanes[index] = lane
        }
        return lanes
    }

    /** The places of the strongest ones that have time around them. */
    private fun chords(hits: List<SoundHit>, level: GameLevel): Set<Int> = hits.indices
        .filter { index ->
            (index == 0 || hits[index].timeMs - hits[index - 1].timeMs >= CHORD_GAP_MS) &&
                (index == hits.lastIndex || hits[index + 1].timeMs - hits[index].timeMs >= CHORD_GAP_MS)
        }
        .sortedWith(compareByDescending<Int> { hits[it].strength }.thenBy { it })
        .take((hits.size * level.chords).toInt())
        .toSet()
}

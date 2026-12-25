package com.jehutyx.apps.xpidermetal.core.audio

import kotlin.math.abs

/** Which part of each song goes into the joined one, and how loud. */
object JoinPlan {
    /** What the user cut. Null where the app decides. */
    data class Cut(val startMs: Long? = null, val endMs: Long? = null) {
        val isAutomatic: Boolean get() = startMs == null && endMs == null
    }

    data class Song(val durationMs: Long, val features: SongFeatures?, val cut: Cut, /** RMS. Null if it is not known. */ val loudness: Float?)

    data class Section(val startMs: Long, val endMs: Long, val gain: Float) {
        val lengthMs: Long get() = endMs - startMs
    }

    /** Less than this is not a song. */
    const val SHORTEST_MS = 1_000L

    /** About 6 dB: a calm song has to stay calmer than the others. */
    private const val LOWEST_GAIN = 0.5f

    /** With more difference than this the beats part before the mix ends. */
    private const val SAME_TEMPO = 0.012f

    /** Without a cut, the silence around the song is left out. */
    fun range(song: Song): LongRange {
        val duration = song.durationMs.coerceAtLeast(SHORTEST_MS)
        val start = (song.cut.startMs ?: song.features?.audibleStartMs ?: 0L).coerceIn(0L, duration - SHORTEST_MS)
        val end = (song.cut.endMs ?: song.features?.audibleEndMs ?: duration).coerceIn(start + SHORTEST_MS, duration)
        return start..end
    }

    /** With [evensVolume] the louder songs go down to the quietest one, since going up would distort. */
    fun of(songs: List<Song>, fadeMs: Long, evensVolume: Boolean): List<Section> {
        val quietest = songs.mapNotNull { it.loudness }.filter { it > 0f }.minOrNull()
        val ranges = songs.map(::range)
        return songs.mapIndexed { index, song ->
            val start = ranges[index].first
            var end = ranges[index].last
            val next = songs.getOrNull(index + 1)
            if (next != null && fadeMs > 0 && song.cut.endMs == null && next.cut.startMs == null) {
                val early = earlierForTheBeat(song.features?.outro, next.features?.intro, end - fadeMs, ranges[index + 1].first)
                if (end - early - start >= SHORTEST_MS) end -= early
            }
            val gain = if (evensVolume && quietest != null && song.loudness != null && song.loudness > 0f) {
                (quietest / song.loudness).coerceIn(LOWEST_GAIN, 1f)
            } else {
                1f
            }
            Section(start, end, gain)
        }
    }

    /** How much sooner the mix has to begin for the beats of both songs to sound together. Less than one beat. */
    private fun earlierForTheBeat(ending: BeatGrid?, starting: BeatGrid?, outMs: Long, inMs: Long): Long {
        val match = TempoMatch.of(ending, starting) ?: return 0L
        if (abs(match.speed - 1f) > SAME_TEMPO) return 0L
        val period = match.periodMs
        return ((outMs - ending!!.beatMs) - (inMs - starting!!.beatMs)).mod(period).toLong()
    }
}

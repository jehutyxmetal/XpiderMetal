package com.jehutyx.apps.xpidermetal

import com.jehutyx.apps.xpidermetal.core.audio.BeatGrid
import com.jehutyx.apps.xpidermetal.core.audio.JoinPlan
import com.jehutyx.apps.xpidermetal.core.audio.JoinPlan.Cut
import com.jehutyx.apps.xpidermetal.core.audio.SongFeatures
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class JoinPlanTest {
    private fun song(cut: Cut = Cut(), loudness: Float? = null, intro: BeatGrid? = null, outro: BeatGrid? = null) =
        JoinPlan.Song(200_000L, SongFeatures(120f, 0.5f, 0.5f, 400L, 197_000L, intro, outro), cut, loudness)

    @Test
    fun leavesOutTheSilenceUnlessTheUserCutsIt() {
        assertEquals(400L..197_000L, JoinPlan.range(song()))
        assertEquals(30_000L..197_000L, JoinPlan.range(song(Cut(startMs = 30_000L))))
        assertEquals(400L..90_000L, JoinPlan.range(song(Cut(endMs = 90_000L))))
        // Never less than a second, nor out of the song
        assertEquals(199_000L..200_000L, JoinPlan.range(song(Cut(startMs = 500_000L))))
        assertEquals(0L..200_000L, JoinPlan.range(JoinPlan.Song(200_000L, null, Cut(), null)))
    }

    @Test
    fun theLouderSongsGoDown() {
        val songs = listOf(song(loudness = 0.2f), song(loudness = 0.15f), song(loudness = null))
        assertEquals(listOf(0.75f, 1f, 1f), JoinPlan.of(songs, 6_000L, evensVolume = true).map { it.gain })
        assertEquals(listOf(1f, 1f, 1f), JoinPlan.of(songs, 6_000L, evensVolume = false).map { it.gain })
        // Not more than about 6 dB
        assertEquals(0.5f, JoinPlan.of(listOf(song(loudness = 0.3f), song(loudness = 0.01f)), 0L, true).first().gain, 0f)
    }

    @Test
    fun theBeatsSoundTogether() {
        val ending = BeatGrid(120f, 180_130f, 0.8f)
        val starting = BeatGrid(120f, 650f, 0.8f)
        val (first, second) = JoinPlan.of(listOf(song(outro = ending), song(intro = starting)), 6_000L, evensVolume = false)
        val untilBeat = (first.endMs - 6_000L - 180_130f).mod(500f)
        val untilNextBeat = (second.startMs - 650f).mod(500f)
        assertEquals(untilNextBeat, untilBeat, 1.5f)
        assertTrue(first.endMs in 196_500L..197_000L)
    }

    @Test
    fun theBeatDoesNotMoveACutNorDifferentTempos() {
        val ending = BeatGrid(120f, 180_130f, 0.8f)
        fun end(cut: Cut, bpm: Float, fadeMs: Long) =
            JoinPlan.of(listOf(song(cut, outro = ending), song(intro = BeatGrid(bpm, 650f, 0.8f))), fadeMs, false).first().endMs
        assertEquals(100_000L, end(Cut(endMs = 100_000L), 120f, 6_000L))
        assertEquals(197_000L, end(Cut(), 125f, 6_000L))
        assertEquals(197_000L, end(Cut(), 120f, 0L))
    }
}

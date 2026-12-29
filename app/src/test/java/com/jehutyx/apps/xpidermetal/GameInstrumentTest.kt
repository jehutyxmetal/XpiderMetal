package com.jehutyx.apps.xpidermetal

import com.jehutyx.apps.xpidermetal.core.game.GameInstrument
import com.jehutyx.apps.xpidermetal.core.game.GameLevel
import com.jehutyx.apps.xpidermetal.core.game.GamePart
import com.jehutyx.apps.xpidermetal.core.game.GameSolo
import com.jehutyx.apps.xpidermetal.core.game.HitFinder
import com.jehutyx.apps.xpidermetal.core.game.SongHits
import com.jehutyx.apps.xpidermetal.core.game.SoundHit
import com.jehutyx.apps.xpidermetal.core.model.LrcLine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

class GameInstrumentTest {
    private val rate = 44_100
    private fun tone(hz: Float, time: Float) = sin(2 * PI.toFloat() * hz * time)
    private fun song(seconds: Float, side: ((Float) -> Float)? = null, sound: (Float) -> Float) = HitFinder(rate.toFloat()).run {
        val count = (rate * seconds).toInt()
        add(FloatArray(count) { sound(it / rate.toFloat()) }, count, side?.let { s -> FloatArray(count) { s(it / rate.toFloat()) } })
        finishAll()
    }

    private fun List<SoundHit>.near(timeMs: Int) = any { abs(it.timeMs - timeMs) <= 40 }

    /** A bass note at each second, a drum in the half of each one, and a guitar a quarter after each second. */
    private val noise = Random(3)
    private fun bass(time: Float) = 0.35f * tone(70f, time) * exp(-(time % 1f) * 1.5f)
    private fun drum(time: Float) = ((time + 0.5f) % 1f).let { 0.5f * (noise.nextFloat() * 2 - 1) * exp(-it * 70f) }
    private fun guitar(time: Float) = ((time + 0.75f) % 1f).let { since -> 0.3f * (tone(660f, time) + tone(990f, time)) * exp(-since * 1.5f) }

    @Test
    fun `each instrument has its own hits`() {
        val found = song(12f, side = { guitar(it) }) { bass(it) + drum(it) }
        val seconds = 2..9
        val bass = found.parts.getValue(GameInstrument.BASS)
        val drums = found.parts.getValue(GameInstrument.DRUMS)
        val guitar = found.parts.getValue(GameInstrument.GUITAR)
        assertTrue("$bass", seconds.all { bass.near(it * 1000) } && seconds.none { bass.near(it * 1000 + 500) })
        assertTrue("$drums", seconds.all { drums.near(it * 1000 + 500) } && drums.all { it.sustainMs == 0 })
        assertTrue("$guitar", seconds.all { guitar.near(it * 1000 + 250) } && seconds.none { guitar.near(it * 1000 + 500) })
    }

    @Test
    fun `a solo is where the drums stand out`() {
        val found = song(60f) { time ->
            val isSolo = time in 30f..42f
            val beat = if (isSolo) 0.12f else 0.5f
            val drum = 0.5f * (noise.nextFloat() * 2 - 1) * exp(-(time % beat) * 60f)
            if (isSolo) drum else drum + 0.3f * (tone(440f, time) + tone(880f, time) + tone(1_760f, time))
        }
        val solos = found.solos.getValue(GameInstrument.DRUMS)
        assertEquals("$solos", 1, solos.size)
        assertTrue("$solos", abs(solos.single().startMs - 30_000) < 2_500 && abs(solos.single().endMs - 42_000) < 2_500)
        // And a song that is always the same has none
        assertTrue(song(40f) { bass(it) + drum(it) }.solos.values.all { it.isEmpty() })
    }

    private val hits = List(60) { SoundHit(it * 1000, 0.5f, 0.5f, 0) }
    private val lead = List(120) { SoundHit(it * 500 + 100, 0.5f, 0.5f, 0) }

    @Test
    fun `the lyrics know where the solos and the voice are`() {
        val lyrics = listOf(LrcLine(5_000, "One line here"), LrcLine(10_000, "Another line"), LrcLine(20_000, "[Solo: King]"), LrcLine(35_000, "Back again"), LrcLine(40_000, "♪"))
        val song = SongHits(60_000L, GameInstrument.entries.associateWith { hits }, lead, mapOf(GameInstrument.GUITAR to listOf(GameSolo(5_000, 14_000))))
        val guitar = GamePart.of(song, GameInstrument.GUITAR, lyrics)
        assertEquals(listOf(GameSolo(20_000, 35_000)), guitar.solos)
        assertEquals(30, guitar.hits.count { it.timeMs in guitar.solos.single() })
        assertEquals(guitar.hits.sortedBy { it.timeMs }, guitar.hits)
        val voice = GamePart.of(song, GameInstrument.VOICE, lyrics).hits.map { it.timeMs / 1000 }
        assertTrue("$voice", voice.containsAll((5..13).toList()) && voice.none { it < 5 || it in 20..34 || it >= 40 })
        // Without lyrics, only what was heard
        assertEquals(listOf(GameSolo(5_000, 14_000)), GamePart.of(song, GameInstrument.GUITAR).solos)
        assertEquals(hits, GamePart.of(song, GameInstrument.VOICE).hits)
        // What was heard was the voice
        assertTrue(GamePart.of(song, GameInstrument.GUITAR, lyrics.take(2)).solos.isEmpty())
    }

    @Test
    fun `records of before are those of the whole song`() {
        for (level in GameLevel.entries) for (instrument in GameInstrument.entries) assertEquals(level to instrument, GameInstrument.ofRecord(instrument.recordOf(level)))
        assertEquals("HARD", GameInstrument.ALL.recordOf(GameLevel.HARD))
        assertNull(GameInstrument.ofRecord("HARD/TRIANGLE"))
        assertNull(GameInstrument.ofRecord("OTHER"))
    }
}

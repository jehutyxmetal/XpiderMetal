package com.jehutyx.apps.xpidermetal

import com.jehutyx.apps.xpidermetal.core.game.GameInstrument
import com.jehutyx.apps.xpidermetal.core.game.GameLevel
import com.jehutyx.apps.xpidermetal.core.game.GameSolo
import com.jehutyx.apps.xpidermetal.core.game.HitFinder
import com.jehutyx.apps.xpidermetal.core.game.NoteChart
import com.jehutyx.apps.xpidermetal.core.game.SongHits
import com.jehutyx.apps.xpidermetal.core.game.SoundHit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

class NoteChartTest {
    private val rate = 44_100

    private fun hitsIn(seconds: Float, sound: (Float) -> Float): List<SoundHit> {
        val samples = FloatArray((rate * seconds).toInt()) { sound(it / rate.toFloat()) }
        val finder = HitFinder(rate.toFloat())
        // In uneven pieces, as they come from a file
        var from = 0
        while (from < samples.size) {
            val count = minOf(1_151, samples.size - from)
            finder.add(samples.copyOfRange(from, from + count), count)
            from += count
        }
        return finder.finish()
    }

    private fun tone(hz: Float, time: Float) = sin(2 * PI.toFloat() * hz * time)

    @Test
    fun findsEachHitWhereItSounds() {
        val noise = Random(1)
        // Two notes a second, some low and others high, over noise
        val hits = hitsIn(20f) { time ->
            val since = (time - 0.3f).mod(0.5f)
            val isHigh = ((time - 0.3f) / 0.5f).toInt() % 2 == 1
            val note = if (time < 0.3f) 0f else 0.5f * exp(-since * 12f) * tone(if (isHigh) 2_000f else 110f, since)
            note + 0.004f * (noise.nextFloat() - 0.5f)
        }
        val offs = (0 until 39).map { note ->
            val at = 300 + note * 500
            hits.minBy { abs(it.timeMs - at) }.timeMs - at
        }
        assertTrue("$offs", offs.all { abs(it) <= 10 })
        assertTrue("${hits.size}", hits.size in 39..41)
        fun heights(remainder: Int) = (0 until 39).filter { it % 2 == remainder }
            .map { note -> hits.minBy { abs(it.timeMs - 300 - note * 500) }.height }
        assertTrue(heights(0).max() < heights(1).min())
    }

    @Test
    fun silenceAndASteadySoundHaveNoHits() {
        assertTrue(hitsIn(5f) { 0f }.isEmpty())
        // Only where it begins
        assertTrue(hitsIn(5f) { 0.3f * tone(440f, it) }.all { it.timeMs < 100 })
    }

    @Test
    fun knowsWhatGoesOnSounding() {
        // One second of sound and one of silence, and then only a moment of sound
        val long = hitsIn(4f) { if (it % 2f in 0.5f..1.5f) 0.4f * tone(330f, it) else 0f }
        assertTrue("$long", long.first().sustainMs in 900..1_100)
        val short = hitsIn(4f) { if (it % 2f in 0.5f..0.6f) 0.4f * tone(330f, it) else 0f }
        assertTrue("$short", short.first().sustainMs < 200)
    }

    /** Ten hits a second for two minutes. */
    private val dense = Random(7).let { random ->
        List(1_200) { SoundHit(it * 100 + random.nextInt(30), random.nextFloat() + 0.1f, random.nextFloat(), random.nextInt(900)) }
    }

    @Test
    fun eachLevelHasMoreNotesThatCanBePlayed() {
        val counts = GameLevel.entries.map { level ->
            val notes = NoteChart.of(dense, level)
            val times = notes.map { it.timeMs }.distinct()
            assertEquals(notes.sortedBy { it.timeMs }, notes)
            assertTrue(times.zipWithNext().all { (one, next) -> next - one >= level.minGapMs })
            assertEquals((0 until level.lanes).toSet(), notes.map { it.lane }.toSet())
            // Every finger is free when the next note comes
            assertTrue(notes.all { note -> times.none { it > note.timeMs && it < note.endMs + 100 } || !note.isLong })
            assertTrue(times.size / 120f <= level.maxNotesPerSecond + 0.01f)
            times.size
        }
        assertEquals(counts.sorted().distinct(), counts)
        assertEquals(NoteChart.of(dense, GameLevel.HARD), NoteChart.of(dense, GameLevel.HARD))
    }

    @Test
    fun chordsAreTwoLanesInTheStrongestHits() {
        val hits = List(100) { SoundHit(it * 500, if (it % 20 == 0) 1f else 0.3f, (it % 7) / 7f, 0) }
        for (level in GameLevel.entries) {
            val chords = NoteChart.of(hits, level).groupBy { it.timeMs }.filterValues { it.size > 1 }
            assertTrue(chords.values.all { notes -> notes.size == 2 && notes[0].lane != notes[1].lane })
            // The easy level has room for fewer chords than strong hits
            assertEquals(minOf(5, chords.size), chords.keys.count { it % 10_000 == 0 })
            assertTrue(chords.isNotEmpty())
        }
    }

    @Test
    fun theSameSoundDoesNotStayInOneLane() {
        val hits = List(40) { SoundHit(it * 500, 0.5f, 0.5f, 0) }
        for (level in GameLevel.entries) {
            val lanes = NoteChart.of(hits, level).groupBy { it.timeMs }.values.map { it.first().lane }
            assertTrue("$lanes", lanes.windowed(5).all { it.distinct().size > 1 })
        }
    }

    @Test
    fun longSoundsAreLongNotesUntilTheNextOne() {
        val hits = listOf(SoundHit(1_000, 1f, 0.2f, 3_000), SoundHit(3_000, 1f, 0.8f, 700), SoundHit(5_000, 1f, 0.8f, 100))
        assertEquals(listOf(1_870, 700, 0), NoteChart.of(hits, GameLevel.NORMAL).map { it.lengthMs })
        assertTrue(NoteChart.of(emptyList(), GameLevel.EASY).isEmpty())
    }

    @Test
    fun hitsAreKeptInAFile() {
        val bytes = ByteArrayOutputStream().also { SongHits(120_000L, mapOf(GameInstrument.ALL to dense, GameInstrument.BASS to dense.take(3)), dense.take(2), mapOf(GameInstrument.DRUMS to listOf(GameSolo(5, 9)))).write(it) }.toByteArray()
        val read = SongHits.read(bytes.inputStream())!!
        assertEquals(120_000L, read.durationMs)
        assertEquals(dense, read.parts[GameInstrument.ALL])
        assertEquals(dense.take(3), read.parts[GameInstrument.BASS])
        assertEquals(dense.take(2), read.lead)
        assertEquals(listOf(GameSolo(5, 9)), read.solos[GameInstrument.DRUMS])
        assertNull(SongHits.read(bytes.copyOf(bytes.size - 3).inputStream()))
        assertNull(SongHits.read(ByteArray(0).inputStream()))
        assertNull(SongHits.read(ByteArray(40) { 9 }.inputStream()))
    }
}

package com.jehutyx.apps.xpidermetal

import com.jehutyx.apps.xpidermetal.core.audio.BeatGrid
import com.jehutyx.apps.xpidermetal.core.audio.MixPlan
import com.jehutyx.apps.xpidermetal.core.audio.MonoSound
import com.jehutyx.apps.xpidermetal.core.audio.SongFeatures
import com.jehutyx.apps.xpidermetal.core.audio.SongJoiner
import com.jehutyx.apps.xpidermetal.core.audio.SoundMeter
import com.jehutyx.apps.xpidermetal.core.audio.StereoResampler
import com.jehutyx.apps.xpidermetal.core.audio.TempoDetector
import com.jehutyx.apps.xpidermetal.core.audio.TempoMatch
import com.jehutyx.apps.xpidermetal.core.util.MixOrder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

class MixAndMergeTest {
    private val rate = 11_025

    /** Drums over noise. */
    private fun beats(bpm: Float, firstMs: Float, seconds: Int = 20): MonoSound {
        val random = Random(1)
        val period = 60f / bpm
        return MonoSound(FloatArray(rate * seconds) { index ->
            val since = index / rate.toFloat() - firstMs / 1000f
            val inBeat = if (since < 0) 1f else since % period
            val drum = 0.7f * exp(-inBeat * 30f) * sin(2 * PI.toFloat() * 90f * inBeat)
            drum + 0.02f * (random.nextFloat() - 0.5f)
        }, rate)
    }

    @Test
    fun findsTheTempoAndWhereTheBeatsAre() {
        for (bpm in listOf(92f, 120f, 143.5f, 168f)) {
            val grid = TempoDetector.detect(beats(bpm, firstMs = 210f))
            assertNotNull(grid)
            assertEquals(bpm, grid!!.bpm, bpm * 0.005f)
            val off = (grid.beatMs - 210f).mod(grid.periodMs).let { minOf(it, grid.periodMs - it) }
            assertTrue("$bpm: $off ms", off < 25f)
            assertTrue(grid.confidence > 0.3f)
        }
        assertNull(TempoDetector.detect(MonoSound(FloatArray(rate * 20), rate)))
        assertNull(TempoDetector.detect(beats(120f, 0f, seconds = 3)))
    }

    @Test
    fun onlySimilarTemposAreMatched() {
        fun grid(bpm: Float, confidence: Float = 0.8f) = BeatGrid(bpm, 0f, confidence)
        assertEquals(1.05f, TempoMatch.of(grid(120f), grid(126f))!!.speed, 0.001f)
        // Twice as fast
        assertEquals(1f, TempoMatch.of(grid(80f), grid(160f))!!.speed, 0.001f)
        assertNull(TempoMatch.of(grid(120f), grid(140f)))
        assertNull(TempoMatch.of(grid(120f), grid(120f, confidence = 0.01f)))
        assertNull(TempoMatch.of(null, grid(120f)))
    }

    @Test
    fun knowsHowFarTheBeatsAre() {
        val match = TempoMatch(speed = 1f, periodMs = 500f)
        assertEquals(100f, match.delayMs(endingMs = 1_000f, startingMs = 600f), 0.01f)
        assertEquals(-100f, match.delayMs(endingMs = 1_100f, startingMs = 500f), 0.01f)
        assertEquals(0f, match.delayMs(endingMs = -250f, startingMs = 250f), 0.01f)
    }

    private fun features(start: Long, end: Long) = SongFeatures(120f, 0.5f, 0.5f, start, end, null, null)

    @Test
    fun theMixBeginsBeforeTheSilence() {
        fun plan(positionMs: Long, durationMs: Long = 200_000L) = MixPlan.of(
            durationMs, 180_000L, features(0, durationMs - 4_000), features(700, 180_000), 8_000L, true, positionMs, 1_500L
        )
        assertEquals(MixPlan(outMs = 188_000L, inMs = 700L, fadeMs = 8_000L), plan(100_000L))
        // What is left after jumping near the end
        assertEquals(MixPlan(outMs = 193_500L, inMs = 700L, fadeMs = 2_500L), plan(192_000L))
        assertNull(plan(194_000L))
        // Never most of a short song
        assertEquals(4_000L, plan(0L, durationMs = 12_000L)!!.fadeMs)
        assertNull(plan(0L, durationMs = -1L))
    }

    private fun join(fade: Int, vararg songs: FloatArray): FloatArray {
        val out = ArrayList<Float>()
        val joiner = SongJoiner(fade) { samples, count -> repeat(count) { out += samples[it] } }
        songs.forEach { song ->
            joiner.beginSong()
            // In uneven pieces, as they come from a file
            var from = 0
            while (from < song.size) {
                val count = minOf(998, song.size - from)
                joiner.add(song.copyOfRange(from, from + count), count)
                from += count
            }
        }
        joiner.finish()
        return out.toFloatArray()
    }

    private fun song(frames: Int, value: Float) = FloatArray(frames * 2) { value }

    @Test
    fun joinsSongsWithAndWithoutFade() {
        val joined = join(0, song(50_000, 0.1f), song(40_000, 0.2f), song(30_000, 0.3f))
        assertEquals(120_000 * 2, joined.size)
        assertEquals(0.1f, joined[99_999], 0f)
        assertEquals(0.2f, joined[100_000], 0f)

        val mixed = join(10_000, song(50_000, 0.1f), song(40_000, 0.2f), song(30_000, 0.3f))
        assertEquals(100_000 * 2, mixed.size)
        assertEquals(0.1f, mixed[79_999], 0f)
        // In the middle of the mix both are 3 dB lower
        assertEquals(0.3f * 0.7071f, mixed[90_000], 0.001f)
        assertEquals(0.2f, mixed[100_002], 0f)
        assertEquals(0.3f, mixed.last(), 0f)
    }

    @Test
    fun aSongShorterThanTheFadeDoesNotCutTheOneBefore() {
        val mixed = join(10_000, song(50_000, 0.1f), song(2_000, 0.2f), song(50_000, 0.3f))
        assertTrue(mixed.size >= 90_000 * 2)
        assertTrue(mixed.none { it.isNaN() || abs(it) > 0.6f })
        assertEquals(0.3f, mixed.last(), 0f)
    }

    @Test
    fun changesTheRateWithoutChangingTheSound() {
        val from = 44_100
        val to = 48_000
        val mono = FloatArray(from) { sin(2 * PI * 440 * it / from).toFloat() }
        val resampler = StereoResampler(from, to, channels = 1)
        val out = ArrayList<Float>()
        for (start in mono.indices step 1_000) {
            val piece = mono.copyOfRange(start, minOf(start + 1_000, mono.size))
            val converted = resampler.convert(piece, piece.size)
            repeat(resampler.size) { out += converted[it] }
        }
        assertEquals(to * 2f, out.size.toFloat(), 8f)
        assertEquals(out[2_000], out[2_001], 0f)
        val crossings = (2 until out.size step 2).count { out[it - 2] < 0 && out[it] >= 0 }
        assertEquals(440f, crossings.toFloat(), 2f)
    }

    @Test
    fun findsWhereTheSoundBeginsAndEnds() {
        val sound = MonoSound(FloatArray(rate * 10) { if (it in rate * 2 until rate * 7) 0.3f * sin(it * 0.5f) else 0f }, rate)
        assertEquals(2_000f, SoundMeter.firstAudibleMs(sound)!!.toFloat(), 25f)
        assertEquals(7_000f, SoundMeter.lastAudibleMs(sound)!!.toFloat(), 25f)
        assertNull(SoundMeter.firstAudibleMs(MonoSound(FloatArray(rate), rate)))
    }

    @Test
    fun ordersByTempo() {
        val songs = listOf<Float?>(120f, null, 170f, 124f, 62f, 150f)
        assertEquals(listOf(120f, 124f, 62f, 150f, 170f, null), MixOrder.byTempo(songs) { it })
        assertEquals(listOf<Float?>(null, null), MixOrder.byTempo(listOf<Float?>(null, null)) { it })
    }
}

package com.jehutyx.apps.xpidermetal

import com.jehutyx.apps.xpidermetal.core.game.GameLevel
import com.jehutyx.apps.xpidermetal.core.game.HitFinder
import com.jehutyx.apps.xpidermetal.core.game.NoteChart
import com.jehutyx.apps.xpidermetal.core.game.SoundHit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.round
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.tanh
import kotlin.random.Random

class HitFinderTest {
    private class Song(seconds: Float, val rate: Int = 44_100) {
        private val samples = FloatArray((seconds * rate).toInt())
        private val random = Random(1)
        private fun put(at: Float, length: Float, sound: (Float) -> Float) {
            val from = (at * rate).roundToInt()
            for (index in 0 until (length * rate).toInt()) if (from + index < samples.size) samples[from + index] += sound(index / rate.toFloat())
        }

        fun drum(at: Float, loud: Float) = put(at, 0.2f) { loud * exp(-it * 30f) * (sin(2 * PI.toFloat() * 90f * it) + 0.5f * (random.nextFloat() * 2 - 1)) }

        /** [shake] is how far it goes from its note, as a part of it. */
        fun guitar(at: Float, length: Float, hz: Float, loud: Float, shake: Float = 0f) {
            var phase = 0f
            put(at, length) {
                phase = (phase + hz * (1 + shake * min(1f, it * 4) * sin(2 * PI.toFloat() * 6f * it)) / rate) % 1f
                loud * tanh(3 * sin(2 * PI.toFloat() * phase)) * min(1f, it / 0.003f) * min(1f, (length - it) / 0.01f)
            }
        }

        fun hits(): List<SoundHit> = HitFinder(rate.toFloat()).run {
            add(FloatArray(samples.size) { tanh(samples[it]) }, samples.size)
            finish()
        }
    }

    @Test
    fun `a note that shakes is a single one`() {
        val song = Song(8f)
        for (note in 0 until 3) song.guitar(1f + note * 2f, 1.9f, 440f + 110f * note, 0.3f, shake = 0.02f)
        assertEquals(song.hits().toString(), 3, song.hits().size)
    }

    @Test
    fun `the quiet part of a song has its notes too`() {
        val song = Song(16f)
        for (note in 0 until 14) song.guitar(1f + note * 0.5f, 0.45f, if (note % 2 == 0) 330f else 440f, 0.03f)
        for (hit in 0 until 14) song.drum(8.5f + hit * 0.5f, 0.8f)
        val hits = song.hits()
        for (note in 0 until 14) assertTrue("note $note", hits.any { abs(it.timeMs - (1000 + note * 500)) <= 20 })
    }

    @Test
    fun `an old recording is as exact as the others`() {
        val song = Song(12f, rate = 22_050)
        for (hit in 0 until 20) song.drum(1f + hit * 0.5f, 0.7f)
        val hits = song.hits()
        assertEquals(20, hits.size)
        hits.forEachIndexed { index, hit -> assertTrue("$hit", abs(hit.timeMs - (1000 + index * 500)) <= 10) }
    }

    @Test
    fun `the easy level keeps to the beat`() {
        val song = Song(26f)
        val between = Random(7)
        for (beat in 0 until 48) {
            song.drum(1f + beat * 0.5f, 0.6f)
            song.drum(1f + beat * 0.5f + 0.125f * between.nextInt(1, 4), 0.45f)
        }
        val notes = NoteChart.of(song.hits(), GameLevel.EASY)
        val onBeat = notes.count { abs(it.timeMs / 500f - round(it.timeMs / 500f)) * 500 < 30 }
        assertTrue("$onBeat of ${notes.size}", notes.size > 25 && onBeat >= notes.size * 0.9f)
    }

    @Test
    fun `a higher note is higher`() {
        val song = Song(8f)
        val tune = listOf(110f, 220f, 165f, 330f, 247f, 440f)
        tune.forEachIndexed { index, hz -> song.guitar(1f + index, 0.9f, hz, 0.3f) }
        val hits = song.hits()
        assertEquals(tune.size, hits.size)
        assertEquals(tune.indices.sortedBy { tune[it] }, hits.indices.sortedBy { hits[it].height })
    }
}

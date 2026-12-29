package com.jehutyx.apps.xpidermetal

import com.jehutyx.apps.xpidermetal.core.game.GameClock
import com.jehutyx.apps.xpidermetal.core.game.GameNote
import com.jehutyx.apps.xpidermetal.core.game.GameSession
import com.jehutyx.apps.xpidermetal.core.game.GameSound
import com.jehutyx.apps.xpidermetal.core.game.NoteChart
import com.jehutyx.apps.xpidermetal.core.game.NoteState
import com.jehutyx.apps.xpidermetal.core.game.TapCalibration
import com.jehutyx.apps.xpidermetal.core.game.Touch
import com.jehutyx.apps.xpidermetal.core.util.withThousands
import com.jehutyx.apps.xpidermetal.ui.game.NeckView
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Locale
import kotlin.math.abs

class GameSessionTest {
    private fun row(count: Int) = List(count) { GameNote(1_000 + it * 500, it % 3) }

    /** Touches all the notes from [from], each [off] late. */
    private fun GameSession.playAll(from: Int = 0, to: Int = notes.size, off: Float = 0f) {
        for (note in notes.subList(from, to)) {
            advance(note.timeMs + off)
            press(note.lane, note.timeMs + off)
            release(note.lane, note.timeMs + off + 20f)
        }
    }

    @Test
    fun theNearerTheBetter() {
        val session = GameSession(row(4), 3)
        assertEquals(Touch.PERFECT, session.press(0, 1_040f))
        assertEquals(Touch.GOOD, session.press(1, 1_400f))
        assertEquals(150L, session.score)
        // Too early
        assertEquals(Touch.MISS, session.press(2, 1_800f))
        assertEquals(0, session.combo)
        assertEquals(2, session.bestCombo)
        // It is still there
        assertEquals(Touch.PERFECT, session.press(2, 2_000f))
        // The other lane, and then twice the same
        assertEquals(Touch.MISS, session.press(1, 2_500f))
        assertEquals(Touch.PERFECT, session.press(0, 2_500f))
        assertEquals(Touch.MISS, session.press(0, 2_510f))
        assertEquals(0, session.result().missed)
    }

    @Test
    fun whatGoesByIsMissedOnce() {
        val session = GameSession(row(3), 3)
        session.press(0, 1_000f)
        assertEquals(0, session.advance(1_600f))
        assertEquals(1, session.advance(1_620f))
        assertEquals(0, session.advance(1_700f))
        assertEquals(NoteState.MISSED, session.stateOf(1))
        assertEquals(0, session.combo)
        assertEquals(1, session.advance(9_000f))
        val result = session.result()
        assertEquals(2, result.missed)
        assertEquals(1f / 3, result.accuracy, 0.001f)
        assertNull(result.latenessMs)
    }

    @Test
    fun theComboMultiplies() {
        val session = GameSession(row(60), 3)
        session.playAll(to = 9)
        assertEquals(900L, session.score)
        session.playAll(from = 9, to = 10)
        assertEquals(2, session.multiplier)
        assertEquals(1_100L, session.score)
        session.playAll(from = 10)
        assertEquals(4, session.multiplier)
        assertEquals(60, session.bestCombo)
        assertEquals(1f, session.result().accuracy, 0f)
    }

    @Test
    fun longNotesCountWhileTheyAreHeld() {
        val notes = listOf(GameNote(1_000, 0, 1_000), GameNote(3_000, 1, 1_000))
        val whole = GameSession(notes, 3)
        whole.press(0, 1_000f)
        assertTrue(whole.isHeld(0))
        whole.advance(1_500f)
        assertEquals(150L, whole.score)
        // A little early is fine
        whole.release(0, 1_900f)
        assertEquals(200L, whole.score)
        assertEquals(NoteState.HIT, whole.stateOf(0))

        val short = GameSession(notes, 3)
        short.press(0, 1_000f)
        short.release(0, 1_300f)
        assertEquals(130L, short.score)
        assertEquals(NoteState.LET_GO, short.stateOf(0))
        assertEquals(1, short.combo)
        // Without lifting the finger it ends by itself
        short.press(1, 3_000f)
        short.advance(5_000f)
        assertFalse(short.isHeld(1))
        assertEquals(330L, short.score)
        assertEquals(0, short.result().missed)
    }

    @Test
    fun bothNotesOfAChordAreTouched() {
        val session = GameSession(listOf(GameNote(1_000, 0), GameNote(1_000, 2)), 3)
        assertEquals(Touch.PERFECT, session.press(2, 1_000f))
        assertEquals(Touch.PERFECT, session.press(0, 1_010f))
        assertEquals(2, session.combo)

        val half = GameSession(listOf(GameNote(1_000, 0), GameNote(1_000, 2)), 3)
        half.press(0, 1_000f)
        assertEquals(1, half.advance(1_200f))
    }

    @Test
    fun furyFillsWithNotesInARowAndDoublesThePoints() {
        val session = GameSession(row(80), 3)
        session.playAll(to = 28)
        assertFalse(session.startFury())
        session.playAll(from = 28, to = 30)
        assertTrue(session.canStartFury)
        assertEquals(4, session.multiplier)
        assertTrue(session.startFury())
        assertFalse(session.startFury())
        assertEquals(8, session.multiplier)
        // Half of it lasts six seconds, also while more notes are touched
        session.playAll(from = 30, to = 41)
        assertTrue(session.isFurious)
        session.playAll(from = 41, to = 43)
        assertFalse(session.isFurious)
        assertEquals(4, session.multiplier)
    }

    @Test
    fun knowsHowLateItIsPlayed() {
        val session = GameSession(row(30), 3)
        session.playAll(off = 35f)
        assertEquals(35, session.result().latenessMs)
    }

    @Test
    fun theClockIsSmoothAndFollowsThePlayer() {
        val clock = GameClock()
        clock.start(0f, 0L)
        // It doesn't sound yet
        assertEquals(0f, clock.update(0f, 100_000_000L), 0f)
        var before = 0f
        for (frame in 0 until 600) {
            val realMs = 10f + frame * 16.667f
            // In jumps of 23 ms
            val time = clock.update((realMs / 23f).toInt() * 23f + 1f, 100_000_000L + (realMs * 1e6f).toLong())
            assertTrue(time >= before)
            if (frame > 60) {
                assertEquals(16.667f, time - before, 2.5f)
                assertTrue("$realMs $time", abs(time - realMs) < 23f)
            }
            before = time
        }
        val now = 100_000_000L + 10_500_000_000L
        assertEquals(60_000f, clock.update(60_000f, now), 0f)
        assertEquals(59_992f, clock.timeAt(now - 8_000_000L), 0.1f)
    }

    @Test
    fun theNeckGoesAway() {
        val view = NeckView(width = 1_000f, height = 2_000f, lanes = 5)
        assertEquals(view.touchY, view.y(view.scale(0f)), 0.1f)
        // The far end is higher and narrower, and centered
        assertTrue(view.y(view.scale(1f)) < 400f)
        assertEquals(500f, view.x(2.5f, view.scale(1f)), 0.1f)
        assertTrue(view.laneWidth(view.scale(1f)) < view.laneWidth(1f) / 2)
        // The lanes are touched where they are drawn
        assertEquals(listOf(0, 1, 2, 3, 4), (0 until 5).map { NeckView.laneAt(view.x(it + 0.5f, 1f), 1_000f, 5) })
        assertEquals(4, NeckView.laneAt(1_000f, 1_000f, 5))
    }

    /** [offMs] is how far each touch is from its click. */
    private fun calibrate(offMs: (Int) -> Int) = TapCalibration().apply {
        repeat(TapCalibration.TAPS) { tap(TapCalibration.FIRST_MS + it * TapCalibration.EVERY_MS + offMs(it).toFloat()) }
        assertTrue(isComplete)
    }.delayMs()

    @Test
    fun calibratesWithTheTouchesThatFollowTheClicks() {
        assertEquals(40, calibrate { 40 })
        assertEquals(-60, calibrate { -60 })
        // Bluetooth, with uneven fingers, a bad beginning and one lost
        assertEquals(280, calibrate { if (it < 3) -100 else if (it == 9) 20 else 280 + (it % 3 - 1) * 20 }!!)
        assertNull(calibrate { it * 97 % 600 })
        assertNull(TapCalibration().delayMs())
        // Before the first click nobody can follow anything
        assertEquals(0, TapCalibration().apply { tap(500f) }.count)
    }

    @Test
    fun theClicksSoundWhereTheyAreExpected() {
        val file = TapCalibration.clicks()
        assertEquals(file.size - 8, ByteBuffer.wrap(file, 4, 4).order(ByteOrder.LITTLE_ENDIAN).int)
        val samples = ShortArray((file.size - 44) / 2).also {
            ByteBuffer.wrap(file, 44, file.size - 44).slice().order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(it)
        }
        val first = samples.indexOfFirst { abs(it.toInt()) > 1_000 }
        assertEquals(TapCalibration.FIRST_MS.toFloat(), first / 44.1f, 1f)
        val from = (TapCalibration.FIRST_MS + 300) * 441 / 10
        val second = from + samples.drop(from).indexOfFirst { abs(it.toInt()) > 1_000 }
        assertEquals((TapCalibration.FIRST_MS + TapCalibration.EVERY_MS).toFloat(), second / 44.1f, 1f)
    }

    @Test
    fun theNotesDoNotStopWhileThePlayerBegins() {
        val clock = GameClock()
        clock.start(5_000f, 0L, isFree = true)
        var before = 5_000f
        for (frame in 1..400) {
            val realMs = frame * 16.667f
            // It takes 200 ms to sound
            val time = clock.update(5_000f + (realMs - 200f).coerceAtLeast(0f), (realMs * 1e6f).toLong())
            assertTrue("$realMs", time - before in 8f..34f)
            before = time
        }
        assertEquals(5_000f + 400 * 16.667f - 200f, before, 5f)
    }

    @Test
    fun doesNotRunAwayFromAPlayerThatNeverSounds() {
        val clock = GameClock()
        clock.start(0f, 0L, isFree = true)
        assertEquals(GameClock.LONGEST_WAIT_MS, clock.update(0f, 5_000_000_000L), 0f)
    }

    @Test
    fun aPartHasOnlyItsNotes() {
        val notes = listOf(GameNote(900, 0), GameNote(1_000, 1), GameNote(3_000, 2, 5_000), GameNote(4_500, 0, 1_000), GameNote(4_900, 1), GameNote(6_000, 0))
        assertEquals(listOf(GameNote(1_000, 1), GameNote(3_000, 2, 1_800), GameNote(4_500, 0)), NoteChart.part(notes, 1_000, 5_000))
    }

    @Test
    fun theSoundsCanBeHeard() {
        GameSound.entries.forEach { sound ->
            val samples = sound.samples()
            assertTrue(sound.name, samples.maxOf { abs(it.toInt()) } in 12_000..32_000)
            // No clicks at its ends
            assertTrue(sound.name, abs(samples.first().toInt()) < 800 && abs(samples.last().toInt()) < 800)
        }
    }

    @Test
    fun thousandsHaveTheirSeparator() {
        assertEquals("1.234", 1_234L.withThousands(Locale.forLanguageTag("es-ES")))
        assertEquals("1,234,567", 1_234_567L.withThousands(Locale.US))
        assertEquals("999", 999.withThousands(Locale.US))
        assertEquals("-1,000", (-1_000L).withThousands(Locale.US))
    }
}

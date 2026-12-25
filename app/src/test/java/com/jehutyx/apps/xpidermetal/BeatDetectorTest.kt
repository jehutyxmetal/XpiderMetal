package com.jehutyx.apps.xpidermetal

import com.jehutyx.apps.xpidermetal.core.util.BeatDetector
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BeatDetectorTest {

    /** How many beats in ten seconds, with the bass that [bassAt] gives for each moment. */
    private fun beats(bassAt: (Float) -> Float): Int {
        val detector = BeatDetector()
        val frame = 1 / 60f
        return (0 until 600).count { detector.update(FloatArray(32) { _ -> bassAt(it * frame) }, frame) }
    }

    @Test
    fun silenceHasNoBeats() = assertEquals(0, beats { 0f })

    @Test
    fun followsAClearBeat() {
        // One hit a second
        val count = beats { if (it % 1f < 0.1f) 0.9f else 0.2f }
        assertTrue("$count", count in 9..11)
    }

    @Test
    fun neverFlashes() {
        // Ten hits a second
        val count = beats { if (it % 0.1f < 0.04f) 1f else 0.1f }
        assertTrue("$count", count <= 20)
    }

    @Test
    fun constantSoundStillMovesSlowly() {
        val count = beats { 0.4f }
        assertTrue("$count", count in 2..5)
    }
}

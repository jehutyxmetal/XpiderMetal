package com.jehutyx.apps.xpidermetal

import com.jehutyx.apps.xpidermetal.core.util.PlayCounter
import com.jehutyx.apps.xpidermetal.core.util.SongSkip
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SongSkipTest {
    private fun isSkip(positionMs: Long = 5_000, isHeard: Boolean = false, isPlaying: Boolean = true, isNext: Boolean = true) =
        SongSkip.isSkip(positionMs, isHeard, isPlaying, isNext)

    @Test
    fun onlyTheFirstThirtySecondsCount() {
        assertTrue(isSkip(positionMs = 0))
        assertTrue(isSkip(positionMs = 30_000))
        assertFalse(isSkip(positionMs = 30_001))
    }

    @Test
    fun goingOnIsNotAlwaysASkip() {
        assertFalse(isSkip(isHeard = true))
        assertFalse(isSkip(isPlaying = false))
        assertFalse(isSkip(isNext = false))
    }

    @Test
    fun theCounterRemembersThatTheSongWasHeard() {
        val counter = PlayCounter(PlayCounter.ENOUGH_MS)
        counter.listen(29_000, 200_000)
        assertFalse(counter.isCounted)
        counter.listen(1_000, 200_000)
        assertEquals(true, counter.isCounted)
        counter.reset()
        assertFalse(counter.isCounted)
    }
}

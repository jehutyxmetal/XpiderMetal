package com.jehutyx.apps.xpidermetal

import com.jehutyx.apps.xpidermetal.player.SleepVolume
import com.jehutyx.apps.xpidermetal.player.TrackGains
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class VolumeTest {
    @Test
    fun theVolumeFromBeforeSleepComesBackOnlyIfNobodyChangedIt() {
        assertEquals(12, SleepVolume.volumeToRestore(original = 12, lowered = 3, current = 3))
        assertNull(SleepVolume.volumeToRestore(original = 12, lowered = 3, current = 7))
        assertNull(SleepVolume.volumeToRestore(original = -1, lowered = -1, current = 7))
        assertNull(SleepVolume.volumeToRestore(original = 3, lowered = 3, current = 3))
    }

    @Test
    fun theGainOfEachSongIsKnownBeforeItPlays() {
        val gains = TrackGains()
        assertEquals(0f, gains.dbOf(1L), 0f)
        gains.addIfMissing(1L, -4f)
        gains.addIfMissing(1L, -9f)
        assertEquals(-4f, gains.dbOf(1L), 0f)
        gains.setAll(mapOf(1L to -6f, 2L to 2f))
        assertEquals(-6f, gains.dbOf(1L), 0f)
        assertEquals(2f, gains.dbOf(2L), 0f)
        assertEquals(0f, gains.dbOf(null), 0f)
    }
}

package com.jehutyx.apps.xpidermetal

import com.jehutyx.apps.xpidermetal.data.scanner.SafFolderManager
import com.jehutyx.apps.xpidermetal.player.ReplayGainMath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReplayGainAndSafTest {

    @Test
    fun replayGainDbToLinearMatchesExpectedValues() {
        assertEquals(1.0f, ReplayGainMath.dbToLinear(0f), 0.0001f)
        assertEquals(0.5012f, ReplayGainMath.dbToLinear(-6f), 0.001f)
        assertEquals(1.9953f, ReplayGainMath.dbToLinear(6f), 0.001f)
    }

    @Test
    fun softLimiterPreventsDigitalClipping() {
        assertEquals(0.5f, ReplayGainMath.softLimit(0.5f), 0.0001f)
        val limitedPos = ReplayGainMath.softLimit(2.5f)
        val limitedNeg = ReplayGainMath.softLimit(-2.5f)
        assertTrue(limitedPos <= 1.0f && limitedPos > 0.95f)
        assertTrue(limitedNeg >= -1.0f && limitedNeg < -0.95f)
    }

    @Test
    fun detectsSyncedVsPlainLrcContent() {
        assertTrue(SafFolderManager.isSyncedLrcContent("[00:12.45] Darkness imprisoning me"))
        assertTrue(SafFolderManager.isSyncedLrcContent("[01:05:20] Transilvanian hunger"))
        assertFalse(SafFolderManager.isSyncedLrcContent("Plain text lyrics without timestamps\nLine two"))
    }

    @Test
    fun normalizesFolderPaths() {
        assertEquals("Music/Black Metal/Darkthrone", SafFolderManager.normalizePath("/Music\\Black Metal/Darkthrone/"))
    }
}

package com.jehutyx.apps.xpidermetal

import com.jehutyx.apps.xpidermetal.core.model.HeadsetKind
import com.jehutyx.apps.xpidermetal.core.model.HeadsetSettings
import com.jehutyx.apps.xpidermetal.player.HeadsetButton
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class HeadsetTest {

    private val done = mutableListOf<String>()

    private fun TestScope.press(times: Int, gapMs: Long = 200L) {
        val button = HeadsetButton(this, { done += "$it" }, { done += "forward" })
        repeat(times) {
            button.press()
            advanceTimeBy(gapMs)
        }
        advanceUntilIdle()
    }

    @Test
    fun pressesInARowCountTogether() = runTest {
        press(1)
        press(2)
        press(3)
        assertEquals(listOf("1", "2", "3"), done)
    }

    @Test
    fun slowPressesAreSeparate() = runTest {
        press(2, gapMs = HeadsetButton.MAX_GAP_MS + 1)
        assertEquals(listOf("1", "1"), done)
    }

    @Test
    fun eachPressFromTheFourthMovesForward() = runTest {
        press(6)
        assertEquals(listOf("forward", "forward", "forward"), done)
    }

    @Test
    fun resumesOnlyWithWhatWasChosen() {
        val settings = HeadsetSettings(resumeOnBluetooth = true)
        assertTrue(settings.shouldResume(HeadsetKind.BLUETOOTH, wasPausedByDisconnect = false))
        assertFalse(settings.shouldResume(HeadsetKind.WIRED, wasPausedByDisconnect = true))
    }

    @Test
    fun whatTheUserPausedCanStayPaused() {
        val settings = HeadsetSettings(resumeOnWired = true, resumeOnlyAfterDisconnect = true)
        assertFalse(settings.shouldResume(HeadsetKind.WIRED, wasPausedByDisconnect = false))
        assertTrue(settings.shouldResume(HeadsetKind.WIRED, wasPausedByDisconnect = true))
    }

    @Test
    fun ignoresPlayOnlyRightAfterConnecting() {
        val settings = HeadsetSettings(ignorePlaySeconds = 5)
        assertTrue(settings.isUnwantedPlay(4_000L))
        assertFalse(settings.isUnwantedPlay(6_000L))
        assertFalse(settings.isUnwantedPlay(null))
        assertFalse(HeadsetSettings().isUnwantedPlay(0L))
    }
}

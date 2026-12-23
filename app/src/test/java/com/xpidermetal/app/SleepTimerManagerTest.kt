package com.xpidermetal.app

import com.xpidermetal.app.player.SleepTimerManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SleepTimerManagerTest {
    private var pauses = 0
    private lateinit var timer: SleepTimerManager

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        timer = SleepTimerManager().apply { setPauseCallback { pauses++ } }
    }

    @After
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun stopsWhenTheLastSongEnds() {
        timer.startTracks(3)
        timer.onTrackFinished()
        timer.onTrackFinished()
        assertTrue(timer.state.value.stopsAfterThisTrack)
        assertTrue(timer.onStoppedAtTrackEnd())
        assertFalse(timer.state.value.isActive)
    }

    /** Without gapless the player also stops between songs, right before each transition. */
    @Test
    fun theGapBetweenSongsIsNotCountedTwice() {
        timer.startTracks(3)
        assertFalse(timer.onStoppedAtTrackEnd())
        timer.onTrackFinished()
        assertEquals(2, timer.state.value.remainingTracks)
    }

    @Test
    fun pausesIfThePlayerWentOnAfterTheLastSong() {
        timer.startTracks(1)
        timer.onTrackFinished()
        assertEquals(1, pauses)
        assertFalse(timer.state.value.isActive)
    }

    @Test
    fun songsDontAffectATimerByTime() {
        timer.startMinutes(90)
        timer.onTrackFinished()
        timer.onQueueEnded()
        assertTrue(timer.state.value.isActive)
        assertEquals(0, pauses)
        timer.cancel()
    }

    @Test
    fun restartCountsAllTheSongsAgain() {
        timer.startTracks(3)
        timer.onTrackFinished()
        timer.restart()
        assertEquals(3, timer.state.value.remainingTracks)
        assertEquals(0f, timer.state.value.progress)
    }

    /** The sleep screen closes when the timer is off, so a restart can't go through that state. */
    @Test
    fun restartNeverLooksOff() = runTest(UnconfinedTestDispatcher()) {
        timer.startMinutes(30)
        val seen = mutableListOf<Boolean>()
        val job = launch { timer.state.collect { seen += it.isActive } }
        timer.restart()
        job.cancel()
        assertFalse(false in seen)
        assertEquals(30 * 60_000L, timer.state.value.totalMs)
        timer.cancel()
    }

    @Test
    fun restartDoesNothingWhenOff() {
        timer.startTracks(2)
        timer.cancel()
        timer.restart()
        assertFalse(timer.state.value.isActive)
    }
}

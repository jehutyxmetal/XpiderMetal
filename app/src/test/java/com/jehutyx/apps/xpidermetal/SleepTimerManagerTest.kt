package com.jehutyx.apps.xpidermetal

import com.jehutyx.apps.xpidermetal.core.model.SleepSettings
import com.jehutyx.apps.xpidermetal.player.SleepVolume
import com.jehutyx.apps.xpidermetal.player.SleepTimerManager
import com.jehutyx.apps.xpidermetal.player.SleepTimerState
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
    private val main = UnconfinedTestDispatcher()
    private var pauses = 0
    private lateinit var timer: SleepTimerManager

    @Before
    fun setUp() {
        Dispatchers.setMain(main)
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
    fun everyEndIsTold() {
        val ends = mutableListOf<Boolean>()
        val listener: (Boolean) -> Unit = { ends += it }
        timer.addEndListener(listener)
        timer.startTracks(1)
        timer.onTrackFinished()
        timer.startTracks(2)
        timer.cancel()
        timer.cancel()
        assertEquals(listOf(true, false), ends)
        timer.removeEndListener(listener)
        timer.startTracks(1)
        timer.cancel()
        assertEquals(2, ends.size)
    }

    @Test
    fun theVolumeIsNeverSilent() {
        assertEquals(1, SleepVolume.volumeFor(0, 15))
        assertEquals(5, SleepVolume.volumeFor(30, 15))
        assertEquals(15, SleepVolume.volumeFor(100, 15))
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

    @Test
    fun whenTheTimeIsOverTheSongGoesOnUntilItsEnd() {
        val ends = mutableListOf<Boolean>()
        timer.setListener(listenerOf(ends))
        overWithin(finishesSong = true)
        assertEquals(0, pauses)
        assertTrue(timer.state.value.stopsAfterThisTrack)
        assertEquals(1f, timer.state.value.progress)
        assertTrue(timer.onStoppedAtTrackEnd())
        assertFalse(timer.state.value.isActive)
        assertEquals(listOf(true), ends)
    }

    @Test
    fun whenTheTimeIsOverTheSongIsCut() {
        overWithin(finishesSong = false)
        assertEquals(1, pauses)
        assertFalse(timer.state.value.isActive)
    }

    /** Otherwise it would wait for a song that nobody is listening to. */
    @Test
    fun withoutMusicThereIsNoSongToFinish() {
        timer.setPauseCallback(isPlaying = { false }) { pauses++ }
        overWithin(finishesSong = true)
        assertEquals(1, pauses)
        assertFalse(timer.state.value.isActive)
    }

    @Test
    fun startingOverIsStillTheSameTime() {
        val ends = mutableListOf<Boolean>()
        var starts = 0
        timer.setListener(listenerOf(ends) { starts++ })
        timer.startTracks(2)
        timer.restart()
        timer.cancel()
        timer.cancel()
        assertEquals(1, starts)
        assertEquals(listOf(false), ends)
    }

    private fun listenerOf(ends: MutableList<Boolean>, onStart: () -> Unit = {}) = object : SleepTimerManager.Listener {
        override fun onSleepStarted(state: SleepTimerState) = onStart()
        override fun onSleepEnded(isComplete: Boolean) {
            ends += isComplete
        }
    }

    private fun overWithin(finishesSong: Boolean) {
        timer.clock = { main.scheduler.currentTime }
        timer.startMinutes(1, finishesSong)
        main.scheduler.advanceTimeBy(59_000)
        assertEquals(0, pauses)
        assertTrue(timer.state.value.remainingMs > 0L)
        main.scheduler.advanceTimeBy(2_000)
    }

    @Test
    fun theButtonsOfTheWidgetStayWithinWhatTheAppAllows() {
        var time = SleepSettings(minutes = 30)
        assertEquals(45, time.longer().minutes)
        assertEquals(15, time.shorter().minutes)
        // Something in between that was chosen in the app
        assertEquals(45, SleepSettings(minutes = 35).longer().minutes)
        assertEquals(30, SleepSettings(minutes = 35).shorter().minutes)
        repeat(100) { val next = time.longer(); assertTrue(next.minutes >= time.minutes); time = next }
        assertEquals(SleepSettings.MAX_MINUTES, time.minutes)
        repeat(100) { val next = time.shorter(); assertTrue(next.minutes <= time.minutes); time = next }
        assertEquals(SleepSettings.MINUTE_STEP, time.minutes)
        assertEquals(1, SleepSettings(bySongs = true, songs = 1).shorter().songs)
        assertEquals(SleepSettings.MAX_SONGS, SleepSettings(bySongs = true, songs = SleepSettings.MAX_SONGS).longer().songs)
    }
}

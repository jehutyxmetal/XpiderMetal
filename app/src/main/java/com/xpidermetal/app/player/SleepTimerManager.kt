package com.xpidermetal.app.player

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/** Counts down either time or songs, the one that is above zero. */
data class SleepTimerState(
    val remainingMs: Long = 0L,
    /** Songs left to finish, including the current one. */
    val remainingTracks: Int = 0,
    /** What it started with, to start over. */
    val totalMs: Long = 0L,
    val totalTracks: Int = 0
) {
    val isActive: Boolean get() = remainingMs > 0L || remainingTracks > 0
    val stopsAfterThisTrack: Boolean get() = remainingTracks == 1

    /** From 0, just started, to 1, about to end. */
    val progress: Float get() = when {
        totalMs > 0L -> 1f - remainingMs.toFloat() / totalMs
        totalTracks > 0 -> 1f - remainingTracks.toFloat() / totalTracks
        else -> 0f
    }
}

@Singleton
class SleepTimerManager @Inject constructor() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var countdownJob: Job? = null
    private var onTriggerPause: (() -> Unit)? = null

    private val _state = MutableStateFlow(SleepTimerState())
    val state: StateFlow<SleepTimerState> = _state.asStateFlow()

    fun setPauseCallback(callback: () -> Unit) {
        onTriggerPause = callback
    }

    fun startMinutes(minutes: Int) = startMs(minutes * 60_000L)

    private fun startMs(totalMs: Long) {
        if (totalMs <= 0L) return cancel()
        countdownJob?.cancel()
        val endTimeMs = System.currentTimeMillis() + totalMs
        _state.value = SleepTimerState(remainingMs = totalMs, totalMs = totalMs)
        countdownJob = scope.launch {
            while (isActive) {
                val left = (endTimeMs - System.currentTimeMillis()).coerceAtLeast(0L)
                _state.value = SleepTimerState(remainingMs = left, totalMs = totalMs)
                if (left <= 0L) {
                    onTriggerPause?.invoke()
                    break
                }
                delay(1000L)
            }
        }
    }

    fun startTracks(count: Int) {
        if (count <= 0) return cancel()
        countdownJob?.cancel()
        countdownJob = null
        _state.value = SleepTimerState(remainingTracks = count, totalTracks = count)
    }

    /** Counts again from the time or the songs it started with. It never looks off in between. */
    fun restart() {
        val current = _state.value
        when {
            !current.isActive -> return
            current.totalTracks > 0 -> startTracks(current.totalTracks)
            else -> startMs(current.totalMs)
        }
    }

    /** The player stopped by itself at the end of a track. Returns true if it has to stay that way. */
    fun onStoppedAtTrackEnd(): Boolean {
        if (!_state.value.stopsAfterThisTrack) return false
        cancel()
        return true
    }

    /** A track finished and the next one began. Skipping doesn't count: that song wasn't finished. */
    fun onTrackFinished() {
        val left = _state.value.remainingTracks
        if (left == 0) return
        if (left == 1) {
            cancel()
            onTriggerPause?.invoke()
        } else {
            _state.value = _state.value.copy(remainingTracks = left - 1)
        }
    }

    /** There is nothing left to play, so there are no songs to count. */
    fun onQueueEnded() {
        if (_state.value.remainingTracks > 0) cancel()
    }

    fun cancel() {
        countdownJob?.cancel()
        countdownJob = null
        _state.value = SleepTimerState()
    }
}

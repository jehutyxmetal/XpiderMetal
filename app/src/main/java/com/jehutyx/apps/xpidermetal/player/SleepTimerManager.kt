package com.jehutyx.apps.xpidermetal.player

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
    val totalTracks: Int = 0,
    /** Whether the time ends with the song that is playing then, instead of cutting it. */
    val finishesSong: Boolean = false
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

    /** Hears when the timer is turned on and when it ends. Starting over is still the same time. */
    interface Listener {
        fun onSleepStarted(state: SleepTimerState)

        /** @param isComplete false if it was closed before its end */
        fun onSleepEnded(isComplete: Boolean)
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var countdownJob: Job? = null
    private var onTriggerPause: (() -> Unit)? = null
    private var isPlaying: () -> Boolean = { true }
    private var listener: Listener? = null
    private val endListeners = mutableListOf<(isComplete: Boolean) -> Unit>()

    /** Only another one in the tests. */
    internal var clock: () -> Long = System::currentTimeMillis

    private val _state = MutableStateFlow(SleepTimerState())
    val state: StateFlow<SleepTimerState> = _state.asStateFlow()

    /** @param isPlaying whether there is a song to wait for once the time is over */
    fun setPauseCallback(isPlaying: () -> Boolean = { true }, callback: () -> Unit) {
        this.isPlaying = isPlaying
        onTriggerPause = callback
    }

    fun setListener(listener: Listener) {
        this.listener = listener
    }

    /** Called once the music has already stopped, if it had to. */
    fun addEndListener(listener: (isComplete: Boolean) -> Unit) {
        endListeners += listener
    }

    fun removeEndListener(listener: (isComplete: Boolean) -> Unit) {
        endListeners -= listener
    }

    fun startMinutes(minutes: Int, finishesSong: Boolean = false) = startMs(minutes * 60_000L, finishesSong)

    private fun startMs(totalMs: Long, finishesSong: Boolean) {
        if (totalMs <= 0L) return cancel()
        val endTimeMs = clock() + totalMs
        start(SleepTimerState(remainingMs = totalMs, totalMs = totalMs, finishesSong = finishesSong))
        countdownJob = scope.launch {
            while (isActive) {
                val left = (endTimeMs - clock()).coerceAtLeast(0L)
                if (left <= 0L) {
                    onTimeOver()
                    break
                }
                _state.value = _state.value.copy(remainingMs = left)
                delay(minOf(left, 1000L))
            }
        }
    }

    private fun onTimeOver() {
        if (_state.value.finishesSong && isPlaying()) {
            // From here on it is like a timer of one song
            _state.value = _state.value.copy(remainingMs = 0L, remainingTracks = 1)
        } else {
            end(isComplete = true, mustPause = true)
        }
    }

    fun startTracks(count: Int) {
        if (count <= 0) return cancel()
        start(SleepTimerState(remainingTracks = count, totalTracks = count))
    }

    private fun start(state: SleepTimerState) {
        countdownJob?.cancel()
        countdownJob = null
        val isNew = !_state.value.isActive
        _state.value = state
        if (isNew) listener?.onSleepStarted(state)
    }

    /** Counts again from the time or the songs it started with. It never looks off in between. */
    fun restart() {
        val current = _state.value
        when {
            !current.isActive -> return
            current.totalTracks > 0 -> startTracks(current.totalTracks)
            else -> startMs(current.totalMs, current.finishesSong)
        }
    }

    /** The player stopped by itself at the end of a track. Returns true if it has to stay that way. */
    fun onStoppedAtTrackEnd(): Boolean {
        if (!_state.value.stopsAfterThisTrack) return false
        end(isComplete = true)
        return true
    }

    /** A track finished and the next one began. Skipping doesn't count: that song wasn't finished. */
    fun onTrackFinished() {
        val left = _state.value.remainingTracks
        if (left == 0) return
        if (left == 1) {
            end(isComplete = true, mustPause = true)
        } else {
            _state.value = _state.value.copy(remainingTracks = left - 1)
        }
    }

    /** There is nothing left to play, so there are no songs to count. */
    fun onQueueEnded() {
        if (_state.value.remainingTracks > 0) end(isComplete = true)
    }

    fun cancel() = end(isComplete = false)

    private fun end(isComplete: Boolean, mustPause: Boolean = false) {
        val wasActive = _state.value.isActive
        countdownJob?.cancel()
        countdownJob = null
        _state.value = SleepTimerState()
        if (!wasActive) return
        listener?.onSleepEnded(isComplete)
        if (mustPause) onTriggerPause?.invoke()
        endListeners.toList().forEach { it(isComplete) }
    }
}

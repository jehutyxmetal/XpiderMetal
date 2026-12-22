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

data class SleepTimerState(
    val isActive: Boolean = false,
    val remainingMs: Long = 0L,
    val endOfTrack: Boolean = false
)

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

    fun startMinutes(minutes: Int) {
        cancel()
        if (minutes <= 0) return
        val endTimeMs = System.currentTimeMillis() + minutes * 60_000L
        _state.value = SleepTimerState(
            isActive = true,
            remainingMs = minutes * 60_000L,
            endOfTrack = false
        )
        countdownJob = scope.launch {
            while (isActive) {
                val left = (endTimeMs - System.currentTimeMillis()).coerceAtLeast(0L)
                _state.value = SleepTimerState(isActive = left > 0L, remainingMs = left, endOfTrack = false)
                if (left <= 0L) {
                    onTriggerPause?.invoke()
                    break
                }
                delay(1000L)
            }
        }
    }

    fun startEndOfTrack() {
        cancel()
        _state.value = SleepTimerState(isActive = true, remainingMs = 0L, endOfTrack = true)
    }

    fun onTrackTransition(): Boolean {
        val current = _state.value
        if (current.isActive && current.endOfTrack) {
            cancel()
            onTriggerPause?.invoke()
            return true
        }
        return false
    }

    fun cancel() {
        countdownJob?.cancel()
        countdownJob = null
        _state.value = SleepTimerState()
    }
}

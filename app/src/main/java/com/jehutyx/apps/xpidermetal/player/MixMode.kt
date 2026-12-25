package com.jehutyx.apps.xpidermetal.player

import android.content.Context
import androidx.core.content.edit
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/** Whether the queue plays as a mix, see [SongMixer]. It is of that queue: the next one begins without it. */
@Singleton
class MixMode @Inject constructor(@ApplicationContext context: Context) {
    private val prefs = context.getSharedPreferences("mix_mode", Context.MODE_PRIVATE)
    private val _isOn = MutableStateFlow(prefs.getBoolean(ON, false))
    val isOn: StateFlow<Boolean> = _isOn.asStateFlow()

    private var isNextMixed = false

    fun set(isOn: Boolean) {
        _isOn.value = isOn
        prefs.edit { putBoolean(ON, isOn) }
    }

    /** For the queue that is about to be sent to the player. */
    fun requestForNextQueue() {
        isNextMixed = true
    }

    /** Also for the queues that begin in the car or in the notification. */
    fun onNewQueue() {
        set(isNextMixed)
        isNextMixed = false
    }

    private companion object {
        const val ON = "on"
    }
}

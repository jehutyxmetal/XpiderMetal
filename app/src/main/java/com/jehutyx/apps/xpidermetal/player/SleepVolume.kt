package com.jehutyx.apps.xpidermetal.player

import android.content.Context
import android.media.AudioManager
import androidx.core.content.edit
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.roundToInt

/**
 * The volume of the phone while the sleep timer runs. The one from before is written down, so that it also comes back if
 * Android ends the app in the middle of the night. If somebody changed it in the meantime, that one stays.
 */
@Singleton
class SleepVolume @Inject constructor(
    @ApplicationContext context: Context,
    private val timer: SleepTimerManager
) {
    private val audioManager = context.getSystemService(AudioManager::class.java)
    private val store = context.getSharedPreferences("sleep_volume", Context.MODE_PRIVATE)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var restoreJob: Job? = null

    init {
        timer.addEndListener { restoreJob = scope.launch { delay(SILENCE_MS); restore() } }
    }

    /** @param percent of the loudest that the phone can play */
    fun change(percent: Int) {
        restoreJob?.cancel()
        // With another timer already running, that volume is not the one of the user
        val before = audioManager.getStreamVolume(STREAM)
        val isOurs = store.contains(ORIGINAL) && store.getInt(LOWERED, -1) == before
        if (!isOurs) store.edit(commit = true) { putInt(ORIGINAL, before) }
        set(volumeFor(percent, audioManager.getStreamMaxVolume(STREAM)))
        // Read again, because a phone may not let it be changed
        store.edit(commit = true) { putInt(LOWERED, audioManager.getStreamVolume(STREAM)) }
    }

    /** What was left from a timer that could not end. */
    fun restoreIfForgotten() {
        if (!timer.state.value.isActive && restoreJob?.isActive != true) restore()
    }

    private fun restore() {
        val original = volumeToRestore(store.getInt(ORIGINAL, -1), store.getInt(LOWERED, -1), audioManager.getStreamVolume(STREAM))
        store.edit {
            remove(ORIGINAL)
            remove(LOWERED)
        }
        original?.let(::set)
    }

    private fun set(volume: Int) {
        try {
            audioManager.setStreamVolume(STREAM, volume, 0)
        } catch (_: SecurityException) {
            // Some phones don't allow it in Do Not Disturb
        }
    }

    internal companion object {
        private const val STREAM = AudioManager.STREAM_MUSIC
        private const val ORIGINAL = "original"
        private const val LOWERED = "lowered"

        /** So that the last of the music doesn't sound at full volume. */
        private const val SILENCE_MS = 500L

        /** Null if there is nothing to put back, or if [current] was chosen after [lowered], by the user or for other headphones. */
        fun volumeToRestore(original: Int, lowered: Int, current: Int): Int? =
            original.takeIf { it >= 0 && lowered == current && it != current }

        /** Never silent: then there would be nothing to fall asleep to. */
        fun volumeFor(percent: Int, max: Int): Int = (max * percent / 100f).roundToInt().coerceIn(1, max)
    }
}

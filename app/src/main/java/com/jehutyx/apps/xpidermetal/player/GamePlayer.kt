package com.jehutyx.apps.xpidermetal.player

import android.content.Context
import android.media.AudioManager
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.jehutyx.apps.xpidermetal.core.model.HeadsetKind
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/**
 * What the game needs from the player. It goes straight to the one of the service, because the position that the rest of
 * the app knows is only a guess between two messages. Everything here runs in the main thread.
 */
@Singleton
class GamePlayer @Inject constructor(@ApplicationContext context: Context) {
    private val audioManager = context.getSystemService(AudioManager::class.java)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var player: ExoPlayer? = null
    private var dipJob: Job? = null
    private var wasPlaying = false

    private val _isActive = MutableStateFlow(false)

    /** During a game the song stops at its end, and is not mixed with the next one. */
    val isActive: StateFlow<Boolean> = _isActive.asStateFlow()

    fun attach(player: ExoPlayer) {
        this.player = player
    }

    fun detach() {
        dipJob?.cancel()
        player = null
        _isActive.value = false
    }

    val positionMs: Long get() = player?.currentPosition ?: 0L

    /** False also when a call, or another app, takes the sound. */
    val isWanted: Boolean
        get() = player?.let { it.playWhenReady && it.playbackSuppressionReason == Player.PLAYBACK_SUPPRESSION_REASON_NONE } == true

    val isAtEnd: Boolean
        get() {
            val current = player ?: return true
            if (current.playbackState == Player.STATE_ENDED) return true
            val duration = current.duration
            return !current.playWhenReady && duration != C.TIME_UNSET && current.currentPosition >= duration - END_MS
        }

    val hasFailed: Boolean get() = player?.let { it.playerError != null } ?: true

    /** Takes the current song to its beginning, in silence. */
    fun begin() {
        val current = player ?: return
        if (!_isActive.value) {
            wasPlaying = current.playWhenReady
            _isActive.value = true
        }
        current.pause()
        restoreVolume()
        current.seekTo(current.currentMediaItemIndex, 0L)
        if (current.playbackState == Player.STATE_IDLE) current.prepare()
    }

    fun play() {
        player?.play()
    }

    fun pause() {
        restoreVolume()
        player?.pause()
    }

    /** The music goes down for a moment, after a mistake. Again from the beginning if it was already low. */
    fun dip() {
        val current = player ?: return
        if (!_isActive.value) return
        dipJob?.cancel()
        current.volume = LOW
        dipJob = scope.launch {
            delay(DIP_MS)
            for (step in 1..STEPS) {
                current.volume = LOW + (1f - LOW) * step / STEPS
                delay(STEP_MS)
            }
        }
    }

    private fun restoreVolume() {
        if (dipJob == null) return
        dipJob?.cancel()
        dipJob = null
        player?.volume = 1f
    }

    /** Leaves everything as it was, and goes on with the music if there was any. */
    fun end() {
        if (!_isActive.value) return
        restoreVolume()
        _isActive.value = false
        if (wasPlaying) player?.play()
    }

    /** Whether it sounds through Bluetooth, which takes longer to be heard. */
    fun isBluetooth(): Boolean =
        audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS).any { it.headsetKind == HeadsetKind.BLUETOOTH }

    private companion object {
        const val END_MS = 300L
        const val LOW = 0.3f
        const val DIP_MS = 140L
        const val STEPS = 6
        const val STEP_MS = 20L
    }
}

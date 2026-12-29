package com.jehutyx.apps.xpidermetal.player

import android.content.Context
import android.media.AudioManager
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.extractor.DefaultExtractorsFactory
import androidx.media3.extractor.mp3.Mp3Extractor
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
 * Plays the song of the game. It is a player of its own, so that the queue and the song of "Now playing" stay as they
 * were: their music only waits until the game is left. Everything here runs in the main thread.
 */
@Singleton
class GamePlayer @Inject constructor(@ApplicationContext private val context: Context, private val music: PlayerController) {
    private val audioManager = context.getSystemService(AudioManager::class.java)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var main: ExoPlayer? = null
    private var player: ExoPlayer? = null
    private var dipJob: Job? = null
    private var hadMusic = false

    private val _isActive = MutableStateFlow(false)

    /** Whether there is a game, also while it is paused. */
    val isActive: StateFlow<Boolean> = _isActive.asStateFlow()

    /** The player of the service. The game sounds with the same equalizer. */
    fun attach(player: ExoPlayer) {
        main = player
    }

    fun detach() {
        main = null
    }

    val positionMs: Long get() = player?.currentPosition ?: 0L

    /** False also when a call, or another app, takes the sound. */
    val isWanted: Boolean
        get() = player?.let { it.playWhenReady && it.playbackSuppressionReason == Player.PLAYBACK_SUPPRESSION_REASON_NONE } == true

    val isAtEnd: Boolean get() = player?.let { it.playbackState == Player.STATE_ENDED } ?: true
    val hasFailed: Boolean get() = player?.let { it.playerError != null } ?: true

    /** Gets [uri] ready in silence, to play it from [fromMs]. */
    @OptIn(UnstableApi::class)
    fun begin(uri: String, fromMs: Long) {
        if (!_isActive.value) {
            hadMusic = music.state.value.isPlaying
            _isActive.value = true
        }
        music.pause()
        release()
        // The place of a second in an MP3 is usually only a guess, and the notes would not match
        val extractors = DefaultExtractorsFactory().setMp3ExtractorFlags(Mp3Extractor.FLAG_ENABLE_INDEX_SEEKING)
        val attributes = AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build()
        player = ExoPlayer.Builder(context)
            .setMediaSourceFactory(DefaultMediaSourceFactory(context, extractors))
            .setAudioAttributes(attributes, /* handleAudioFocus = */ true)
            .setHandleAudioBecomingNoisy(true)
            .build()
            .apply {
                main?.audioSessionId?.takeIf { it > 0 }?.let { audioSessionId = it }
                setMediaItem(MediaItem.fromUri(uri), fromMs)
                prepare()
            }
    }

    fun play() {
        player?.play()
    }

    fun pause() {
        restoreVolume()
        player?.pause()
    }

    fun seekTo(positionMs: Long) {
        player?.seekTo(positionMs)
    }

    /** The music goes down for a moment, after a mistake. Again from the beginning if it was already low. */
    fun dip() {
        val current = player ?: return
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
        dipJob?.cancel()
        dipJob = null
        player?.volume = 1f
    }

    /** Without the song, but the game goes on. */
    fun release() {
        dipJob?.cancel()
        dipJob = null
        player?.release()
        player = null
    }

    /** Leaves the game, and goes on with the music if there was any. */
    fun end() {
        release()
        if (!_isActive.value) return
        _isActive.value = false
        if (hadMusic && !music.state.value.isPlaying) music.playPause()
    }

    /** Whether it sounds through Bluetooth, which takes longer to be heard. */
    fun isBluetooth(): Boolean =
        audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS).any { it.headsetKind == HeadsetKind.BLUETOOTH }

    private companion object {
        const val LOW = 0.3f
        const val DIP_MS = 140L
        const val STEPS = 6
        const val STEP_MS = 20L
    }
}

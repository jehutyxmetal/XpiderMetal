package com.jehutyx.apps.xpidermetal.ui.newmusic

import android.content.Context
import android.net.Uri
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** [id] is that of the file. */
data class NewMusicPlayback(val id: String, val isPlaying: Boolean, val hasPrevious: Boolean, val hasNext: Boolean, val hasFailed: Boolean = false)

/**
 * A player only for listening to the new songs. It takes the sound from the one of the app, which pauses by itself, and
 * leaves its queue and the statistics alone. Only from the main thread.
 */
class NewMusicPlayer(private val context: Context) {
    private var player: ExoPlayer? = null
    private val _state = MutableStateFlow<NewMusicPlayback?>(null)
    val state: StateFlow<NewMusicPlayback?> = _state.asStateFlow()

    val positionMs: Long get() = player?.currentPosition ?: 0L
    val durationMs: Long get() = player?.duration?.takeIf { it != C.TIME_UNSET } ?: 0L

    /** [songs] are the ids and where each one is. */
    fun play(songs: List<Pair<String, Uri>>, index: Int) {
        val current = player ?: create().also { player = it }
        current.setMediaItems(songs.map { (id, uri) -> MediaItem.Builder().setMediaId(id).setUri(uri).build() }, index, 0L)
        current.prepare()
        current.play()
    }

    private fun create() = ExoPlayer.Builder(context)
        .setAudioAttributes(AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build(), true)
        .setHandleAudioBecomingNoisy(true)
        .build()
        .apply {
            addListener(object : Player.Listener {
                override fun onEvents(player: Player, events: Player.Events) = show()
                override fun onPlayerError(error: PlaybackException) = show()
            })
        }

    private fun show() {
        val current = player ?: return
        _state.value = current.currentMediaItem?.let {
            NewMusicPlayback(it.mediaId, current.playWhenReady && current.playbackState != Player.STATE_ENDED, current.hasPreviousMediaItem(), current.hasNextMediaItem(), current.playerError != null)
        }
    }

    fun toggle() {
        val current = player ?: return
        when {
            current.playbackState == Player.STATE_ENDED -> current.seekTo(0L).also { current.play() }
            current.playWhenReady && current.playerError == null -> current.pause()
            else -> {
                if (current.playbackState == Player.STATE_IDLE) current.prepare()
                current.play()
            }
        }
    }

    fun pause() {
        player?.pause()
    }

    fun previous() = go { seekToPreviousMediaItem() }

    fun next() = go { seekToNextMediaItem() }

    /** Also after one that can't be played. */
    private fun go(where: ExoPlayer.() -> Unit) {
        val current = player ?: return
        current.where()
        if (current.playbackState == Player.STATE_IDLE) current.prepare()
        current.play()
    }

    fun seekTo(positionMs: Long) {
        player?.seekTo(positionMs)
    }

    /** Before its file changes, or to close it. */
    fun stop() {
        player?.release()
        player = null
        _state.value = null
    }
}

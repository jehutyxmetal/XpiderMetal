package com.jehutyx.apps.xpidermetal.ui.newmusic

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaSession
import com.jehutyx.apps.xpidermetal.core.model.FolderPlace
import com.jehutyx.apps.xpidermetal.player.NewMusicService
import com.jehutyx.apps.xpidermetal.widget.WidgetScreen
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/** [id] is that of the file. */
data class NewMusicItem(val id: String, val uri: Uri, val title: String, val artist: String?)

/** [id] is that of the file. */
data class NewMusicPlayback(val id: String, val isPlaying: Boolean, val hasPrevious: Boolean, val hasNext: Boolean, val hasFailed: Boolean = false)

/**
 * A player only for listening to the new songs. It takes the sound from the one of the app, which pauses by itself, and
 * leaves its queue and the statistics alone. It goes on without its screen, in [NewMusicService]. Only from the main thread.
 */
@Singleton
class NewMusicPlayer @Inject constructor(@ApplicationContext private val context: Context) {
    private var player: ExoPlayer? = null

    /** For the notification, the headset and the watch. Null while there is nothing. */
    var session: MediaSession? = null
        private set

    /** The folder of the new music that the songs are in. */
    var place: FolderPlace? = null
        private set

    /** For the service, with the session that is about to end. */
    internal var onStopped: ((MediaSession) -> Unit)? = null
    private val _state = MutableStateFlow<NewMusicPlayback?>(null)
    val state: StateFlow<NewMusicPlayback?> = _state.asStateFlow()

    val positionMs: Long get() = player?.currentPosition ?: 0L
    val durationMs: Long get() = player?.duration?.takeIf { it != C.TIME_UNSET } ?: 0L

    fun play(place: FolderPlace, songs: List<NewMusicItem>, index: Int) {
        this.place = place
        val current = player ?: create().also { player = it }
        if (session == null) session = MediaSession.Builder(context, current).setId("new_music").setSessionActivity(openScreen()).build()
        current.setMediaItems(songs.map(::itemOf), index, 0L)
        current.prepare()
        current.play()
        // The user is looking at the list, so Android lets it start
        context.startService(Intent(context, NewMusicService::class.java))
    }

    private fun itemOf(song: NewMusicItem) = MediaItem.Builder().setMediaId(song.id).setUri(song.uri)
        .setMediaMetadata(MediaMetadata.Builder().setTitle(song.title).setArtist(song.artist).build()).build()

    private fun openScreen() = WidgetScreen(WidgetScreen.Kind.NEW_MUSIC).intent(context, REQUEST)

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
        session?.let {
            session = null
            onStopped?.invoke(it)
            it.release()
        }
        player?.release()
        player = null
        place = null
        _state.value = null
    }

    private companion object {
        const val REQUEST = 26
    }
}

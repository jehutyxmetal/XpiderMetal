package com.jehutyx.apps.xpidermetal.player

import android.content.Context
import android.net.Uri
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.jehutyx.apps.xpidermetal.core.game.TapCalibration
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject

/**
 * The clicks to calibrate the game. They need a player like that of the songs, because what is measured is how far its
 * position is from what is heard.
 */
class ClickPlayer @Inject constructor(@ApplicationContext private val context: Context) {
    private var player: ExoPlayer? = null

    val positionMs: Long get() = player?.currentPosition ?: 0L
    val isOver: Boolean get() = player?.let { it.playbackState == Player.STATE_ENDED || it.playerError != null || !it.playWhenReady } ?: true

    fun start() {
        stop()
        val file = File(context.cacheDir, "game_clicks.wav")
        file.writeBytes(TapCalibration.clicks())
        val attributes = AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build()
        player = ExoPlayer.Builder(context)
            .setAudioAttributes(attributes, /* handleAudioFocus = */ true)
            .setHandleAudioBecomingNoisy(true)
            .build()
            .apply {
                setMediaItem(MediaItem.fromUri(Uri.fromFile(file)))
                prepare()
                play()
            }
    }

    fun stop() {
        player?.release()
        player = null
    }
}

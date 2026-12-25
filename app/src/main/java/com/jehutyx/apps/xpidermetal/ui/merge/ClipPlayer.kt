package com.jehutyx.apps.xpidermetal.ui.merge

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.net.Uri
import android.os.Handler
import android.os.Looper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Plays a few seconds, apart from the queue. Only from the main thread. */
class ClipPlayer(private val context: Context) {
    private val handler = Handler(Looper.getMainLooper())
    private var player: MediaPlayer? = null
    private val _playing = MutableStateFlow<String?>(null)

    /** The key of what sounds now. */
    val playing: StateFlow<String?> = _playing.asStateFlow()

    /** Without [lengthMs], until the end. */
    fun play(key: String, uri: Uri, fromMs: Long = 0L, lengthMs: Long? = null) {
        stop()
        val created = MediaPlayer()
        player = created
        _playing.value = key
        try {
            created.setAudioAttributes(
                AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build()
            )
            created.setDataSource(context, uri)
            created.setOnCompletionListener { stop() }
            created.setOnErrorListener { _, _, _ ->
                stop()
                true
            }
            created.setOnSeekCompleteListener {
                it.start()
                if (lengthMs != null) handler.postDelayed(::stop, lengthMs)
            }
            created.setOnPreparedListener { it.seekTo(fromMs, MediaPlayer.SEEK_CLOSEST) }
            created.prepareAsync()
        } catch (_: Exception) {
            stop()
        }
    }

    fun stop() {
        handler.removeCallbacksAndMessages(null)
        player?.release()
        player = null
        _playing.value = null
    }
}

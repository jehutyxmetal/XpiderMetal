package com.jehutyx.apps.xpidermetal.player

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import com.jehutyx.apps.xpidermetal.core.game.GameSound
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject

/** Plays the sounds of the game over the song. They are made before, because the first number can't wait for them. */
class GameSoundPlayer @Inject constructor() {
    private var tracks: Map<GameSound, AudioTrack> = emptyMap()

    suspend fun prepare() {
        if (tracks.isNotEmpty()) return
        val samples = withContext(Dispatchers.Default) { GameSound.entries.associateWith { it.samples() } }
        // Without them the game is played all the same
        tracks = samples.mapNotNull { (sound, data) -> runCatching { sound to trackOf(data) }.getOrNull() }.toMap()
    }

    private fun trackOf(samples: ShortArray): AudioTrack = AudioTrack.Builder()
        .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
        .setAudioFormat(
            AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT).setSampleRate(GameSound.RATE).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build()
        )
        .setTransferMode(AudioTrack.MODE_STATIC)
        .setBufferSizeInBytes(samples.size * 2)
        .build()
        .apply { write(samples, 0, samples.size) }

    fun play(sound: GameSound) {
        val track = tracks[sound] ?: return
        runCatching {
            // From its beginning, if it was played before
            track.stop()
            track.reloadStaticData()
            track.play()
        }
    }

    fun stop() = tracks.values.forEach { track -> runCatching { track.pause() } }

    fun release() {
        tracks.values.forEach { it.release() }
        tracks = emptyMap()
    }
}

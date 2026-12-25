package com.jehutyx.apps.xpidermetal

import android.net.Uri
import android.os.SystemClock
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.jehutyx.apps.xpidermetal.data.audio.PlayingSongs
import com.jehutyx.apps.xpidermetal.player.SongDataSource
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Rewrites a song while it plays, without volume. */
@RunWith(AndroidJUnit4::class)
class PlayingSongsTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext

    private fun songFile(name: String, seconds: Int): File {
        val size = seconds * RATE * 4
        val data = ByteBuffer.allocate(44 + size).order(ByteOrder.LITTLE_ENDIAN)
        data.put("RIFF".toByteArray()).putInt(36 + size).put("WAVEfmt ".toByteArray())
        data.putInt(16).putShort(1).putShort(2).putInt(RATE).putInt(RATE * 4).putShort(4).putShort(16)
        data.put("data".toByteArray()).putInt(size)
        return File(context.cacheDir, name).apply { writeBytes(data.array()) }
    }

    /**
     * How long the first song sounded until the player went on to the second one. By the clock: the player always says
     * that a song that ends by itself was at its full length.
     */
    @OptIn(UnstableApi::class)
    private fun endOfRewrittenSong(isProtected: Boolean): Long {
        val song = songFile("first.wav", SECONDS)
        val next = songFile("second.wav", 3)
        val original = song.copyTo(File(context.cacheDir, "original.wav"), overwrite = true)
        val songs = PlayingSongs(File(context.cacheDir, "playing_songs_test"))
        val uri = Uri.fromFile(song)
        var startedAt = -1L
        var endedAt = -1L
        lateinit var player: ExoPlayer
        instrumentation.runOnMainSync {
            val files = DefaultDataSource.Factory(context)
            player = ExoPlayer.Builder(context)
                .setMediaSourceFactory(DefaultMediaSourceFactory(if (isProtected) SongDataSource.Factory(files, songs) else files))
                // Little, so that there is still something to read when the file is rewritten
                .setLoadControl(DefaultLoadControl.Builder().setBufferDurationsMs(1_000, 1_000, 200, 200).build())
                .build()
            player.addListener(object : Player.Listener {
                override fun onIsPlayingChanged(isPlaying: Boolean) {
                    if (isPlaying && startedAt < 0) startedAt = SystemClock.elapsedRealtime()
                }

                override fun onPositionDiscontinuity(old: Player.PositionInfo, new: Player.PositionInfo, reason: Int) {
                    if (endedAt < 0 && new.mediaItemIndex == 1) endedAt = SystemClock.elapsedRealtime()
                }
            })
            player.volume = 0f
            player.setMediaItems(listOf(MediaItem.fromUri(uri), MediaItem.fromUri(Uri.fromFile(next))))
            player.prepare()
            player.play()
        }
        try {
            Thread.sleep(1_500)
            val rewrite = {
                song.writeBytes(ByteArray(0))
                Thread.sleep(3_500)
                original.copyTo(song, overwrite = true)
            }
            if (isProtected) runBlocking { songs.whileRewriting(uri.toString(), original) { rewrite() } } else rewrite()
            val limit = System.nanoTime() + 20_000_000_000L
            while (endedAt < 0 && System.nanoTime() < limit) Thread.sleep(50)
            assertTrue("It never went on", endedAt > 0)
            return endedAt - startedAt
        } finally {
            instrumentation.runOnMainSync { player.release() }
            listOf(song, next, original).forEach { it.delete() }
        }
    }

    @Test
    fun aSongThatIsRewrittenPlaysUntilItsEnd() {
        val end = endOfRewrittenSong(isProtected = true)
        assertEquals("It ended at $end ms", SECONDS * 1_000f, end.toFloat(), 700f)
    }

    /** If this fails, the other one proves nothing. */
    @Test
    fun withoutProtectionItWouldBeCut() {
        val end = endOfRewrittenSong(isProtected = false)
        assertTrue("It ended at $end ms", end in 0 until (SECONDS - 1) * 1_000)
    }

    private companion object {
        /** The player reads 1 MB at a time: less than three seconds, so the song needs several reads. */
        const val RATE = 96_000
        const val SECONDS = 12
    }
}

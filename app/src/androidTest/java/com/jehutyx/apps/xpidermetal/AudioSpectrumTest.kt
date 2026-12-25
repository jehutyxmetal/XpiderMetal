package com.jehutyx.apps.xpidermetal

import android.content.Context
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.jehutyx.apps.xpidermetal.player.AudioSpectrum
import com.jehutyx.apps.xpidermetal.player.SpectrumAudioSink
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.sin

/** Plays a tone without volume. */
@RunWith(AndroidJUnit4::class)
class AudioSpectrumTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext

    private fun toneFile(seconds: Int): File {
        val rate = 44_100
        val data = ByteBuffer.allocate(44 + seconds * rate * 2).order(ByteOrder.LITTLE_ENDIAN)
        data.put("RIFF".toByteArray()).putInt(36 + seconds * rate * 2).put("WAVEfmt ".toByteArray())
        data.putInt(16).putShort(1).putShort(1).putInt(rate).putInt(rate * 2).putShort(2).putShort(16)
        data.put("data".toByteArray()).putInt(seconds * rate * 2)
        repeat(seconds * rate) { data.putShort((sin(2 * PI * 1_000 * it / rate) * 12_000).toInt().toShort()) }
        return File(context.cacheDir, "tone.wav").apply { writeBytes(data.array()) }
    }

    @OptIn(UnstableApi::class)
    @Test
    fun whoeverStartsLookingSeesTheMusicAtOnce() {
        val spectrum = AudioSpectrum()
        val file = toneFile(12)
        lateinit var player: ExoPlayer
        instrumentation.runOnMainSync {
            val renderers = object : DefaultRenderersFactory(context) {
                override fun buildAudioSink(context: Context, enableFloatOutput: Boolean, enableAudioTrackPlaybackParams: Boolean): AudioSink =
                    SpectrumAudioSink(DefaultAudioSink.Builder(context).build(), spectrum)
            }
            player = ExoPlayer.Builder(context, renderers).build().apply {
                volume = 0f
                repeatMode = Player.REPEAT_MODE_ONE
                setMediaItem(MediaItem.fromUri(Uri.fromFile(file)))
                prepare()
                play()
            }
        }
        try {
            Thread.sleep(2_500)
            val levels = FloatArray(AudioSpectrum.BANDS)
            val waits = List(4) {
                val start = System.nanoTime()
                spectrum.watch()
                while (!spectrum.read(levels) && System.nanoTime() - start < 3_000_000_000L) Thread.sleep(2)
                val wait = (System.nanoTime() - start) / 1_000_000
                spectrum.unwatch()
                Thread.sleep(1_500)
                wait
            }
            // It was 1.2 seconds when only the new samples were analyzed
            assertTrue("It took $waits ms", waits.all { it < 400 })
            assertTrue(levels.any { it > 0.1f })
        } finally {
            instrumentation.runOnMainSync { player.release() }
            file.delete()
        }
    }
}

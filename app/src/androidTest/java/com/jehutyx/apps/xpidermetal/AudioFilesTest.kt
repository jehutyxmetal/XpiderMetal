package com.jehutyx.apps.xpidermetal

import android.net.Uri
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.jehutyx.apps.xpidermetal.core.audio.SongJoiner
import com.jehutyx.apps.xpidermetal.core.audio.TempoDetector
import com.jehutyx.apps.xpidermetal.core.model.AudioFormat
import com.jehutyx.apps.xpidermetal.data.audio.PcmDecoder
import com.jehutyx.apps.xpidermetal.data.merge.AacFileWriter
import com.jehutyx.apps.xpidermetal.data.tags.SongField
import com.jehutyx.apps.xpidermetal.data.tags.SongTagHandler
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

@RunWith(AndroidJUnit4::class)
class AudioFilesTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    /** The same steps as a merge: joined, written, tagged and read again. */
    @Test
    fun aMergedSongCanBeTaggedAndRead() {
        val rate = 44_100
        val file = File(context.cacheDir, "merge_test.m4a")
        try {
            // Two songs of 12 seconds at 120 BPM
            val song = FloatArray(rate * 12 * 2) { index ->
                val inBeat = (index / 2) / rate.toFloat() % 0.5f
                0.7f * exp(-inBeat * 30f) * sin(2 * PI.toFloat() * 90f * inBeat)
            }
            AacFileWriter(file, rate).use { writer ->
                val joiner = SongJoiner(2 * rate, writer::write)
                repeat(2) {
                    joiner.beginSong()
                    joiner.add(song, song.size)
                }
                joiner.finish()
                writer.finish()
            }
            SongTagHandler().write(file, AudioFormat.M4A, mapOf(SongField.TITLE to "Uno + Dos"), null)
            assertEquals("Uno + Dos", SongTagHandler().read(file, AudioFormat.M4A)[SongField.TITLE])

            PcmDecoder(context, Uri.fromFile(file)).use { decoder ->
                assertEquals(22_000f, decoder.durationMs.toFloat(), 150f)
                val end = decoder.readMono(12_000L, 9_000L)
                assertEquals(9_000f, end.durationMs.toFloat(), 100f)
                val grid = TempoDetector.detect(end)!!
                assertEquals(120f, grid.bpm, 1f)
                assertTrue(grid.confidence > 0.3f)
            }
        } finally {
            file.delete()
        }
    }
}

package com.jehutyx.apps.xpidermetal

import com.jehutyx.apps.xpidermetal.core.model.AudioFormat
import com.jehutyx.apps.xpidermetal.core.util.AudioFormatDetector
import com.jehutyx.apps.xpidermetal.core.util.DurationFormatter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AudioFormatDetectorTest {

    @Test
    fun detectsAllSupportedAudioFormatsByExtensionAndMime() {
        assertEquals(AudioFormat.MP3, AudioFormatDetector.detect("01 - Transilvanian Hunger.mp3", null))
        assertEquals(AudioFormat.FLAC, AudioFormatDetector.detect("02 - Symbolic.FLAC", "audio/flac"))
        assertEquals(AudioFormat.M4A, AudioFormatDetector.detect("03 - Master of Puppets.m4a", null))
        assertEquals(AudioFormat.OGG, AudioFormatDetector.detect("04 - Painkiller.ogg", null))
        assertEquals(AudioFormat.OPUS, AudioFormatDetector.detect("05 - Bleed.opus", "audio/opus"))
        assertEquals(AudioFormat.FLAC, AudioFormatDetector.detect("no_ext", "audio/x-flac"))
        assertEquals(AudioFormat.UNKNOWN, AudioFormatDetector.detect("track.wav", "audio/wav"))

        assertTrue(AudioFormatDetector.isSupported(AudioFormat.FLAC))
        assertTrue(AudioFormat.FLAC.isLossless)
        assertFalse(AudioFormatDetector.isSupported(AudioFormat.UNKNOWN))
    }

    @Test
    fun formatsDurationsCorrectly() {
        assertEquals("0:00", DurationFormatter.formatMs(0L))
        assertEquals("4:05", DurationFormatter.formatMs(245_000L))
        assertEquals("1:02:09", DurationFormatter.formatMs(3_729_000L))
    }
}

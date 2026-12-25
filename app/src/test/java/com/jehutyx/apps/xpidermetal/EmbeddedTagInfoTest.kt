package com.jehutyx.apps.xpidermetal

import com.jehutyx.apps.xpidermetal.core.model.AudioFormat
import com.jehutyx.apps.xpidermetal.core.model.LyricsKind
import com.jehutyx.apps.xpidermetal.core.model.LyricsSourceType
import com.jehutyx.apps.xpidermetal.core.model.LyricsStatus
import com.jehutyx.apps.xpidermetal.core.util.LocalNetwork
import com.jehutyx.apps.xpidermetal.core.util.LrcParser
import com.jehutyx.apps.xpidermetal.data.ai.SileroVadInput
import com.jehutyx.apps.xpidermetal.data.lyrics.AudioTagLyricsHandler
import com.jehutyx.apps.xpidermetal.data.lyrics.EmbeddedTagInfo
import com.jehutyx.apps.xpidermetal.data.lyrics.TagNames
import org.jaudiotagger.audio.AudioFileIO
import org.jaudiotagger.tag.mp4.Mp4Tag
import org.jaudiotagger.tag.mp4.field.Mp4TagReverseDnsField
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class EmbeddedTagInfoTest {
    private val handler = AudioTagLyricsHandler()

    /** 0.2 s files made with ffmpeg, tagged with synced lyrics and ReplayGain -7.30 / -6.50 dB. */
    private fun fixture(name: String): File = File.createTempFile("tags", name.substring(name.lastIndexOf('.'))).apply {
        deleteOnExit()
        writeBytes(checkNotNull(EmbeddedTagInfoTest::class.java.getResourceAsStream("/audio/$name")).readBytes())
    }

    private fun readGainAndLyrics(file: File, format: AudioFormat) = handler.readTagInfo(file, format).copy(names = TagNames())

    @Test
    fun readsLyricsAndReplayGainOfEveryFormat() {
        val expected = EmbeddedTagInfo(LyricsKind.SYNCED, -7.3f, -6.5f)
        assertEquals(expected, readGainAndLyrics(fixture("tagged.mp3"), AudioFormat.MP3))
        assertEquals(expected, readGainAndLyrics(fixture("tagged.flac"), AudioFormat.FLAC))
        assertEquals(expected, readGainAndLyrics(fixture("tagged.ogg"), AudioFormat.OGG))
        assertEquals(expected, readGainAndLyrics(fixture("tagged.opus"), AudioFormat.OPUS))
    }

    @Test
    fun readsReplayGainOfM4a() {
        val file = fixture("tagged.m4a")
        AudioFileIO.read(file).apply {
            (tag as Mp4Tag).addField(Mp4TagReverseDnsField("com.apple.iTunes:replaygain_track_gain", "com.apple.iTunes", "replaygain_track_gain", "-7.30 dB"))
            commit()
        }
        assertEquals(EmbeddedTagInfo(LyricsKind.SYNCED, -7.3f, null), readGainAndLyrics(file, AudioFormat.M4A))
    }

    @Test
    fun damagedFilesHaveNoTags() {
        val file = File.createTempFile("tags", ".mp3").apply { deleteOnExit(); writeBytes(ByteArray(2000)) }
        assertEquals(EmbeddedTagInfo(), handler.readTagInfo(file, AudioFormat.MP3))
        assertEquals(EmbeddedTagInfo(), handler.readTagInfo(file, AudioFormat.OPUS))
    }

    @Test
    fun convertsOpusR128GainAndAcceptsCommaDecimals() {
        val info = EmbeddedTagInfo.of(null, listOf("R128_TRACK_GAIN" to "-2560", "replaygain_album_gain" to "+1,25 dB"))
        assertEquals(EmbeddedTagInfo(LyricsKind.NONE, -5f, 1.25f), info)
    }

    @Test
    fun combinesFileAndEmbeddedLyrics() {
        assertEquals(LyricsStatus.BOTH_SYNCED, LyricsStatus.of(LyricsKind.SYNCED, LyricsKind.SYNCED))
        assertEquals(LyricsStatus.SYNCED_EMBEDDED, LyricsStatus.of(LyricsKind.PLAIN, LyricsKind.SYNCED))
        assertEquals(LyricsStatus.PLAIN_LRC, LyricsStatus.of(LyricsKind.PLAIN, LyricsKind.PLAIN))
        assertEquals(LyricsStatus.NONE, LyricsStatus.of(LyricsKind.NONE, LyricsKind.NONE))
    }

    @Test
    fun positiveOffsetTagShowsLyricsEarlier() {
        val parsed = LrcParser.parse("[offset:+500]\n[00:10.00]Line\n[00:20.00]<00:20.00>Two <00:21.00>words", LyricsSourceType.LOCAL_LRC)
        assertEquals(listOf(9_500L, 19_500L), parsed.lines.map { it.timestampMs })
        assertEquals(listOf(19_500L, 20_500L), parsed.lines[1].words.map { it.timestampMs })
    }

    @Test
    fun vadWindowsCarryTheEndOfThePreviousFrame() {
        val samples = FloatArray(1024) { it + 1f }
        val first = SileroVadInput.window(samples, 0)
        val second = SileroVadInput.window(samples, 1)
        assertEquals(576, first.size)
        assertArrayEquals(FloatArray(64) + samples.copyOfRange(0, 512), first, 0f)
        assertArrayEquals(samples.copyOfRange(448, 1024), second, 0f)
    }

    @Test
    fun vadIsIgnoredWhenItFindsAlmostNoVoice() {
        fun probabilities(voicedPercent: Int) = FloatArray(100) { if (it < voicedPercent) 0.9f else 0.01f }
        assertFalse(SileroVadInput.foundEnoughVoice(FloatArray(0)))
        assertFalse(SileroVadInput.foundEnoughVoice(probabilities(2)))
        assertTrue(SileroVadInput.foundEnoughVoice(probabilities(28)))
    }

    @Test
    fun plainHttpIsOnlyLocal() {
        listOf("localhost", "192.168.1.50", "10.0.0.2", "172.20.1.1", "100.100.1.1", "nas", "pc.local", "::1", "fd00::1")
            .forEach { assertTrue(it, LocalNetwork.isLocalHost(it)) }
        listOf("example.com", "8.8.8.8", "172.32.0.1", "192.168.1.50.example.com", "fdroid.org", "2001:db8::1")
            .forEach { assertFalse(it, LocalNetwork.isLocalHost(it)) }
    }
}

package com.jehutyx.apps.xpidermetal

import com.jehutyx.apps.xpidermetal.data.youtube.YouTubeAudioQuality
import com.jehutyx.apps.xpidermetal.data.youtube.YouTubeVideoQuality
import com.jehutyx.apps.xpidermetal.data.youtube.YouTubeQuality
import com.jehutyx.apps.xpidermetal.core.util.TranslationText
import com.jehutyx.apps.xpidermetal.data.youtube.YouTubeFolder
import com.jehutyx.apps.xpidermetal.data.youtube.YouTubeKind
import com.jehutyx.apps.xpidermetal.data.youtube.YouTubeVideo
import com.jehutyx.apps.xpidermetal.data.youtube.YtDlp
import org.junit.Assert.assertEquals
import org.junit.Test

class YouTubeTest {
    private fun video(title: String, channel: String = "Channel") = YouTubeVideo("abcdefghijk", title, channel, 60, null)

    @Test
    fun `reads only the videos of a search`() {
        val found = YouTubeVideo.parseSearch(
            """{"entries":[
            {"id":"abcdefghijk","title":"One","channel":"Band","duration":61.0,"view_count":1234},
            {"id":"abcdefghijk","title":"Again"},
            {"id":"UCxxxxxxxxxxxxxxxxxxxxxx","title":"A channel"},
            {"id":"live_video1","title":"Live","uploader":"Other","duration":null}, null]}"""
        )
        assertEquals(
            listOf(
                YouTubeVideo("abcdefghijk", "One", "Band", 61, 1234),
                YouTubeVideo("live_video1", "Live", "Other", null, null)
            ),
            found
        )
        assertEquals(emptyList<YouTubeVideo>(), YouTubeVideo.parseSearch("{}"))
    }

    @Test
    fun `takes the artist and the song from the title`() {
        assertEquals("Band" to "Song", video("Band - Song (Official Video)").song())
        assertEquals("Band" to "Song", video("Band – Song [OFFICIAL LYRIC VIDEO] (HD)").song())
        assertEquals("Band" to "Song", video("Song", "Band - Topic").song())
        assertEquals("AC-DC" to "T.N.T.", video("AC-DC - T.N.T.").song())
    }

    @Test
    fun `the file has a name that any storage takes`() {
        assertEquals("Band - A_B.mp4", YouTubeFolder.fileName(video("Band - A/B"), YouTubeKind.VIDEO))
        val small = YouTubeQuality(YouTubeVideoQuality.P480, YouTubeAudioQuality.LOW)
        assertEquals("Band - Song (480p).mp4", YouTubeFolder.fileName(video("Band - Song"), YouTubeKind.VIDEO, small))
        assertEquals("Band - Song (48k).m4a", YouTubeFolder.fileName(video("Band - Song"), YouTubeKind.AUDIO, small))
    }

    @Test
    fun `explains an error without the rest of the output`() {
        assertEquals(
            "Video unavailable",
            YtDlp.messageOf("WARNING: old\nERROR: [youtube] abcdefghijk: Video unavailable\n")
        )
        assertEquals("", YtDlp.messageOf("Traceback"))
    }

    @Test
    fun findsTheVideoOfAPage() {
        assertEquals("AY5LRReFYus", YouTubeVideo.idOf("https://www.youtube.com/watch?v=AY5LRReFYus"))
        assertEquals("AY5LRReFYus", YouTubeVideo.idOf("https://www.youtube.com/watch?t=5&v=AY5LRReFYus&list=x"))
        assertEquals(null, YouTubeVideo.idOf("https://www.youtube.com/results?search_query=Opeth%20Harvest"))
        assertEquals(null, YouTubeVideo.idOf("https://www.youtube.com/watch?v=AY5LRReFYusTooLong"))
        listOf(
            "https://youtu.be/AY5LRReFYus?si=abc", "youtube.com/shorts/AY5LRReFYus", "https://m.youtube.com/watch?app=desktop&v=AY5LRReFYus",
            "https://music.youtube.com/watch?v=AY5LRReFYus&list=x", "Look: https://www.youtube.com/live/AY5LRReFYus"
        ).forEach { assertEquals(it, "AY5LRReFYus", YouTubeVideo.idOf(it)) }
        listOf("Opeth Harvest", "https://example.com/watch?v=AY5LRReFYus", "https://notyoutube.com/watch?v=AY5LRReFYus")
            .forEach { assertEquals(it, null, YouTubeVideo.idOf(it)) }
    }

    @Test
    fun preparesTheTitleOfASongToTranslateIt() {
        assertEquals("The man who sold the world", TranslationText.titleToTranslate("THE MAN WHO SOLD THE WORLD"))
        assertEquals("Starting Over", TranslationText.titleToTranslate("03 - Starting Over (Remastered 2010)"))
        assertEquals("Just Like Starting Over", TranslationText.titleToTranslate("(Just Like) Starting Over"))
        assertEquals("N.I.B.", TranslationText.titleToTranslate("N.I.B."))
    }

    @Test
    fun aVideoIsNamedLikeInYouTube() {
        assertEquals(360, YouTubeVideoQuality.linesOf(640, 272))
        assertEquals(1080, YouTubeVideoQuality.linesOf(1920, 1080))
        assertEquals(720, YouTubeVideoQuality.linesOf(720, 1280))
        assertEquals(480, YouTubeVideoQuality.linesOf(640, 480))
        assertEquals(0, YouTubeVideoQuality.linesOf(0, 0))
    }

    @Test
    fun theQualityOfASoundIsToldInRoundNumbers() {
        assertEquals(128, YouTubeAudioQuality.roundKbps(129_600))
        assertEquals(48, YouTubeAudioQuality.roundKbps(49_300))
        assertEquals(96, YouTubeAudioQuality.roundKbps(96_100))
    }
}

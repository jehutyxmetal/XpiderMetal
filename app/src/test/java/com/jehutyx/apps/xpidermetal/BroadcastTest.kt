package com.jehutyx.apps.xpidermetal

import com.jehutyx.apps.xpidermetal.data.broadcast.BroadcastOpml
import com.jehutyx.apps.xpidermetal.data.broadcast.EpisodePlace
import com.jehutyx.apps.xpidermetal.data.broadcast.IcyTitle
import com.jehutyx.apps.xpidermetal.data.broadcast.PodcastDirectory
import com.jehutyx.apps.xpidermetal.data.broadcast.PodcastFeed
import com.jehutyx.apps.xpidermetal.data.broadcast.RadioDirectory
import com.jehutyx.apps.xpidermetal.data.broadcast.StationDetails
import com.jehutyx.apps.xpidermetal.data.broadcast.StationLink
import com.jehutyx.apps.xpidermetal.data.broadcast.StationQuery
import com.jehutyx.apps.xpidermetal.data.db.PodcastEntity
import com.jehutyx.apps.xpidermetal.data.db.RadioStationEntity
import com.jehutyx.apps.xpidermetal.player.AutoMediaTree
import com.jehutyx.apps.xpidermetal.player.BroadcastId
import com.jehutyx.apps.xpidermetal.player.LastQueue
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class BroadcastTest {
    @Test
    fun aFeedIsReadWithItsEpisodesFromTheLastOne() {
        val feed = """<?xml version="1.0" encoding="UTF-8"?>
            <rss xmlns:itunes="http://www.itunes.com/dtds/podcast-1.0.dtd" xmlns:content="http://purl.org/rss/1.0/modules/content/"><channel>
            <title>Riffs &amp; Metal</title><itunes:author>Ñu</itunes:author><link>https://a/web</link><itunes:category text="Music"><itunes:category text="Interviews"/></itunes:category><itunes:image href="https://a/cover.jpg"/>
            <description><![CDATA[<p>One</p><p>Two <b>bold</b></p>]]></description>
            <item><title>Old</title><guid>1</guid><pubDate>Mon, 01 Jan 2024 10:00:00 GMT</pubDate><itunes:duration>1:02:03</itunes:duration>
              <enclosure url="https://a/1.mp3" type="audio/mpeg" length="1"/></item>
            <item><title><![CDATA[New & loud]]></title><guid>2</guid><pubDate>Tue, 2 Jan 2024 10:00 EST</pubDate><itunes:duration>90</itunes:duration>
              <itunes:image href="https://a/2.jpg"/><enclosure url="https://a/2.mp3?x=1&amp;y=2" type=""/></item>
            <item><title>A video</title><guid>3</guid><enclosure url="https://a/3.mp4" type="video/mp4"/></item>
            <item><title>Only text</title></item>
            </channel></rss>"""
        val content = PodcastFeed.parse("https://a/feed", feed.toByteArray(), nowMs = 5)
        assertEquals(listOf("Riffs & Metal", "Ñu", "https://a/cover.jpg", "One\nTwo bold"), content.podcast.run { listOf(title, author, coverUrl, description) })
        assertEquals(listOf("https://a/web", "Music, Interviews", null), content.run { listOf(homepage, categories, language) })
        assertEquals(listOf("New & loud", "Old"), content.episodes.map { it.title })
        assertEquals(listOf(90_000L, 3_723_000L), content.episodes.map { it.durationMs })
        assertEquals(listOf("https://a/2.mp3?x=1&y=2", "https://a/1.mp3"), content.episodes.map { it.audioUrl })
        assertEquals(listOf(1_704_207_600_000L, 1_704_103_200_000L), content.episodes.map { it.publishedAtMs })
        // The same ones the next time
        assertEquals(content.episodes.map { it.id }, PodcastFeed.parse("https://a/feed", feed.toByteArray(), 9).episodes.map { it.id })
        assertThrows(IOException::class.java) { PodcastFeed.parse("https://a", "<html><title>Page</title></html>".toByteArray(), 1) }
    }

    @Test
    fun theStationsAndPodcastsComeBackFromTheirFile() {
        val stations = listOf(
            RadioStationEntity("s1", "Rock & \"Metal\" <FM>", "http://a/1?x=1&y=2", "http://a/c.png", "metal,rock", "Chile", "CL", "MP3", 128, isFavorite = true, addedAtMs = 0),
            RadioStationEntity("own-1", "Mine", "http://a/2.m3u8", isHls = true, isOwn = true, addedAtMs = 0)
        )
        val podcasts = listOf(PodcastEntity("http://feed?a=1&b=2", "Riffs\nÑu", "Somebody", "http://f/c.png", isSubscribed = true, addedAtMs = 0))
        val read = BroadcastOpml.read(BroadcastOpml.write(BroadcastOpml.Content(stations, podcasts)).toByteArray())
        assertEquals(stations, read.stations.map { it.copy(addedAtMs = 0) })
        assertEquals(listOf("http://feed?a=1&b=2", "Riffs Ñu", "Somebody", "http://f/c.png"), read.podcasts.single().run { listOf(feedUrl, title, author, coverUrl) })
    }

    @Test
    fun theFilesOfOtherAppsAreRead() {
        val file = """<opml version="1.0"><body><outline text="Folder"><outline text="One" type="rss" xmlurl="https://a/feed"/></outline>
            <outline xmlUrl="https://b/feed"/><outline text="Bad" xmlUrl="file:///x"/><outline text="Page" type="link" url="https://c"/>
            <outline text="Live" type="audio" url="https://d/live"/></body></opml>""".toByteArray()
        val read = BroadcastOpml.read(file)
        assertEquals(listOf("One", "b"), read.podcasts.map { it.title })
        assertEquals(listOf("Live" to true), read.stations.map { it.name to it.isOwn })
        assertEquals(read.stations.map { it.id }, BroadcastOpml.read(file).stations.map { it.id })
        assertThrows(IOException::class.java) { BroadcastOpml.read("<html></html>".toByteArray()) }
    }

    @Test
    fun theDatesAndDurationsOfTheFeedsAreReadAsTheyCome() {
        val expected = 1_704_103_200_000L
        listOf("Mon, 01 Jan 2024 10:00:00 +0000", "Tue, 1 Jan 2024 10:00:00 GMT", "01 Jan 2024 05:00:00 -0500", "2024-01-01T10:00:00Z", "Mon, 1 Jan 2024 11:00:00 +01:00")
            .forEach { assertEquals(it, expected, PodcastFeed.dateOf(it)) }
        assertEquals(0L, PodcastFeed.dateOf("yesterday"))
        assertEquals(0L, PodcastFeed.dateOf(null))
        assertEquals(listOf(62_000L, 3_600_000L, 0L, 0L), listOf("1:02", "3600", "an hour", "").map(PodcastFeed::durationOf))
    }

    @Test
    fun theSongOfAStationIsCleaned() {
        assertEquals("Slayer - Raining Blood", IcyTitle.clean("  Slayer -  Raining Blood ", "Metal FM"))
        assertEquals("Metallica - One", IcyTitle.clean("Metallica - text=\"One\" song_spot=\"M\" MediaBaseId=\"0\"", "Metal FM"))
        assertEquals("Metallica - One", IcyTitle.clean("title=\"One\",artist=\"Metallica\",url=\"\"", "Metal FM"))
        assertNull(IcyTitle.clean("Shop - text=\"Buy\" song_spot=\"T\"", "Metal FM"))
        listOf(null, "", " - ", "Unknown", "metal fm", "https://metal.fm").forEach { assertNull(it, IcyTitle.clean(it, "Metal FM")) }
        assertEquals("AC/DC Thunderstruck", IcyTitle.searchText("AC/DC - Thunderstruck (Live) [Remastered]"))
    }

    @Test
    fun theAddressInsideAListIsFound() {
        assertEquals("http://b/stream", StationLink.firstOf("[playlist]\nNumberOfEntries=1\nFile1=http://b/stream\nTitle1=x", "http://a/x.pls"))
        assertEquals("http://b/stream", StationLink.firstOf("\uFEFF#EXTM3U\n#EXTINF:-1,x\n\nhttp://b/stream\nhttp://c", "http://a/x.m3u"))
        assertEquals("http://a/live/one", StationLink.firstOf("one", "http://a/live/x.m3u"))
        assertNull(StationLink.firstOf("#EXTM3U\n", "http://a/x.m3u"))
        assertTrue(StationLink.isHls("#EXTM3U\n#EXT-X-STREAM-INF:BANDWIDTH=1\na.m3u8"))
        assertFalse(StationLink.isHls("#EXTM3U\nhttp://b/stream"))
    }

    @Test
    fun theStationsOfTheDirectoryAreNotRepeated() {
        val body = """[{"stationuuid":"1","name":" Metal\n FM ","url":"http://a","url_resolved":"http://a/r","favicon":"","tags":"metal,rock,metal","country":"Mexico","countrycode":"mx","codec":"MP3","bitrate":128,"hls":0},
            {"stationuuid":"2","name":"Copy","url":"http://a","url_resolved":"http://a/r"},
            {"stationuuid":"3","name":"Hls","url":"https://b.m3u8","url_resolved":"","codec":"UNKNOWN","hls":1},
            {"stationuuid":"4","name":"Bad","url":"mms://x"}]"""
        val stations = RadioDirectory.parseStations(body)
        assertEquals(listOf("1", "3"), stations.map { it.id })
        stations[0].run { assertEquals(listOf("Metal FM", "http://a/r", null, "metal, rock", "MX", "MP3", 128, false), listOf(name, streamUrl, coverUrl, tags, countryCode, codec, bitrateKbps, isHls)) }
        assertEquals("" to true, stations[1].codec to stations[1].isHls)
        assertThrows(IOException::class.java) { RadioDirectory.parseStations("<html>") }
        assertEquals(
            StationDetails("http://m", state = null, languages = "German, English", clicks = 7, votes = 3),
            RadioDirectory.parseDetails("""[{"homepage":"http://m","state":"","language":"german,english","clickcount":7,"votes":3}]""")
        )
        assertNull(RadioDirectory.parseDetails("[]"))
        assertEquals(listOf("de1.api.radio-browser.info"), RadioDirectory.parseServers("""[{"name":"de1.api.radio-browser.info"},{"name":"evil.com"}]"""))
        val url = RadioDirectory.searchUrl("x.api.radio-browser.info", StationQuery(tag = "Heavy Metal", countryCode = "MX"), 60, 120)
        assertEquals(listOf("heavy metal", "MX", null, "clickcount", "120"), listOf("tag", "countrycode", "name", "order", "offset").map(url::queryParameter))
    }

    @Test
    fun onlyThePodcastsAboutMusicAreShownForAGenre() {
        val body = """{"results":[{"collectionName":"Riffs","artistName":"A","feedUrl":"https://f/1","artworkUrl600":"https://c","genreIds":["1310","26"]},
            {"collectionName":"Welding","feedUrl":"https://f/2","genreIds":["1304"]},{"collectionName":"No feed","genreIds":["1310"]}]}"""
        assertEquals(listOf("Riffs"), PodcastDirectory.parse(body, onlyMusic = true).map { it.title })
        assertEquals(listOf("Riffs", "Welding"), PodcastDirectory.parse(body, onlyMusic = false).map { it.title })
        fun entry(id: Int) = """{"id":{"label":"x","attributes":{"im:id":"$id"}}}"""
        assertEquals(listOf("7", "8"), PodcastDirectory.parseChart("""{"feed":{"entry":[${entry(7)},${entry(8)}]}}"""))
        assertEquals(listOf("7"), PodcastDirectory.parseChart("""{"feed":{"entry":${entry(7)}}}"""))
        assertEquals(emptyList<String>(), PodcastDirectory.parseChart("""{"feed":{}}"""))
    }

    @Test
    fun theLanguageOfAFeedIsReadFromItsBeginning() {
        fun languageOf(text: String) = PodcastFeed.languageOf(text.toByteArray())
        assertEquals("es", languageOf("<rss><channel><title>A</title><language>es-MX</language><item><tit"))
        assertEquals("es", languageOf("<channel><language>\n <![CDATA[ES]]></language>"))
        assertEquals("en", languageOf("<channel><dc:language>en_US</dc:language>"))
        // Three letters are another language, and what an episode says is not about the podcast
        assertNull(languageOf("<channel><language>est</language>"))
        assertNull(languageOf("<channel><item><language>es</language></item>"))
        assertNull(languageOf("<channel><langu"))
    }

    @Test
    fun theStationsInSpanishAreAskedForByTheirLanguage() {
        val url = RadioDirectory.searchUrl("x.api.radio-browser.info", StationQuery(tag = "metal", language = RadioDirectory.SPANISH), 60, 0)
        assertEquals(listOf("metal", "spanish", null), listOf("tag", "language", "countrycode").map(url::queryParameter))
    }

    @Test
    fun aBroadcastIsNeverTakenForASong() {
        listOf(BroadcastId.ofStation("12"), BroadcastId.ofEpisode("34")).forEach {
            assertTrue(BroadcastId.isBroadcast(it))
            assertNull(AutoMediaTree.extractTrackId(it))
        }
        assertFalse(BroadcastId.isBroadcast("track:12"))
        assertFalse(BroadcastId.isBroadcast(null))
    }

    @Test
    fun anEpisodeIsHeardAlmostAtItsEnd() {
        assertTrue(EpisodePlace.hasEnded(3_575_000, 3_600_000))
        assertFalse(EpisodePlace.hasEnded(3_500_000, 3_600_000))
        assertFalse(EpisodePlace.hasEnded(50_000, 60_000))
        assertFalse(EpisodePlace.hasEnded(50_000, 0))
    }

    @Test
    fun aSongIsAddedToTheQueueThatWaits() {
        val plain = LastQueue(listOf(1, 2, 3), 1, 0, isShuffled = false, repeatMode = 0)
        assertEquals(listOf(1L, 2L, 9L, 3L), plain.with(9, isNext = true).trackIds)
        assertEquals(listOf(1L, 2L, 3L, 9L), plain.with(9, isNext = false).trackIds)
        val shuffled = plain.copy(isShuffled = true, shuffleOrder = listOf(2, 1, 0))
        shuffled.with(9, isNext = true).run {
            assertEquals(listOf(3L, 2L, 9L, 1L), shuffleOrder.map(trackIds::get))
            assertEquals(1, index)
        }
        assertEquals(listOf(3L, 2L, 1L, 9L), shuffled.with(9, isNext = false).run { shuffleOrder.map(trackIds::get) })
    }
}

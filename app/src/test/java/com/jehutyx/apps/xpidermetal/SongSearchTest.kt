package com.jehutyx.apps.xpidermetal

import com.jehutyx.apps.xpidermetal.core.model.AudioFormat
import com.jehutyx.apps.xpidermetal.core.model.Track
import com.jehutyx.apps.xpidermetal.core.util.SongSearch
import org.junit.Assert.assertEquals
import org.junit.Test

class SongSearchTest {
    private fun track(id: Long, title: String, artist: String, album: String) = Track(
        id = id, contentUri = "", title = title, artist = artist, album = album, albumId = 1, albumArtUri = null, genre = "Metal",
        durationMs = 1, trackNumber = 1, year = 2000, folderPath = "Music", fileName = "$id.mp3", format = AudioFormat.MP3,
        bitrateKbps = 0, sizeBytes = 0, dateAddedSec = 0
    )

    private val search = SongSearch(
        listOf(
            track(1, "Overkill", "Motörhead", "Overkill"), track(2, "Ace of Spades", "Motörhead", "Ace of Spades"),
            track(3, "Playing the Ace", "Other", "Cards"), track(-4, "Číše Zla", "Asgard", "Ace")
        )
    )

    private fun ids(query: String) = search.find(query).map { it.id }

    @Test
    fun titlesGoFirst() = assertEquals(listOf(2L, 3L, -4L), ids("ace"))

    @Test
    fun ignoresAccentsCaseAndOrder() {
        assertEquals(listOf(-4L), ids("cise"))
        assertEquals(listOf(2L), ids(" MOTORHEAD  spades "))
    }

    @Test
    fun findsNothingWithoutWords() {
        assertEquals(emptyList<Long>(), ids("  "))
        assertEquals(emptyList<Long>(), ids("ace overkillx"))
    }
}

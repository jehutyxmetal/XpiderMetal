package com.jehutyx.apps.xpidermetal

import com.jehutyx.apps.xpidermetal.core.model.AudioFormat
import com.jehutyx.apps.xpidermetal.core.model.Track
import com.jehutyx.apps.xpidermetal.core.util.CollectionFavorites
import com.jehutyx.apps.xpidermetal.core.util.ListeningStats
import com.jehutyx.apps.xpidermetal.core.util.PlayCounter
import com.jehutyx.apps.xpidermetal.core.util.SimilarArtists
import com.jehutyx.apps.xpidermetal.core.util.TranslationText
import com.jehutyx.apps.xpidermetal.core.util.UnifiedLibrary
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ListeningStatsTest {
    private fun track(id: Long, artist: String = "A", genre: String = "Doom", album: String = "Al") = Track(
        id = id, contentUri = "", title = "T$id", artist = artist, album = album, albumId = album.hashCode().toLong(),
        albumArtUri = null, genre = genre, durationMs = 1000, trackNumber = 1, year = 2000, folderPath = "",
        fileName = "", format = AudioFormat.MP3, bitrateKbps = 0, sizeBytes = 0, dateAddedSec = 0
    )

    @Test
    fun aSongCountsOnceAfterHalfOfItOrThirtySeconds() {
        val counter = PlayCounter(PlayCounter.ENOUGH_MS)
        repeat(29) { assertFalse(counter.listen(1_000, 300_000)) }
        assertTrue(counter.listen(1_000, 300_000))
        assertFalse(counter.listen(60_000, 300_000))

        counter.reset()
        assertFalse(counter.listen(9_000, 20_000))
        assertTrue(counter.listen(1_000, 20_000))

        // Unknown while it loads
        counter.reset()
        assertFalse(counter.listen(29_000, -1))
        assertTrue(counter.listen(1_000, -1))
    }

    @Test
    fun theHistoryNeedsHalfOfTheSong() {
        val counter = PlayCounter()
        repeat(149) { assertFalse(counter.listen(1_000, 300_000)) }
        assertTrue(counter.listen(1_000, 300_000))
        assertFalse(counter.listen(150_000, 300_000))

        // Without a length there is no half
        counter.reset()
        assertFalse(counter.listen(600_000, -1))
        assertTrue(counter.listen(1_000, 300_000))
    }

    @Test
    fun ranksSongsAndArtistsAndFindsTheUnheard() {
        val stats = ListeningStats.of(
            listOf(track(1, "A"), track(2, "B"), track(3, "B"), track(4, "C")),
            // 99 is no longer in the library
            mapOf(1L to 3, 2L to 2, 3L to 2, 99L to 50),
            emptyMap()
        )
        assertEquals(7, stats.totalPlays)
        assertEquals(3, stats.playedSongs)
        assertEquals(2, stats.playedArtists)
        assertEquals(1L, stats.topTracks.first().first.id)
        assertEquals(listOf("B" to 4, "A" to 3), stats.topArtists.map { it.name to it.playCount })
        assertEquals(listOf(4L), stats.neverPlayed.map { it.id })
    }

    @Test
    fun aSongInBothPlacesIsTheSameSong() {
        val counts = mapOf(1L to 2, -1L to 3)
        val localIds = mapOf(-1L to 1L)
        assertEquals(5, ListeningStats.of(listOf(track(1)), counts, localIds).totalPlays)
        // Its folder was removed, so the library shows the one of Jellyfin
        assertEquals(5, ListeningStats.of(listOf(track(-1)), counts, localIds).totalPlays)
    }

    @Test
    fun similarArtistsAreThoseOfTheLibrary() {
        val library = listOf(
            track(1, "Opeth", "Prog"), track(2, "Katatonia", "Doom"), track(3, "Motörhead", "Rock"),
            track(4, "Pain of Salvation", "prog"), track(5, "Haken", "Prog"), track(6, "Haken", "Prog"), track(7, "Adele", "Pop")
        )
        val similar = SimilarArtists.find("Opeth", library, listOf("Opeth", "Motorhead", "Not Here", "Katatonia"))
        assertEquals(
            listOf("Motörhead" to true, "Katatonia" to true, "Haken" to false, "Pain of Salvation" to false),
            similar.map { it.artist.name to it.isRecommended }
        )
    }

    @Test
    fun aFavoriteAlbumIsStillKnownWithAnotherId() {
        val albums = UnifiedLibrary.albums(listOf(track(1, "A", album = "One"), track(2, "A", album = "Two")))
        val marked = CollectionFavorites(listOf(Triple(-5L, "one", "a")), listOf("A"))
        assertEquals(listOf("One"), marked.markAlbums(albums).filter { it.isFavorite }.map { it.name })
        assertTrue(marked.markArtists(UnifiedLibrary.artists(listOf(track(1, "A")))).single().isFavorite)
    }

    @Test
    fun translatesBySentencesAndKeepsTheParagraphs() = runBlocking {
        val seen = mutableListOf<String>()
        val result = TranslationText.mapSentences("One. Two, v1.5 of it! \"Three\"\n\n♪\nFour") { seen += it; it.uppercase() }
        assertEquals(listOf("One.", "Two, v1.5 of it!", "\"Three\"", "Four"), seen)
        assertEquals("ONE. TWO, V1.5 OF IT! \"THREE\"\n\n♪\nFOUR", result)
    }
}

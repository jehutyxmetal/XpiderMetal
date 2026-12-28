package com.jehutyx.apps.xpidermetal

import org.junit.Assert.assertFalse
import com.jehutyx.apps.xpidermetal.core.util.MissingInfo
import com.jehutyx.apps.xpidermetal.core.util.SongClue
import com.jehutyx.apps.xpidermetal.core.util.SongMatch
import com.jehutyx.apps.xpidermetal.data.tags.SongField
import com.jehutyx.apps.xpidermetal.data.tags.SongInfoSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MissingInfoTest {
    private val trooper = SongMatch("The Trooper (2015 Remaster)", "Iron Maiden", "Piece of Mind (2015 Remaster)", 252, "big", "small", "1983", "5", "Metal")

    private fun clue(fileName: String, folder: String = "Music", tags: Map<SongField, String> = emptyMap(), seconds: Int = 252) =
        SongClue.of(tags, fileName, folder, seconds * 1000L)

    @Test
    fun whatSaysNothingIsMissing() {
        val tags = mapOf(
            SongField.TITLE to "One", SongField.ARTIST to "<unknown>", SongField.ALBUM to " ",
            SongField.YEAR to "0", SongField.TRACK to "0/0", SongField.GENRE to "Metal"
        )
        assertEquals(setOf(MissingInfo.ARTIST, MissingInfo.ALBUM, MissingInfo.COVER, MissingInfo.YEAR, MissingInfo.TRACK), MissingInfo.of(tags, hasCover = false))
        val whole = tags + mapOf(SongField.ARTIST to "Metallica", SongField.ALBUM to "72 Seasons", SongField.YEAR to "2023-04-14", SongField.TRACK to "3/12")
        assertTrue(MissingInfo.of(whole, hasCover = true).isEmpty())
    }

    @Test
    fun theNameOfTheFileTellsWhichSongItIs() {
        clue("05 - Iron Maiden - The Trooper.mp3").let {
            assertEquals("The Trooper", it.title)
            assertEquals(listOf("Iron Maiden"), it.artists)
        }
        clue("Iron_Maiden - 05 - The_Trooper.flac").let {
            assertEquals("The Trooper", it.title)
            assertEquals("Iron Maiden", it.artists.first())
        }
        clue("05. The Trooper.mp3", "Music/Iron Maiden/1983 Piece of Mind").let {
            assertEquals("The Trooper", it.title)
            assertTrue("Iron Maiden" in it.artists)
        }
        // Numbers that belong to the name
        assertEquals("1916", clue("Motörhead - 1916.mp3").title)
        assertEquals("1349", clue("1349 - Sculptor of Flesh.mp3").artists.first())
    }

    @Test
    fun theTagsWinOverTheNameOfTheFile() {
        val clue = clue("Someone - Something.mp3", tags = mapOf(SongField.TITLE to "The Trooper", SongField.ARTIST to "Iron Maiden"))
        assertEquals("The Trooper", clue.title)
        assertEquals(listOf("Iron Maiden"), clue.artists)
    }

    @Test
    fun onlyTheSameSongIsSure() {
        assertEquals(SongMatch.Certainty.SURE, trooper.certainty(clue("Iron Maiden - The Trooper.mp3")))
        // Of whom is not known
        assertEquals(SongMatch.Certainty.MAYBE, trooper.certainty(clue("The Trooper.mp3")))
        // A live one, or another song
        assertEquals(SongMatch.Certainty.NONE, trooper.certainty(clue("Iron Maiden - The Trooper.mp3", seconds = 270)))
        assertEquals(SongMatch.Certainty.NONE, trooper.certainty(clue("Iron Maiden - Flight of Icarus.mp3")))
    }

    @Test
    fun whoseItIsAndHowItIsPlayedMatter() {
        val tagged = clue("x.mp3", tags = mapOf(SongField.TITLE to "The Trooper", SongField.ARTIST to "Sentenced"))
        assertEquals(SongMatch.Certainty.NONE, trooper.certainty(tagged))
        assertEquals(SongMatch.Certainty.MAYBE, trooper.copy(title = "The Trooper (Live)").certainty(clue("Iron Maiden - The Trooper.mp3")))
    }

    @Test
    fun aRemasterGetsItsFirstNames() {
        assertTrue(trooper.isRemaster)
        trooper.withoutRemaster().let {
            assertEquals("The Trooper", it.title)
            assertEquals("Piece of Mind", it.album)
        }
        assertEquals("Fast as a Shark (Live)", trooper.copy(title = "Fast as a Shark (Live) - 2011 Remaster").withoutRemaster().title)
        assertEquals("Remastered", trooper.copy(title = "Remastered").withoutRemaster().title)
    }

    @Test
    fun onlyWhatIsMissingIsFilled() {
        val clue = clue("Iron Maiden - The Trooper.mp3")
        assertEquals(
            mapOf(SongField.ALBUM to "Piece of Mind (2015 Remaster)", SongField.YEAR to "1983"),
            trooper.fill(setOf(MissingInfo.ALBUM, MissingInfo.YEAR, MissingInfo.COVER), clue)
        )
        // The number in one album is not the one in another
        val inAnother = clue("Iron Maiden - The Trooper.mp3", tags = mapOf(SongField.ALBUM to "Best of the Beast"))
        assertEquals(
            mapOf(SongField.GENRE to "Metal"),
            trooper.fill(setOf(MissingInfo.TRACK, MissingInfo.YEAR, MissingInfo.GENRE), inAnother)
        )
    }

    @Test
    fun theOneOfTheSameAlbumGoesFirst() {
        val inBest = trooper.copy(album = "Best of the Beast", durationSec = 254)
        val clue = clue("x.mp3", tags = mapOf(SongField.TITLE to "The Trooper", SongField.ARTIST to "Iron Maiden", SongField.ALBUM to "Best of the Beast"))
        assertEquals(inBest, SongMatch.best(listOf(trooper, inBest), clue)?.first)
        assertNull(SongMatch.best(listOf(trooper), clue("Iron Maiden - Aces High.mp3")))
    }

    @Test
    fun readsTheAnswersOfTheServers() {
        val deezer = SongInfoSource.parseDeezer(
            """{"data":[{"id":7,"title":"Hunderprest","duration":349,"artist":{"name":"Hellripper"},
               "album":{"id":9,"title":"Coronach","cover_medium":"m","cover_xl":"xl"}}]}"""
        ).single()
        assertEquals(SongMatch("Hunderprest", "Hellripper", "Coronach", 349, "xl", "m", songId = "7", albumId = "9"), deezer)
        assertTrue(runCatching { SongInfoSource.parseDeezer("""{"error":{"code":4}}""") }.isFailure)

        val iTunes = SongInfoSource.parseITunes(
            """{"results":[{"artistName":"Iron Maiden","collectionName":"Piece of Mind","trackName":"The Trooper","trackTimeMillis":252737,
               "artworkUrl100":"https://a/100x100bb.jpg","releaseDate":"1983-05-16T12:00:00Z","trackNumber":5,"primaryGenreName":"Metal"}]}"""
        ).single()
        assertEquals("https://a/1200x1200bb.jpg", iTunes.coverUrl)
        assertEquals(listOf("1983", "5", "Metal", "252"), listOf(iTunes.year, iTunes.track, iTunes.genre, iTunes.durationSec.toString()))

        assertEquals("Metal", SongInfoSource.parseGenre("""{"genres":{"data":[{"name":"Rock"},{"name":"Metal"}]}}"""))
        assertNull(SongInfoSource.parseGenre("{}"))
    }

    @Test
    fun theSongThatWasAskedForGoesFirstInTheResults() {
        fun match(title: String, artist: String, album: String, sec: Int) =
            SongMatch(title = title, artist = artist, album = album, durationSec = sec, coverUrl = "", thumbnailUrl = "")
        val asked = match("Left Hand Path", "Entombed", "Left Hand Path", 400)
        val results = SongMatch.ranked(
            listOf(
                match("Left Hand Path", "Somebody", "Tribute", 400), match("Drowned", "Entombed", "Left Hand Path", 240),
                match("Left Hand Path (Live)", "Entombed", "Monkey Puss", 430), asked, asked
            ),
            "entombed", "left hand path", 401
        )
        assertEquals(asked, results.first())
        assertEquals(4, results.size)
        assertEquals("Somebody", results.last().artist)
    }

    @Test
    fun aGenreIsNotReplacedByAnotherThatSaysLess() {
        assertTrue(SongMatch.isLessExact(SongField.GENRE, "Metal", "Atmospheric Black Metal"))
        assertFalse(SongMatch.isLessExact(SongField.GENRE, "Metal", ""))
        assertFalse(SongMatch.isLessExact(SongField.GENRE, "Death Metal", "Rock"))
        assertFalse(SongMatch.isLessExact(SongField.ALBUM, "Hits", "Greatest Hits"))
    }
}

package com.jehutyx.apps.xpidermetal

import com.jehutyx.apps.xpidermetal.core.model.AudioFormat
import com.jehutyx.apps.xpidermetal.core.model.Track
import com.jehutyx.apps.xpidermetal.core.util.FileMovePlanner
import com.jehutyx.apps.xpidermetal.core.util.FileNamePattern
import com.jehutyx.apps.xpidermetal.core.util.MoveProblem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FileMovePlannerTest {
    private fun track(
        id: Long, title: String = "T$id", artist: String = "Iotunn", album: String = "Kinship", year: Int = 2024,
        number: Int = id.toInt(), folder: String = "Music/In", file: String = "$id.mp3"
    ) = Track(
        id = id, contentUri = "", title = title, artist = artist, album = album, albumId = 1, albumArtUri = null, genre = "Metal",
        durationMs = 1, trackNumber = number, year = year, folderPath = folder, fileName = file, format = AudioFormat.MP3,
        bitrateKbps = 0, sizeBytes = 0, dateAddedSec = 0
    )

    private fun restructure(tracks: List<Track>, albumArtists: Map<Long, String> = emptyMap(), library: List<Track> = tracks) =
        FileMovePlanner.restructure(tracks, "Music", albumArtists, setOf("Unknown artist", "Unknown album"), "Various Artists", library)

    @Test
    fun makesNamesFromTheTags() {
        val song = track(1, title = "...And Justice/For {artist}", number = 1002)
        assertEquals("02. ...And Justice_For {artist}.mp3", FileNamePattern.fileName("{track}. {title}", song))
        assertEquals("2024 Iotunn - Kinship [Metal].mp3", FileNamePattern.fileName("{year} {artist} - {album} [{genre}]", song))
    }

    @Test
    fun leavesNoSeparatorsOfWhatIsMissing() {
        val song = track(1, title = "Song", artist = "Unknown artist", number = 0, year = 0)
        val unknown = setOf("Unknown artist")
        assertEquals("Song.mp3", FileNamePattern.fileName("{track}. {title}", song, unknown))
        assertEquals("Kinship - Song.mp3", FileNamePattern.fileName("{album} - {artist} - {title} ({year})", song, unknown))
        assertNull(FileNamePattern.fileName("{track}", song, unknown))
    }

    @Test
    fun aPatternHasToTellSongsApart() {
        assertTrue(FileNamePattern.EXAMPLES.all(FileNamePattern::isValid))
        listOf("", "{artist}", "{titel}", "{title", "{title} {other}").forEach { assertFalse(it, FileNamePattern.isValid(it)) }
    }

    @Test
    fun neverTakesTheNameOfAnotherFile() {
        val tracks = listOf(
            track(1, "Same", number = 1), track(2, "same", number = 2), track(3, "Fine"), track(4, "4"), track(5, "Old")
        )
        val other = track(9, file = "old.mp3")
        val moves = FileMovePlanner.rename(tracks, "{title}", tracks + other)
        assertEquals(
            listOf(null, MoveProblem.NAME_TAKEN, null, MoveProblem.UNCHANGED, MoveProblem.NAME_TAKEN),
            moves.map { it.problem }
        )
        assertEquals(listOf("Same.mp3", "2.mp3", "Fine.mp3", "4.mp3", "5.mp3"), moves.map { it.fileName })
    }

    @Test
    fun putsAlbumsInFoldersOfTheirArtist() {
        val tracks = listOf(track(1), track(2, year = 0), track(3, artist = "AC/DC", album = "Live.", year = 1992, folder = "Music/AC"))
        assertEquals(
            listOf("Music/Iotunn/2024 Kinship", "Music/Iotunn/2024 Kinship", "Music/AC_DC/1992 Live"),
            restructure(tracks).map { it.folderPath }
        )
        val there = track(4, folder = "Music/Iotunn/2024 Kinship")
        assertEquals(MoveProblem.UNCHANGED, restructure(listOf(there)).single().problem)
        assertEquals("Music/Iotunn/Kinship", restructure(listOf(track(5, year = 0))).single().folderPath)
    }

    @Test
    fun anAlbumStaysTogether() {
        val guests = listOf(track(1), track(2), track(3, artist = "Iotunn feat. X"))
        assertEquals(setOf("Music/Iotunn/2024 Kinship"), restructure(guests).map { it.folderPath }.toSet())
        val many = listOf(track(1, artist = "A"), track(2, artist = "B"), track(3, artist = "C"))
        assertEquals(setOf("Music/Various Artists/2024 Kinship"), restructure(many).map { it.folderPath }.toSet())
        assertEquals(setOf("Music/Tribute/2024 Kinship"), restructure(many, mapOf(1L to "Tribute")).map { it.folderPath }.toSet())
    }

    @Test
    fun songsWithoutTagsOrWithTheSameNameStay() {
        assertEquals(MoveProblem.MISSING_TAGS, restructure(listOf(track(1, album = "Unknown album"))).single().problem)
        assertEquals(MoveProblem.MISSING_TAGS, restructure(listOf(track(1, artist = "Unknown artist"))).single().problem)
        val copies = listOf(track(1, folder = "Music/A", file = "x.mp3"), track(2, folder = "Music/B", file = "X.mp3"))
        assertEquals(listOf(null, MoveProblem.NAME_TAKEN), restructure(copies).map { it.problem })
    }
}

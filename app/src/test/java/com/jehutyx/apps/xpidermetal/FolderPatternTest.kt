package com.jehutyx.apps.xpidermetal

import com.jehutyx.apps.xpidermetal.core.model.AudioFormat
import com.jehutyx.apps.xpidermetal.core.model.Track
import com.jehutyx.apps.xpidermetal.core.util.FolderPattern
import com.jehutyx.apps.xpidermetal.core.util.NameToken
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FolderPatternTest {
    private fun track(artist: String, album: String, year: Int = 0, genre: String = "") = Track(
        id = 0L, contentUri = "", title = "", artist = artist, album = album, albumId = 0L, albumArtUri = null, genre = genre, durationMs = 0L,
        trackNumber = 0, year = year, folderPath = "", fileName = "1.mp3", format = AudioFormat.MP3, bitrateKbps = 0, sizeBytes = 0L, dateAddedSec = 0L
    )

    private val album = mapOf(NameToken.ARTIST to "El artista", NameToken.YEAR to "2027", NameToken.ALBUM to "El Album")

    @Test
    fun `each separator is another folder`() {
        assertEquals(listOf("El artista", "2027 El Album"), FolderPattern.folders("{artist}/{year} {album}", album))
        assertEquals(listOf("El artista", "2027", "El Album"), FolderPattern.folders("{artist}/{year}/{album}", album))
        assertEquals(listOf("New name"), FolderPattern.folders("New name", album))
    }

    @Test
    fun `what is missing leaves neither an empty folder nor its separators`() {
        val noYear = album - NameToken.YEAR
        assertEquals(listOf("El artista", "El Album"), FolderPattern.folders("{artist}/{year}/{album}", noYear))
        assertEquals(listOf("El artista", "El Album"), FolderPattern.folders("{artist}/({year}) {album}", noYear))
        assertEquals(emptyList<String>(), FolderPattern.folders("{genre}", noYear))
    }

    @Test
    fun `a tag never makes a folder by itself`() {
        assertEquals(listOf("AC_DC", "Live"), FolderPattern.folders("{artist}/{album}", mapOf(NameToken.ARTIST to "AC/DC", NameToken.ALBUM to "Live")))
        assertTrue(FolderPattern.folders("../{album}", album).none { it.startsWith('.') })
    }

    @Test
    fun `only the tokens of a folder are valid`() {
        assertTrue(FolderPattern.isValid("{artist}/{year} {album}"))
        assertTrue(FolderPattern.isValid("Name"))
        assertFalse(FolderPattern.isValid("{title}"))
        assertFalse(FolderPattern.isValid("{artist"))
        assertFalse(FolderPattern.isValid(" / "))
    }

    @Test
    fun `common is what most of the songs say`() {
        val tracks = listOf(track("Kreator", "Coma of Souls", 1990, "Thrash"), track("Kreator", "Coma Of Souls", 1990, "Metal"), track("Kreator", "Coma of Souls"), track("Other", "Coma of Souls", 1990))
        assertEquals(mapOf(NameToken.ARTIST to "Kreator", NameToken.YEAR to "1990", NameToken.ALBUM to "Coma of Souls"), FolderPattern.common(tracks))
        assertEquals("Various", FolderPattern.common(tracks, List(4) { "Various" })[NameToken.ARTIST])
        assertEquals(emptyMap<NameToken, String>(), FolderPattern.common(emptyList()))
    }

    @Test
    fun `the folder of the artist is not repeated`() {
        assertEquals("Bandcamp/Kreator/1990 Coma", FolderPattern.target("Bandcamp", listOf("Kreator", "1990 Coma")))
        assertEquals("Bandcamp/Kreator/1990 Coma", FolderPattern.target("Bandcamp/Kreator", listOf("kreator", "1990 Coma")))
        assertEquals("Kreator/Kreator", FolderPattern.target("Kreator", listOf("Kreator")))
        assertEquals("Name", FolderPattern.target("", listOf("Name")))
    }
}

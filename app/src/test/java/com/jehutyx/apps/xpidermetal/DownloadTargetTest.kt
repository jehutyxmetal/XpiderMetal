package com.jehutyx.apps.xpidermetal

import com.jehutyx.apps.xpidermetal.core.model.AudioFormat
import com.jehutyx.apps.xpidermetal.data.download.DownloadTarget
import com.jehutyx.apps.xpidermetal.data.jellyfin.JellyfinSong
import org.junit.Assert.assertEquals
import org.junit.Test

class DownloadTargetTest {
    private fun song(id: String, artist: String = "Opeth", albumArtist: String? = "Opeth", album: String? = "Damnation", year: Int? = 2003, disc: Int? = 1) =
        JellyfinSong(id, "Song/$id", listOf(artist), albumArtist, album, albumId = "x", trackNumber = 3, disc = disc, year = year, container = "flac")

    private fun paths(vararg songs: JellyfinSong) =
        DownloadTarget.of(songs.toList(), emptyMap(), "Unknown artist", "Unknown album").values.map { "${it.folder}/${it.name}" }

    @Test
    fun goesToTheFolderOfTheAlbum() {
        assertEquals(listOf("Music/Jellyfin/Opeth/2003 Damnation/03. Song_a"), paths(song("a")))
        assertEquals(listOf("Music/Jellyfin/Opeth/Damnation/03. Song_a"), paths(song("a", year = null)))
        assertEquals(listOf("Music/Jellyfin/AC_DC/Unknown album/2-03. Song_a"), paths(song("a", "AC/DC", null, "", null, 2)))
    }

    @Test
    fun anAlbumIsNotSplit() {
        assertEquals(
            setOf("Music/Jellyfin/Various/2003 Damnation"),
            paths(song("a", "A", "Various"), song("b", "B", "Various", year = 2003), song("c", "C", null, year = 1999))
                .map { it.substringBeforeLast('/') }.toSet()
        )
    }

    @Test
    fun namesCanNotLeaveTheFolder() =
        assertEquals("Music/Jellyfin/_._x/_", paths(song("a", album = "..", albumArtist = "../x", year = null)).single().substringBeforeLast('/'))

    @Test
    fun keepsTheExtensionOfTheFile() {
        assertEquals("opus", DownloadTarget.extensionOf("attachment; filename=\"01. Song.opus\"; filename*=UTF-8''01.%20Song.opus", AudioFormat.OGG))
        assertEquals("flac", DownloadTarget.extensionOf(null, AudioFormat.FLAC))
        assertEquals("mp3", DownloadTarget.extensionOf("attachment; filename=\"x.exe\"", AudioFormat.MP3))
    }
}

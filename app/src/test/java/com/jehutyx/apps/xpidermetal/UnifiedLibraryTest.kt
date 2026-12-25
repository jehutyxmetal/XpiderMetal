package com.jehutyx.apps.xpidermetal

import com.jehutyx.apps.xpidermetal.core.model.AudioFormat
import com.jehutyx.apps.xpidermetal.core.model.JellyfinMatch
import com.jehutyx.apps.xpidermetal.core.model.LibrarySource
import com.jehutyx.apps.xpidermetal.core.model.Track
import com.jehutyx.apps.xpidermetal.core.util.JellyfinMedia
import com.jehutyx.apps.xpidermetal.core.util.UnifiedLibrary
import com.jehutyx.apps.xpidermetal.player.JellyfinStreaming
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UnifiedLibraryTest {

    private fun track(id: Long, albumId: Long, folder: String = "Music", match: JellyfinMatch = JellyfinMatch.NONE) = Track(
        id = id,
        contentUri = if (id < 0) JellyfinMedia.songUri("item$id", "flac", 900) else "content://media/$id",
        title = "T$id", artist = "A", album = "Album $albumId", albumId = albumId, albumArtUri = null, genre = "Metal",
        durationMs = 1000, trackNumber = 1, year = 1990, folderPath = if (id < 0) "" else folder, fileName = "",
        format = AudioFormat.FLAC, bitrateKbps = 900, sizeBytes = 1, dateAddedSec = 1, jellyfin = match
    )

    private val library = listOf(
        track(1, 10, match = JellyfinMatch.SAME), track(2, 10), track(3, 20, folder = "Old", match = JellyfinMatch.SAME),
        track(-1, -10), track(-2, -10), track(-3, -20), track(-4, -30)
    )
    private val copies = mapOf(1L to listOf(-1L), 3L to listOf(-3L))

    @Test
    fun aSongInBothPlacesAppearsOnceInOneAlbum() {
        val merged = UnifiedLibrary.merge(library, copies, emptySet())
        assertEquals(listOf(1L, 2L, 3L, -2L, -4L), merged.map { it.id })
        assertEquals(10L, merged.first { it.id == -2L }.albumId)

        val album = UnifiedLibrary.albums(merged).first { it.id == 10L }
        assertEquals(listOf(3, 2, 1), listOf(album.trackCount, album.jellyfinCount, album.remoteCount))
        assertEquals("Album 10", album.name)
    }

    @Test
    fun aRemovedFolderLeavesTheSongOfTheServer() {
        val merged = UnifiedLibrary.merge(library, copies, setOf("Old", ""))
        assertEquals(listOf(1L, 2L, -2L, -3L, -4L), merged.map { it.id })
    }

    @Test
    fun eachSourceShowsItsSongs() {
        val merged = UnifiedLibrary.merge(library, copies, emptySet())
        fun shown(source: LibrarySource) = merged.filter { UnifiedLibrary.matches(it, source) }.map { it.id }
        assertEquals(listOf(1L, 2L, 3L), shown(LibrarySource.LOCAL))
        assertEquals(listOf(1L, 3L, -2L, -4L), shown(LibrarySource.JELLYFIN))
        assertEquals(5, shown(LibrarySource.ALL).size)
    }

    @Test
    fun theFileOnThePhonePlaysInsteadOfTheServer() {
        val playing = UnifiedLibrary.playingLocally(track(-1, -10), track(1, 10))
        assertTrue(track(-1, -10).isStreamed)
        assertFalse(playing.isStreamed)
        assertEquals(-1L, playing.id)
    }

    @Test
    fun knowsWhatTheAppDownloaded() {
        val downloaded = track(1, 10, folder = "Music/Jellyfin/A/1990 Album")
        assertTrue(downloaded.isDownloaded)
        assertTrue(UnifiedLibrary.playingLocally(track(-1, -10), downloaded).isDownloaded)
        assertFalse(track(-1, -10).isDownloaded)
        assertFalse(track(1, 10, folder = "Music/Jellyfin live").isDownloaded)
    }

    @Test
    fun idsAreStableAndNegative() {
        val id = JellyfinMedia.trackId("0123456789abcdef0123456789abcdef")
        assertTrue(id < 0)
        assertEquals(id, JellyfinMedia.trackId("01234567-89ab-cdef-0123-456789abcdef"))
        assertTrue(JellyfinMedia.trackId("ffffffffffffffffffffffffffffffff") < 0)
    }

    @Test
    fun songAddressesAreReadBack() {
        val song = JellyfinMedia.parseSong(JellyfinMedia.songUri("abc", "FLAC", 901))
        assertEquals(JellyfinMedia.Song("abc", "flac", 901), song)
        assertNull(JellyfinMedia.parseSong(JellyfinMedia.imageUri("abc", "t")))
        assertNull(JellyfinMedia.parseSong("https://example.com/Audio/abc/stream"))
        assertFalse(JellyfinMedia.isRemote("https://jellyfin.invalid.example.com/"))
    }

    @Test
    fun onlyWhatNeedsItIsConverted() {
        fun kbps(container: String, bitrate: Int, limit: Int?, canConvert: Boolean = true, must: Boolean = false) =
            JellyfinStreaming.maxKbps(JellyfinMedia.Song("a", container, bitrate), canConvert, must, limit)
        assertNull(kbps("flac", 900, limit = null))
        assertEquals(192, kbps("flac", 900, limit = 192))
        assertNull(kbps("mp3", 128, limit = 192))
        assertEquals(192, kbps("mp3", 0, limit = 192))
        assertEquals(320, kbps("wma", 128, limit = null))
        assertEquals(128, kbps("ape", 900, limit = 128))
        assertEquals(320, kbps("m4a", 900, limit = null, must = true))
        assertNull(kbps("flac", 900, limit = 128, canConvert = false))
    }
}

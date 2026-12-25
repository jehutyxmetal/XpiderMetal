package com.jehutyx.apps.xpidermetal

import com.jehutyx.apps.xpidermetal.core.model.AudioFormat
import com.jehutyx.apps.xpidermetal.core.model.Track
import com.jehutyx.apps.xpidermetal.player.QueueSongs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class QueueSongsTest {
    private fun track(id: Long, title: String = "T$id") = Track(
        id = id, contentUri = "content://media/$id", title = title, artist = "A", album = "B", albumId = 1, albumArtUri = null,
        genre = "Metal", durationMs = 1000, trackNumber = 1, year = 1990, folderPath = "Music", fileName = "",
        format = AudioFormat.FLAC, bitrateKbps = 900, sizeBytes = 1, dateAddedSec = 1
    )

    private val library = listOf(1L, 2L, 3L).associateWith { track(it) }

    @Test
    fun `a whole queue keeps the places of the player`() {
        val songs = QueueSongs.of(listOf(3L, 1L, 3L), library::get)
        assertEquals(listOf(3L, 1L, 3L), songs.tracks.map { it.id })
        assertEquals(2, songs.indexOf(2))
        assertEquals(listOf(2, 0, 1), songs.orderOf(listOf(2, 0, 1)))
    }

    @Test
    fun `a song that is missing does not move the others`() {
        val songs = QueueSongs.of(listOf(1L, 99L, null, 2L, 3L), library::get)
        assertEquals(listOf(1L, 2L, 3L), songs.tracks.map { it.id })
        assertEquals(1, songs.indexOf(3))
        assertEquals(-1, songs.indexOf(1))
        assertEquals(3, songs.playerIndexOf(1))
        assertNull(songs.playerIndexOf(3))
        assertEquals(listOf(2, 0, 1), songs.orderOf(listOf(4, 1, 0, 2, 3)))
    }

    @Test
    fun `changes in the library reach the queue`() {
        val songs = QueueSongs.of(listOf(1L, 99L, 2L), library::get)
            .updatedWith(mapOf(1L to track(1, "New"), 99L to track(99)))
        assertEquals(listOf("New", "T99", "T2"), songs.tracks.map { it.title })
        assertEquals(2, songs.indexOf(2))
    }
}

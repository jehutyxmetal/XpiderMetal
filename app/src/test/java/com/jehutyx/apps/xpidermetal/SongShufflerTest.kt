package com.jehutyx.apps.xpidermetal

import com.jehutyx.apps.xpidermetal.core.model.ShuffleMethod
import com.jehutyx.apps.xpidermetal.core.util.ShuffleSong
import com.jehutyx.apps.xpidermetal.core.util.SongShuffler
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class SongShufflerTest {
    private val random = Random(13)
    private val library = (0 until 60).map { i ->
        ShuffleSong(i.toLong(), "Band ${i % 7}", albumId = i / 6L, trackNumber = i % 6 + 1, playCount = i % 4, isFavorite = i % 10 == 0)
    }

    @Test
    fun everyMethodPlaysEverythingOnceAfterTheCurrentSong() {
        ShuffleMethod.entries.forEach { method ->
            val order = SongShuffler.order(method, library, current = 8, random = random)
            assertEquals(method.name, 8, order.first())
            assertEquals(method.name, library.indices.toList(), order.sorted())
            assertEquals(0, SongShuffler.order(method, emptyList(), current = -1).size)
            assertEquals(listOf(0), SongShuffler.order(method, library.take(1), current = 0).toList())
        }
    }

    @Test
    fun artistsAreNotRepeatedInARowWhenItIsPossible() {
        // Half of the songs plus one are of the same artist: there is only one way to do it
        val tight = (0 until 21).map { ShuffleSong(it.toLong(), if (it < 11) "Big" else "Other $it") }
        repeat(200) {
            listOf(tight to -1, library to 3).forEach { (songs, current) ->
                val artists = SongShuffler.order(ShuffleMethod.SPREAD_ARTISTS, songs, current, random = random).map { songs[it].artist }
                assertTrue(artists.toString(), artists.zipWithNext().none { (a, b) -> a == b })
            }
        }
        val alone = tight.take(11)
        assertEquals(11, SongShuffler.order(ShuffleMethod.SPREAD_ARTISTS, alone, -1, random = random).size)
    }

    @Test
    fun albumsStayWholeAndTheCurrentOneGoesOn() {
        // The third song of the album 1
        val order = SongShuffler.order(ShuffleMethod.ALBUMS, library, current = 8, random = random).toList()
        assertEquals(listOf(8, 9, 10, 11), order.take(4))
        assertEquals(listOf(6, 7), order.takeLast(2))
        order.drop(4).dropLast(2).chunked(6).forEach { album -> assertEquals((album.first() until album.first() + 6).toList(), album) }
        repeat(50) {
            val first = library[SongShuffler.firstIndex(ShuffleMethod.ALBUMS, library, avoid = 6L, heard = emptySet(), random = random)]
            assertEquals(1, first.trackNumber)
            assertNotEquals(1L, first.albumId)
        }
    }

    @Test
    fun theLeastPlayedGoFirst() {
        val counts = SongShuffler.order(ShuffleMethod.LEAST_PLAYED, library, -1, random = random).map { library[it].playCount }
        assertEquals(counts.sorted(), counts)
    }

    @Test
    fun favoritesComeUpSooner() {
        val places = (0 until 300).flatMap {
            SongShuffler.order(ShuffleMethod.FAVORITES, library, -1, random = random).withIndex().filter { library[it.value].isFavorite }.map { it.index }
        }
        assertTrue(places.average() < library.size / 3.0)
    }
}

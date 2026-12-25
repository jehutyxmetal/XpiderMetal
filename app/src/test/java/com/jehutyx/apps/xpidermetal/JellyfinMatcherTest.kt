package com.jehutyx.apps.xpidermetal

import com.jehutyx.apps.xpidermetal.core.model.JellyfinMatch
import com.jehutyx.apps.xpidermetal.core.model.JellyfinMatch.NONE
import com.jehutyx.apps.xpidermetal.core.model.JellyfinMatch.POSSIBLE
import com.jehutyx.apps.xpidermetal.core.model.JellyfinMatch.SAME
import com.jehutyx.apps.xpidermetal.core.util.EncodingRepair
import com.jehutyx.apps.xpidermetal.core.util.JellyfinMatcher
import com.jehutyx.apps.xpidermetal.core.util.SongIdentity
import org.junit.Assert.assertEquals
import org.junit.Test

class JellyfinMatcherTest {

    private fun song(
        title: String, artist: String = "Death", album: String = "Human", track: Int = 1, seconds: Int = 200
    ) = SongIdentity(title, listOf(artist), album, track, seconds * 1000L)

    private fun match(local: SongIdentity, vararg library: SongIdentity): JellyfinMatch =
        JellyfinMatcher(library.toList()).match(local).match

    @Test
    fun theSameSongWithOtherTagsIsFound() {
        val local = song("01 - Flattening of Emotions (Remastered 2011)", album = "Human (Deluxe Edition)", seconds = 268)
        assertEquals(SAME, match(local, song("Flattening Of Emotions", seconds = 264)))
        assertEquals(SAME, match(song("Ace of Spades", "Motörhead"), song("Ace Of Spades", "Motorhead")))
        assertEquals(SAME, match(song("X", "Death feat. Guest"), song("X", "Death")))
        assertEquals(SAME, match(song("X", "Death; Guest"), SongIdentity("X", listOf("Guest", "Death"), "Human", 1, 0)))
    }

    @Test
    fun otherSongsAreNotFound() {
        assertEquals(NONE, match(song("Zero")))
        assertEquals(NONE, match(song("Zero"), song("One", track = 2)))
        assertEquals(NONE, match(song("Intro"), song("Intro", artist = "Slayer")))
        assertEquals(NONE, match(song("Intro", seconds = 60), song("Intro", album = "Symbolic", seconds = 90)))
    }

    @Test
    fun anotherVersionIsNotTheSameSong() {
        val studio = song("Zombie Ritual", album = "Scream Bloody Gore", seconds = 275)
        assertEquals(NONE, match(studio, song("Zombie Ritual (Live)", album = "Live in L.A.", seconds = 275)))
        assertEquals(NONE, match(studio, song("Zombie Ritual - Demo 1986", album = "Scream Bloody Gore", track = 15, seconds = 275)))
        assertEquals(POSSIBLE, match(studio, song("Zombie Ritual", album = "Scream Bloody Gore (Live)", seconds = 275)))
        // Only one of them tells in the title what the album already says
        assertEquals(
            SAME,
            match(song("Zombie Ritual (Live)", album = "Live in L.A.", track = 4), song("Zombie Ritual", album = "Live in L.A.", track = 4))
        )
    }

    @Test
    fun doubtsAreOnlyPossible() {
        val local = song("Lack of Comprehension", seconds = 221)
        assertEquals(POSSIBLE, match(local, song("Lack of Comprehension", album = "Fate: The Best of Death", seconds = 222)))
        assertEquals(POSSIBLE, match(local, song("Lack of Comprehension", seconds = 300)))
        assertEquals(POSSIBLE, match(local, song("Lack of Comprehesion", seconds = 221)))
        // The certain one wins, wherever it is
        assertEquals(SAME, match(local, song("Lack of Comprehension", album = "Fate", seconds = 221), local))
    }

    @Test
    fun everyCopyInTheLibraryIsFound() {
        val local = song("Zero")
        val result = JellyfinMatcher(listOf(local, song("One", track = 2), local, song("Zero", album = "Best of"))).match(local)
        assertEquals(listOf(0, 2), result.same)
    }

    @Test
    fun damagedTitlesAreRepaired() {
        for (original in listOf("Svěcený Oheň", "Číše Zla", "Posel Šílenství", "Nesmíš Se Dát")) {
            val damaged = original.toByteArray().joinToString("") { byte ->
                val undefined = byte.toInt() and 0xFF in setOf(0x81, 0x8D, 0x8F, 0x90, 0x9D)
                if (undefined) (byte.toInt() and 0xFF).toChar().toString() else String(byteArrayOf(byte), charset("windows-1252"))
            }
            assertEquals(original, EncodingRepair.repair(damaged))
            assertEquals(SAME, match(song(damaged, "Asgard"), song(original, "Asgard")))
        }
        for (fine in listOf("Motörhead", "Tomás De Torquemada", "Svěcený Oheň", "Ænima", "人間椅子", "What?", "Où – là…")) {
            assertEquals(fine, EncodingRepair.repair(fine))
        }
    }

    @Test
    fun aLargeLibraryIsMatchedQuickly() {
        val library = (1..20_000).map { song("Song number $it (Remastered)", "Artist ${it % 500}", "Album ${it % 2000}", it % 12 + 1) }
        val start = System.nanoTime()
        val matcher = JellyfinMatcher(library)
        assertEquals(5_000, library.take(5_000).count { matcher.match(it).match == SAME })
        println("20000 songs: ${(System.nanoTime() - start) / 1_000_000} ms")
    }
}

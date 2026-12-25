package com.jehutyx.apps.xpidermetal

import com.jehutyx.apps.xpidermetal.core.audio.SongFeatures
import com.jehutyx.apps.xpidermetal.core.model.AudioFormat
import com.jehutyx.apps.xpidermetal.core.model.Track
import com.jehutyx.apps.xpidermetal.core.util.ListeningDays
import com.jehutyx.apps.xpidermetal.core.util.Mood
import com.jehutyx.apps.xpidermetal.core.util.MoodAnalyzer
import com.jehutyx.apps.xpidermetal.data.ai.MoodAiService
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.Locale
import kotlin.random.Random

class MoodTest {
    private fun track(id: Long, genre: String, artist: String = "A$id") = Track(
        id = id, contentUri = "content://private/$id", title = "T$id", artist = artist, album = "Al", albumId = 1,
        albumArtUri = null, genre = genre, durationMs = 1000, trackNumber = 1, year = 2000, folderPath = "Music/Secret",
        fileName = "", format = AudioFormat.MP3, bitrateKbps = 0, sizeBytes = 0, dateAddedSec = 0
    )

    private fun sound(bpm: Float, energy: Float, brightness: Float = 0.5f) = SongFeatures(bpm, energy, brightness, 0, 1000, null, null)

    @Test
    fun genresHaveAMood() {
        fun mood(genre: String) = MoodAnalyzer.ofGenre(genre)?.strongest
        assertEquals(Mood.RAGE, mood("Brutal Death Metal"))
        assertEquals(Mood.DARK, mood("Black Metal"))
        assertEquals(Mood.MELANCHOLY, mood("Doom Metal"))
        assertEquals(Mood.EPIC, mood("Symphonic Power Metal"))
        assertEquals(Mood.ENERGY, mood("Hard Rock"))
        assertEquals(Mood.ENERGY, mood("Metal"))
        assertEquals(Mood.PARTY, mood("Latin Pop"))
        assertEquals(Mood.CALM, mood("Ambient"))
        assertNull(mood("Género desconocido"))
        // Not the rap in it
        assertNull(mood("Therapy"))
    }

    @Test
    fun theSoundTellsABalladFromAFastSong() {
        val slow = MoodAnalyzer.of(track(1, "Heavy Metal"), sound(70f, 0.15f))!!
        val fast = MoodAnalyzer.of(track(1, "Heavy Metal"), sound(180f, 0.95f))!!
        assertTrue(slow[Mood.CALM] + slow[Mood.MELANCHOLY] > 0.3f)
        assertTrue(fast[Mood.RAGE] > slow[Mood.RAGE] + 0.1f)
        assertEquals(1f, Mood.entries.map { fast[it] }.sum(), 0.001f)
    }

    @Test
    fun theMostRecentSongsCountMore() {
        val doom = (1L..15L).map { track(it, "Doom Metal") }
        val power = (16L..30L).map { track(it, "Power Metal") }
        assertEquals(Mood.MELANCHOLY, MoodAnalyzer.ofRecent(doom + power, emptyMap())!!.strongest)
        assertEquals(Mood.EPIC, MoodAnalyzer.ofRecent(power + doom, emptyMap())!!.strongest)
        // After the thirtieth none counts
        val old = (31L..99L).map { track(it, "Ambient") }
        assertEquals(Mood.EPIC, MoodAnalyzer.ofRecent(power + power + old, emptyMap())!!.strongest)
        assertNull(MoodAnalyzer.ofRecent(emptyList(), emptyMap()))
        assertNull(MoodAnalyzer.ofRecent(listOf(track(1, "?")), emptyMap()))
    }

    @Test
    fun thePlaylistHasTheMoodAndSeveralArtists() {
        val library = (1L..60L).map { track(it, "Death Metal", artist = "Death${it % 12}") } +
            (61L..200L).map { track(it, "Ambient") }
        val playlist = MoodAnalyzer.playlist(Mood.RAGE, library, library.take(5), emptyMap(), Random(3))
        assertEquals(MoodAnalyzer.PLAYLIST_SONGS, playlist.size)
        assertTrue(playlist.all { it.genre == "Death Metal" })
        assertTrue(playlist.groupingBy { it.artist }.eachCount().values.all { it <= 4 })
        assertEquals(playlist.size, playlist.distinct().size)
    }

    @Test
    fun eachDayHasItsSongsOnce() {
        val zone = ZoneId.of("America/Mexico_City")
        fun at(day: Int, hour: Int) = LocalDateTime.of(2026, 12, day, hour, 30).atZone(zone).toInstant().toEpochMilli()
        val days = ListeningDays.of(listOf(1L to at(20, 23), 2L to at(20, 9), 1L to at(20, 8), 3L to at(21, 0)), zone)
        assertEquals(
            mapOf(LocalDate.of(2026, 12, 20) to listOf(1L, 2L), LocalDate.of(2026, 12, 21) to listOf(3L)), days
        )
    }

    @Test
    fun geminiOnlyGetsWhatTheUserWasTold() {
        val body = MoodAiService.requestBody(listOf(track(7, "Doom Metal")), Locale("es"))
        assertTrue("T7 | A7 | Doom Metal" in body)
        assertTrue("Spanish" in body)
        assertFalse("Secret" in body)
        assertFalse("content:" in body)
    }

    @Test
    fun readsTheAnswerOfGemini() {
        fun answer(text: String) = """{"candidates":[{"content":{"parts":[{"text":"$text"}]}}]}"""
        val mood = MoodAiService.parse(answer("""{\"mood\":\"EPIC\",\"reason\":\"Vas a la batalla.\"}"""))!!
        assertEquals(Mood.EPIC, mood.mood)
        assertEquals("Vas a la batalla.", mood.reason)
        assertNull(MoodAiService.parse(answer("""{\"mood\":\"HUNGRY\",\"reason\":\"x\"}""")))
        assertNull(MoodAiService.parse("""{"candidates":[]}"""))
        assertNull(MoodAiService.parse("oops"))
    }
}

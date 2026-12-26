package com.jehutyx.apps.xpidermetal

import com.jehutyx.apps.xpidermetal.core.model.AudioFormat
import com.jehutyx.apps.xpidermetal.core.model.LrcLine
import com.jehutyx.apps.xpidermetal.core.model.Track
import com.jehutyx.apps.xpidermetal.core.util.LrcFile
import com.jehutyx.apps.xpidermetal.core.util.Mood
import com.jehutyx.apps.xpidermetal.core.util.TagSuggestions
import com.jehutyx.apps.xpidermetal.core.util.VisComments
import com.jehutyx.apps.xpidermetal.core.util.VisProfile
import com.jehutyx.apps.xpidermetal.core.util.VisTheme
import com.jehutyx.apps.xpidermetal.data.tags.SongField
import com.jehutyx.apps.xpidermetal.player.SleepNotice
import com.jehutyx.apps.xpidermetal.player.SleepTimerState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SongTextsTest {
    private fun track(id: Long, title: String = "T$id", artist: String = "Mercyful Fate", album: String = "Melissa", genre: String = "Heavy Metal", year: Int = 1983) = Track(
        id = id, contentUri = "content://$id", title = title, artist = artist, album = album, albumId = 1, albumArtUri = null, genre = genre,
        durationMs = 185_000, trackNumber = 1, year = year, folderPath = "Music", fileName = "$id.mp3", format = AudioFormat.entries.first(),
        bitrateKbps = 320, sizeBytes = 1, dateAddedSec = 1
    )

    // ---- .lrc files ----

    @Test
    fun `a shared file is read back the same`() {
        val lines = listOf(LrcLine(1_000, "Ángel"), LrcLine(62_500, "Second"))
        val text = LrcFile.of(track(1), lines)
        assertTrue(text, text.startsWith("[ti:T1]\n[ar:Mercyful Fate]\n[al:Melissa]\n"))
        assertEquals(lines, LrcFile.read(text.toByteArray()))
    }

    @Test
    fun `reads any encoding`() {
        val text = "[00:01.00]Canción"
        val bom = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte())
        listOf(
            text.toByteArray(), bom + text.toByteArray(), text.toByteArray(charset("windows-1252")),
            byteArrayOf(0xFF.toByte(), 0xFE.toByte()) + text.toByteArray(Charsets.UTF_16LE)
        ).forEach { assertEquals(listOf(LrcLine(1_000, "Canción")), LrcFile.read(it)) }
    }

    @Test
    fun `what has no lyrics is refused`() {
        assertNull(LrcFile.read(ByteArray(0)))
        assertNull(LrcFile.read(byteArrayOf(0x49, 0x44, 0x33, 0, 0, 1)))
        assertNull(LrcFile.read("[ti:Only a title]\n[ar:Nobody]".toByteArray()))
        assertNull(LrcFile.read(ByteArray(LrcFile.MAX_BYTES + 1) { 'a'.code.toByte() }))
    }

    @Test
    fun `the name of the file has nothing that Android refuses`() {
        assertEquals("AC DC - What .lrc", LrcFile.nameFor(track(1, title = "What?", artist = "AC/DC")).replace("What.lrc", "What .lrc"))
        assertFalse(LrcFile.nameFor(track(1, title = "a/../b")).contains('/'))
    }

    // ---- Suggestions of tags ----

    private val library = TagSuggestions(
        listOf(track(1), track(2), track(3, artist = "Motörhead", album = "Bomber", year = 1979), track(4, artist = "King Diamond", album = "Abigail", year = 1987))
    )

    @Test
    fun `suggests what goes on like it is written`() {
        assertEquals(listOf("Motörhead"), library.of(SongField.ARTIST, mapOf(SongField.ARTIST to "motor")))
        assertEquals(listOf("King Diamond"), library.of(SongField.ARTIST, mapOf(SongField.ARTIST to "dia")))
        assertEquals(emptyList<String>(), library.of(SongField.ARTIST, mapOf(SongField.ARTIST to "Motörhead")))
        assertEquals(emptyList<String>(), library.of(SongField.ARTIST, emptyMap()))
        assertEquals(emptyList<String>(), library.of(SongField.TITLE, mapOf(SongField.TITLE to "T")))
    }

    @Test
    fun `the albums are those of the artist`() {
        assertEquals(listOf("Melissa"), library.of(SongField.ALBUM, mapOf(SongField.ARTIST to "mercyful fate")))
    }

    @Test
    fun `an album only fills in what is blank`() {
        val found = library.ofAlbum("Melissa", mapOf(SongField.ARTIST to "Mercyful Fate", SongField.GENRE to "Mine"))
        assertEquals(mapOf(SongField.YEAR to "1983"), found)
    }

    // ---- Comments of the Very Important Songs ----

    @Test
    fun `comments tell what the songs mean`() {
        val comments = VisComments.of(mapOf(1L to "Me recuerda a mi papá", 2L to "My father loved it"))
        assertTrue(comments.topThemes.toString(), VisTheme.FAMILY in comments.topThemes)
        assertEquals(2, comments.count)
    }

    @Test
    fun `comments change the profile, and those of other songs don't`() {
        val songs = listOf(track(1), track(2), track(3))
        fun profile(comments: Map<Long, String>) = VisProfile.of(songs, emptyMap(), null, 2026, comments)!!
        val sad = profile(songs.associate { it.id to "Me pone muy triste, lloro cuando la escucho" })
        assertEquals(3, sad.commented)
        assertNotNull(sad.traits)
        assertTrue(sad.mood == Mood.MELANCHOLY || sad.second == Mood.MELANCHOLY)
        assertEquals(profile(emptyMap()), profile(mapOf(99L to "Me pone triste")))
    }

    // ---- Notification of the sleep timer ----

    @Test
    fun `the notification is only renewed when it says something else`() {
        val state = SleepTimerState(remainingMs = 60_000, totalMs = 60_000)
        val notice = SleepNotice.of(state, nowMs = 0)!!
        assertTrue(SleepNotice.of(state.copy(remainingMs = 50_000), nowMs = 10_000)!!.isLike(notice))
        assertFalse(SleepNotice.of(state, nowMs = 10_000)!!.isLike(notice))
        assertFalse(notice.isLike(null))
        assertNull(SleepNotice.of(SleepTimerState(), nowMs = 0))
    }
}

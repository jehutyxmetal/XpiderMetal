package com.jehutyx.apps.xpidermetal

import com.jehutyx.apps.xpidermetal.core.model.AudioFormat
import com.jehutyx.apps.xpidermetal.core.model.FolderPlace
import com.jehutyx.apps.xpidermetal.core.model.Track
import com.jehutyx.apps.xpidermetal.core.util.FileNameTags
import com.jehutyx.apps.xpidermetal.core.util.FolderVisibility
import com.jehutyx.apps.xpidermetal.core.util.MoveLayout
import com.jehutyx.apps.xpidermetal.core.util.NewFile
import com.jehutyx.apps.xpidermetal.core.util.NewFolder
import com.jehutyx.apps.xpidermetal.core.util.NewMusic
import com.jehutyx.apps.xpidermetal.core.util.UnifiedLibrary
import com.jehutyx.apps.xpidermetal.data.tags.SongField
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NewMusicTest {
    private fun file(path: String): NewFile {
        val folder = path.substringBeforeLast('/', "")
        return NewFile(path, folder, folder, path.substringAfterLast('/'))
    }

    private fun track(title: String, artist: String, album: String, number: Int = 0, year: Int = 0, folder: String = "", id: Long = 0L) = Track(
        id = id, contentUri = "", title = title, artist = artist, album = album, albumId = 0L, albumArtUri = null, genre = "", durationMs = 0L,
        trackNumber = number, year = year, folderPath = folder, fileName = "$title.mp3", format = AudioFormat.MP3, bitrateKbps = 0, sizeBytes = 0L, dateAddedSec = 0L
    )

    @Test
    fun `the name of a file says what song it is`() {
        val whole = mapOf(SongField.ARTIST to "Kreator", SongField.ALBUM to "Coma of Souls", SongField.TRACK to "3", SongField.TITLE to "People of the Lie")
        assertEquals(whole, FileNameTags.guess("Kreator - Coma of Souls - 03 - People of the Lie.flac"))
        assertEquals(mapOf(SongField.TRACK to "3", SongField.TITLE to "People of the Lie"), FileNameTags.guess("03. People of the Lie.mp3"))
        assertEquals(mapOf(SongField.TRACK to "3", SongField.TITLE to "People of the Lie"), FileNameTags.guess("03-People_of_the_Lie.mp3"))
        assertEquals(mapOf(SongField.TRACK to "3", SongField.TITLE to "People of the Lie"), FileNameTags.guess("03 People of the Lie.mp3"))
        assertEquals(mapOf(SongField.ARTIST to "Anti-Flag", SongField.TITLE to "Turncoat"), FileNameTags.guess("Anti-Flag - Turncoat.mp3"))
        assertEquals(emptyMap<SongField, String>(), FileNameTags.guess("Turncoat.mp3"))
        assertEquals(emptyMap<SongField, String>(), FileNameTags.read("{track}. {title}", "Kreator - Betrayer.mp3"))
    }

    @Test
    fun `a free name is found`() {
        assertEquals("a.mp3", NewMusic.freeName("a.mp3", setOf("b.mp3")))
        assertEquals("A (3).mp3", NewMusic.freeName("A.mp3", setOf("a.mp3", "a (2).mp3")))
    }

    @Test
    fun `songs go to the folder of their album and those without tags stay`() {
        val songs = listOf("x/1.mp3", "x/2.mp3", "3.mp3").map(::file)
        val tracks = mapOf(
            "x/1.mp3" to track("One", "Kreator", "Pleasure to Kill", 1, 1986),
            "x/2.mp3" to track("Two", "Kreator", "Pleasure to Kill", 2, 1986),
            "3.mp3" to track("", "", "")
        )
        val plan = NewMusic.plan(songs, MoveLayout.ARTIST_ALBUM, tracks, emptyMap(), setOf("Unknown"), "Various")
        assertEquals(listOf("x/1.mp3", "x/2.mp3"), plan.moves.map { it.file.id })
        assertEquals(listOf("Kreator/1986 Pleasure to Kill"), plan.moves.map { it.folder }.distinct())
        assertEquals(listOf("3.mp3"), plan.missingTags.map { it.id })
        val same = NewMusic.plan(songs, MoveLayout.AS_IT_IS, emptyMap(), emptyMap(), emptySet(), "")
        assertEquals(listOf("x", "x", ""), same.moves.map { it.folder })
    }

    @Test
    fun `two songs that would have the same name don't go together`() {
        val songs = listOf("x/1.mp3", "y/1.mp3").map(::file)
        val tracks = songs.associate { it.id to track("One", "Kreator", "Endorama") }
        val plan = NewMusic.plan(songs, MoveLayout.ARTIST_ALBUM, tracks, emptyMap(), emptySet(), "")
        assertEquals(2, plan.moves.size + plan.clashing.size)
        assertTrue(plan.moves.size <= 1)
    }

    @Test
    fun `the cover goes only when all its album has gone`() {
        val all = listOf("x/1.mp3", "x/2.mp3", "x/cover.jpg", "x/Scans/back.jpg", "x/notes.txt", "loose.jpg").map(::file)
        assertEquals(emptyList<Any>(), NewMusic.companions(all, mapOf("x/1.mp3" to "A/B"), MoveLayout.ARTIST_ALBUM))
        val moved = mapOf("x/1.mp3" to "A/B", "x/2.mp3" to "A/B")
        assertEquals(mapOf("x/cover.jpg" to "A/B", "x/Scans/back.jpg" to "A/B/Scans"), NewMusic.companions(all, moved, MoveLayout.ARTIST_ALBUM).associate { it.file.id to it.folder })
        // It would not know with which one
        assertEquals(emptyList<Any>(), NewMusic.companions(all, moved + ("x/2.mp3" to "A/C"), MoveLayout.ARTIST_ALBUM))
    }

    @Test
    fun `folders with all that they have are thrown away whole`() {
        val files = listOf("x/1.mp3", "x/1.lrc", "x/d/2.mp3", "y/3.mp3", "y/4.mp3").map(::file)
        val folders = listOf(NewFolder("x", "", "x"), NewFolder("x/d", "x", "x/d"), NewFolder("y", "", "y"))
        val (whole, loose) = NewMusic.whole(files, folders, setOf("x/1.mp3", "x/d/2.mp3", "y/3.mp3"))
        assertEquals(listOf("x"), whole.map { it.path })
        assertEquals(listOf("y/3.mp3"), loose.map { it.path })
    }

    @Test
    fun `new music is hidden from the library with its folders`() {
        val tracks = listOf(
            track("a", "", "", folder = "Music/New", id = 1), track("b", "", "", folder = "Music/New/Album", id = 2), track("c", "", "", folder = "Music/New Order", id = 3)
        )
        assertEquals(listOf(3L), UnifiedLibrary.merge(tracks, emptyMap(), emptySet(), "Music/New").map { it.id })
        assertEquals(3, UnifiedLibrary.merge(tracks, emptyMap(), emptySet()).size)
        assertFalse(FolderVisibility.isHidden("Music", emptySet(), "Music/New"))
    }

    @Test
    fun `a place is remembered and has a way up only until what was authorized`() {
        val root = FolderPlace("file:///storage/emulated/0", "", "")
        val place = root.child("Download").child("New")
        assertEquals("Download/New", place.path)
        assertEquals(place, FolderPlace.decode(place.encode()))
        assertEquals(root, place.parent?.parent)
        assertNull(root.parent)
        assertNull(FolderPlace.decode("not json"))
        assertFalse(place.isOnCard)
        assertTrue(FolderPlace("content://com.android.externalstorage.documents/tree/1A2B-3C4D%3AMusic", "Music", "Music").isOnCard)
    }
}

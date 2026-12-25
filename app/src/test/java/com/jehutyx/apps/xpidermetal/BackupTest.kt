package com.jehutyx.apps.xpidermetal

import com.jehutyx.apps.xpidermetal.data.backup.BackupPlaylist
import com.jehutyx.apps.xpidermetal.data.backup.RemovedFolders
import com.jehutyx.apps.xpidermetal.data.backup.BackupCipher
import com.jehutyx.apps.xpidermetal.data.backup.BackupContent
import com.jehutyx.apps.xpidermetal.data.backup.BackupFile
import com.jehutyx.apps.xpidermetal.data.backup.BackupHistory
import com.jehutyx.apps.xpidermetal.data.backup.BackupPlay
import com.jehutyx.apps.xpidermetal.data.backup.BackupSong
import com.jehutyx.apps.xpidermetal.data.backup.BackupValue
import com.jehutyx.apps.xpidermetal.data.backup.SongFinder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

class BackupTest {
    private companion object {
        const val PASSWORD = "a good password"
    }

    @Test
    fun theFileKeepsEachPartWithItsType() {
        val values = mapOf("a" to true, "b" to 3, "c" to 4L, "d" to 0.5f, "e" to "x\n\"y", "f" to setOf("1", "2"), "g" to 2.0)
        val content = BackupContent(
            settings = values.mapValues { BackupValue.of(it.value)!! },
            history = BackupHistory(listOf(BackupSong(1, "Music", "a.mp3", "T", "A", "B", 1000)), listOf(BackupPlay(0, 5)))
        )
        val file = BackupFile.decode(BackupFile.seal(content, PASSWORD, 7L).encode())!!
        assertEquals(7L, file.createdAtMs)
        val read = file.open(PASSWORD)!!
        assertEquals(content, read)
        assertEquals(values, read.settings!!.mapValues { it.value.value() })
        assertNull(read.keys)
    }

    @Test
    fun nothingOfTheUserIsReadableWithoutThePassword() {
        val content = BackupContent(
            settings = mapOf("theme_name" to BackupValue.of("DarkTheme")!!),
            history = BackupHistory(listOf(BackupSong(1, "MyFolder", "file.mp3", "SongTitle", "TheArtist"))),
            keys = mapOf("GEMINI_API_KEY" to "sample-key")
        )
        val file = BackupFile.seal(content, PASSWORD, 7L)
        val text = file.encode()
        listOf("theme_name", "DarkTheme", "MyFolder", "SongTitle", "TheArtist", "GEMINI", "sample-key").forEach {
            assertFalse(it, text.contains(it))
        }
        assertFalse(content.toString().contains("sample-key"))
        assertNull(file.open("another password"))
        assertThrows(IllegalArgumentException::class.java) { BackupFile.seal(content, "short", 7L) }
        // The same backup never gives the same text
        assertNotEquals(file.content, BackupFile.seal(content, PASSWORD, 7L).content)
    }

    @Test
    fun otherFilesAreRefused() {
        val encrypted = """"content":{"salt":"","iv":"","data":"","rounds":1}"""
        assertNotNull(BackupFile.decode("""{"app":"xpidermetal","version":1,"createdAtMs":1,$encrypted}"""))
        assertNull(BackupFile.decode("not json"))
        assertNull(BackupFile.decode("""{"app":"other","version":1,"createdAtMs":1,$encrypted}"""))
        assertNull(BackupFile.decode("""{"app":"xpidermetal","version":99,"createdAtMs":1,$encrypted}"""))
        assertNull(BackupValue(BackupValue.Type.INT, "abc").value())
    }

    @Test
    fun keysNeedTheirPassword() {
        val encrypted = BackupCipher.encrypt("sample value", "a good password")
        assertFalse(encrypted.toString().contains("sample value"))
        assertEquals("sample value", BackupCipher.decrypt(encrypted, "a good password"))
        assertNull(BackupCipher.decrypt(encrypted, "another password"))
        assertNull(BackupCipher.decrypt(encrypted, ""))
        assertNull(BackupCipher.decrypt(encrypted.copy(iv = "?"), "a good password"))
    }

    @Test
    fun songsAreFoundInAnotherPhone() {
        val finder = SongFinder(
            listOf(
                BackupSong(10, "Music/A", "1.mp3", "One", "Band", "Live", 200_000),
                BackupSong(11, "Music/B", "1.mp3", "One", "Band", "Studio", 201_000)
            )
        )
        assertEquals(11L, finder.find(BackupSong(1, "music/b", "1.MP3", "Renamed", "X", "Y", 5)))
        assertEquals(11L, finder.find(BackupSong(1, "Old", "x.mp3", "one", "BAND", "studio", 200_500)))
        assertEquals(10L, finder.find(BackupSong(1, "Old", "x.mp3", "one", "band", "Unknown", 200_500)))
        assertNull(finder.find(BackupSong(1, "Old", "x.mp3", "One", "Band", "Live", 300_000)))
        // A song of Jellyfin
        assertEquals(-5L, finder.find(BackupSong(-5)))
    }

    @Test
    fun aMovedSongIsFoundAlsoWithOtherTags() {
        val finder = SongFinder(
            listOf(
                BackupSong(10, "New/Live", "01.mp3", "Intro", "Band", "Live", 60_000),
                BackupSong(11, "New/Studio", "01.mp3", "Intro", "Band", "Hits", 60_500),
                BackupSong(12, "New/Other", "01.mp3", "Start", "Someone", "Else", 90_000),
                BackupSong(13, "Music", "2.mp3", "Another", "Band", "Live", 50_000)
            )
        )
        // Two alike: the one that kept its own folder
        assertEquals(11L, finder.find(BackupSong(1, "Old/Studio", "01.mp3", "intro ", "band", "Gone", 60_000)))
        // Only the file and its folder are the same
        assertEquals(12L, finder.find(BackupSong(1, "Old/Other", "01.mp3", "Track 1", "Unknown", "?", 90_100)))
        assertNull(finder.find(BackupSong(1, "Old/X", "01.mp3", "Track 1", "Unknown", "?", 90_100)))
        // Another song took its place
        assertEquals(10L, finder.find(BackupSong(1, "Music", "2.mp3", "Intro", "Band", "Live", 60_000)))
    }

    @Test
    fun eachPlaylistGoesToItsOwn() {
        val here = listOf(BackupPlaylist.Here(1, "Gym", 10), BackupPlaylist.Here(2, "Renamed", 20), BackupPlaylist.Here(3, "gym ", 30))
        fun match(vararg saved: Pair<String, Long>) = BackupPlaylist.match(saved.map { BackupPlaylist(it.first, it.second) }, here)
        // The one of the same moment goes before one with the same name
        assertEquals(listOf(1L, 3L), match("Gym" to 99, "Gym" to 30))
        assertEquals(listOf(2L, null), match("Before" to 20, "New" to 50))
        assertEquals(listOf(1L, 3L, null), match("GYM" to 97, "GYM" to 98, "GYM" to 99))
    }

    @Test
    fun aBackupFromBeforeTheListsStillOpens() {
        val file = BackupFile.seal(BackupContent(history = BackupHistory()), PASSWORD, 7L)
        assertNull(file.open(PASSWORD)!!.lists)
    }

    @Test
    fun aRemovedFolderStaysOutWhereverItIsNow() {
        fun song(id: Long, folder: String, title: String) = BackupSong(id, folder, "$title.mp3", title, "Band", "Album", 60_000 + id * 5_000)
        val library = listOf(song(1, "Out", "a"), song(2, "Out", "b"), song(3, "Music", "c"))
        val saved = RemovedFolders.songsToSave(setOf("Out"), library)
        assertEquals(listOf(1L, 2L), saved.map { it.id })

        val moved = listOf(library[0].copy(id = 11, folder = "Sd/Out"), library[1].copy(id = 12, folder = "Sd/Out"), library[2])
        assertEquals(setOf("Sd/Out"), RemovedFolders.adapt(setOf("Out"), saved, moved))
        assertEquals(setOf("Out"), RemovedFolders.adapt(setOf("Out"), saved, library))
        // Mixed with others it would hide them too
        assertEquals(setOf("Out"), RemovedFolders.adapt(setOf("Out"), saved, moved.map { it.copy(folder = "All") }))
        // One that was also in the library
        val twice = library + library[0].copy(id = 4, folder = "Music")
        assertEquals(listOf(2L), RemovedFolders.songsToSave(setOf("Out"), twice).map { it.id })
    }
}

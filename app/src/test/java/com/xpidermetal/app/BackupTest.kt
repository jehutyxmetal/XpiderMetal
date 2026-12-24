package com.xpidermetal.app

import com.xpidermetal.app.data.backup.BackupCipher
import com.xpidermetal.app.data.backup.BackupContent
import com.xpidermetal.app.data.backup.BackupFile
import com.xpidermetal.app.data.backup.BackupHistory
import com.xpidermetal.app.data.backup.BackupPlay
import com.xpidermetal.app.data.backup.BackupSong
import com.xpidermetal.app.data.backup.BackupValue
import com.xpidermetal.app.data.backup.SongFinder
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
}

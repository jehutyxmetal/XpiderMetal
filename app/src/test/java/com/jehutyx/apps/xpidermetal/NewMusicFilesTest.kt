package com.jehutyx.apps.xpidermetal

import com.jehutyx.apps.xpidermetal.core.util.TakenChoice
import com.jehutyx.apps.xpidermetal.data.newmusic.NameTakenException
import com.jehutyx.apps.xpidermetal.data.newmusic.NewMusicFiles
import com.jehutyx.apps.xpidermetal.data.scanner.FileTree
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException

/** What must never happen here is that a song disappears. */
class NewMusicFilesTest {
    @get:Rule
    val temp = TemporaryFolder()

    private lateinit var source: File
    private lateinit var target: File
    private lateinit var files: NewMusicFiles
    private lateinit var to: FileTree

    @Before
    fun setUp() {
        source = temp.newFolder("New")
        target = temp.newFolder("Music")
        write(source, "Album/1.mp3", "one")
        write(source, "Album/1.lrc", "words")
        write(source, "Album/2.mp3", "two")
        write(source, "Album/cover.jpg", "cover")
        files = NewMusicFiles(FileTree(source, "New"), source.path, now = { 1000L })
        to = FileTree(target, "Music")
    }

    private fun write(root: File, path: String, text: String) = File(root, path).apply { parentFile!!.mkdirs() }.writeText(text)

    private fun all(root: File): Map<String, String> = root.walkTopDown().filter { it.isFile }.associate { it.relativeTo(root).path to it.readText() }

    private fun file(name: String) = files.read().files.single { it.name == name }

    @Test
    fun `a song is renamed with its lyrics and never over another one`() {
        files.rename(file("1.mp3"), "One.mp3")
        assertEquals(mapOf("Album/One.mp3" to "one", "Album/One.lrc" to "words", "Album/2.mp3" to "two", "Album/cover.jpg" to "cover"), all(source))
        assertThrows(NameTakenException::class.java) { files.rename(file("One.mp3"), "2.MP3") }
        files.rename(file("One.mp3"), "ONE.mp3")
        assertTrue(files.read().files.any { it.name == "ONE.mp3" })
        assertEquals(4, all(source).size)
    }

    @Test
    fun `a folder is renamed and says where its songs are`() {
        files.rename(files.read().folders.single(), "Other")
        assertEquals("one", all(source)["Other/1.mp3"])
        assertEquals(setOf(File(source, "Other/1.mp3"), File(source, "Other/2.mp3")), files.changes.map { it.new }.toSet())
        assertEquals(setOf(File(source, "Album/1.mp3"), File(source, "Album/2.mp3")), files.changes.map { it.old }.toSet())
    }

    private fun folder(path: String) = files.read().folders.single { it.path == path }

    @Test
    fun `a folder goes inside of new ones with all that it has`() {
        files.relocate(folder("Album"), "Artist/2027 Album")
        assertEquals(setOf("Artist/2027 Album/1.mp3", "Artist/2027 Album/1.lrc", "Artist/2027 Album/2.mp3", "Artist/2027 Album/cover.jpg"), all(source).keys)
        assertEquals(setOf(File(source, "Artist/2027 Album/1.mp3"), File(source, "Artist/2027 Album/2.mp3")), files.changes.map { it.new }.toSet())
        assertEquals(setOf(File(source, "Album/1.mp3"), File(source, "Album/2.mp3")), files.changes.map { it.old }.toSet())
        assertEquals(setOf("Artist", "Artist/2027 Album"), files.read().folders.map { it.path }.toSet())
    }

    @Test
    fun `a folder goes inside of one with its own name`() {
        files.relocate(folder("Album"), "Album/Disc")
        assertEquals("one", all(source)["Album/Disc/1.mp3"])
        assertEquals(4, all(source).size)
    }

    @Test
    fun `a folder never goes into one that exists, and stays as it was`() {
        write(source, "Artist/Other/3.mp3", "three")
        val before = all(source)
        assertThrows(NameTakenException::class.java) { files.relocate(folder("Album"), "artist/other") }
        // One of the folders above is a file
        write(source, "File", "file")
        assertThrows(IOException::class.java) { files.relocate(folder("Album"), "File/Name") }
        assertEquals(before + ("File" to "file"), all(source))
        assertTrue(files.changes.isEmpty())
        files.relocate(folder("Album"), "ALBUM")
        assertEquals(listOf("ALBUM", "Artist", "Artist/Other"), files.read().folders.map { it.path })
    }

    @Test
    fun `what is thrown away goes back to where it was`() {
        val before = all(source)
        files.trash(file("1.mp3"))
        files.trash(files.read().folders.single())
        assertTrue(files.read().files.isEmpty())
        val items = files.trashed()
        assertEquals(listOf("Album" to true, "1.mp3" to false), items.map { it.name to it.isFolder })
        assertEquals("Album", items.last().folder)
        items.forEach(files::restore)
        assertEquals(before, all(source))
        assertTrue(files.trashed().isEmpty())
    }

    @Test
    fun `restoring doesn't write over a new file`() {
        files.trash(file("1.mp3"))
        write(source, "Album/1.mp3", "newer")
        files.restore(files.trashed().single())
        assertEquals("newer", all(source)["Album/1.mp3"])
        assertEquals("one", all(source)["Album/1 (2).mp3"])
        assertEquals("words", all(source)["Album/1 (2).lrc"])
    }

    @Test
    fun `emptying the trash leaves the rest`() {
        files.trash(file("2.mp3"))
        files.emptyTrash()
        assertEquals(setOf("Album/1.mp3", "Album/1.lrc", "Album/cover.jpg"), all(source).keys)
    }

    @Test
    fun `songs are moved with their lyrics and empty folders are removed`() {
        assertTrue(files.moveOut(file("1.mp3"), to, target.path, "Band/Album", TakenChoice.SKIP))
        assertTrue(files.moveOut(file("2.mp3"), to, target.path, "Band/Album", TakenChoice.SKIP))
        files.removeEmpty(listOf("Album"))
        assertTrue(File(source, "Album/cover.jpg").exists())
        assertTrue(files.moveCompanion(file("cover.jpg"), to, target.path, "Band/Album"))
        files.removeEmpty(listOf("Album"))
        assertFalse(File(source, "Album").exists())
        assertTrue(source.exists())
        assertEquals(mapOf("Band/Album/1.mp3" to "one", "Band/Album/1.lrc" to "words", "Band/Album/2.mp3" to "two", "Band/Album/cover.jpg" to "cover"), all(target))
    }

    @Test
    fun `a taken name is skipped, kept or replaced as the user says`() {
        write(target, "A/1.mp3", "old")
        write(target, "A/1.lrc", "old words")
        assertEquals(setOf("A/1.mp3"), files.takenIn(to, target.path, listOf("A" to "1.mp3", "A" to "2.mp3", "None" to "1.mp3")))
        assertFalse(File(target, "None").exists())

        assertFalse(files.moveOut(file("1.mp3"), to, target.path, "A", TakenChoice.SKIP))
        assertEquals("one", all(source)["Album/1.mp3"])
        assertEquals("old", all(target)["A/1.mp3"])

        assertTrue(files.moveOut(file("1.mp3"), to, target.path, "A", TakenChoice.KEEP_BOTH))
        assertEquals(mapOf("A/1.mp3" to "old", "A/1.lrc" to "old words", "A/1 (2).mp3" to "one", "A/1 (2).lrc" to "words"), all(target))

        write(source, "Album/1.mp3", "third")
        write(source, "Album/1.lrc", "third words")
        assertTrue(files.moveOut(file("1.mp3"), to, target.path, "A", TakenChoice.REPLACE))
        assertEquals("third", all(target)["A/1.mp3"])
        assertEquals("third words", all(target)["A/1.lrc"])
        assertEquals("old", all(source)["${NewMusicFiles.TRASH}/1000/A/1.mp3"])
        assertEquals("old words", all(source)["${NewMusicFiles.TRASH}/1000/A/1.lrc"])
    }

    @Test
    fun `a copy between storages ends whole or not at all`() {
        val from = FileTree(source, "New")
        val song = File(source, "Album/1.mp3").path
        // Stopped while it is copied
        assertThrows(IllegalStateException::class.java) { NewMusicFiles.copy(from, song, to, target.path, "1.mp3") { error("stop") } }
        assertEquals("one", File(song).readText())
        assertTrue(all(target).isEmpty())
        // Its place was taken in the meantime
        write(target, "1.mp3", "old")
        assertThrows(IOException::class.java) { NewMusicFiles.copy(from, song, to, target.path, "1.mp3") {} }
        assertEquals("one", File(song).readText())
        assertEquals(mapOf("1.mp3" to "old"), all(target))
        // And with what was left of another try
        write(target, "3.mp3${NewMusicFiles.PART}", "ha")
        NewMusicFiles.copy(from, song, to, target.path, "3.mp3") {}
        assertFalse(File(song).exists())
        assertEquals(mapOf("1.mp3" to "old", "3.mp3" to "one"), all(target))
    }

    @Test
    fun `the replaced song goes back if the new one can't be moved`() {
        write(target, "A/1.mp3", "old")
        val song = file("1.mp3")
        File(source, "Album/1.mp3").delete()
        assertThrows(IOException::class.java) { files.moveOut(song, to, target.path, "A", TakenChoice.REPLACE) }
        assertEquals(mapOf("A/1.mp3" to "old"), all(target))
    }

    @Test
    fun `one that is being restored is not touched`() {
        val busy = NewMusicFiles(FileTree(source, "New"), source.path, { _, _ -> throw IOException("busy") })
        val song = file("1.mp3")
        assertThrows(IOException::class.java) { busy.trash(song) }
        assertThrows(IOException::class.java) { busy.moveOut(song, to, target.path, "A", TakenChoice.REPLACE) }
        assertEquals(4, all(source).size)
    }
}

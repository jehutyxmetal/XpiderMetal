package com.jehutyx.apps.xpidermetal

import com.jehutyx.apps.xpidermetal.data.scanner.FileTree
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException

class FileTreeTest {
    @get:Rule
    val temp = TemporaryFolder()

    private lateinit var album: File
    private lateinit var tree: FileTree

    @Before
    fun setUp() {
        album = temp.newFolder("Music", "Band", "Album")
        File(album, "one.mp3").writeText("one")
        File(album, "two.mp3").writeText("two")
        tree = FileTree(File(temp.root, "Music"), "Music")
    }

    @Test
    fun `folders are found by the path of the library`() {
        assertEquals(album.path, tree.findFolder("Music/Band/Album"))
        assertEquals(album.path, tree.findFolder("Music/band/ALBUM"))
        assertNull(tree.findFolder("Music/Other"))
        assertThrows(IllegalArgumentException::class.java) { tree.findFolder("Download") }
    }

    @Test
    fun `no other file is lost when renaming or moving`() {
        val one = tree.findFile(album.path, "one.mp3")!!
        assertThrows(IOException::class.java) { tree.rename(one.id, "two.mp3") }
        val other = tree.findOrCreateFolder("Music/Band/Other")
        File(other, "one.mp3").writeText("another")
        assertThrows(IOException::class.java) { tree.move(one.id, album.path, other) }
        assertEquals(listOf("one", "two", "another"), listOf(File(album, "one.mp3"), File(album, "two.mp3"), File(other, "one.mp3")).map { it.readText() })
    }

    @Test
    fun `files are renamed and moved with what they contain`() {
        val renamed = tree.rename(tree.findFile(album.path, "one.mp3")!!.id, "first.mp3")
        val moved = tree.move(renamed, album.path, tree.findOrCreateFolder("Music/New/Album"))
        assertEquals("one", File(moved).readText())
        assertEquals(File(temp.root, "Music/New/Album/first.mp3").path, moved)
    }

    @Test
    fun `only empty folders are removed, and never the first one`() {
        tree.removeEmptyFolders("Music/Band/Album")
        assertTrue(File(album, "one.mp3").exists())
        album.listFiles()!!.forEach { it.delete() }
        tree.removeEmptyFolders("Music/Band/Album")
        assertFalse(File(temp.root, "Music/Band").exists())
        assertTrue(File(temp.root, "Music").exists())
    }
}

package com.jehutyx.apps.xpidermetal

import com.jehutyx.apps.xpidermetal.core.util.ArchiveName
import com.jehutyx.apps.xpidermetal.core.util.NewFileKind
import com.jehutyx.apps.xpidermetal.data.newmusic.NewMusicFiles
import com.jehutyx.apps.xpidermetal.data.newmusic.Packed
import com.jehutyx.apps.xpidermetal.data.newmusic.PackedFiles
import com.jehutyx.apps.xpidermetal.data.newmusic.PackedPaths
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

class UnpackTest {
    @get:Rule
    val temp = TemporaryFolder()

    private lateinit var root: File
    private lateinit var files: NewMusicFiles

    @Before
    fun setUp() {
        root = temp.newFolder("New")
        files = NewMusicFiles(FileTree(root, "New"), root.path)
    }

    /** A folder is one that ends in "/". Each file has its own path inside. */
    private class Fake(paths: List<String>, private val failsAt: String? = null, private val isShort: Boolean = false) : PackedFiles {
        private val left = ArrayDeque(paths)
        private var text = ByteArray(0)
        var isClosed = false

        override fun next(): Packed? {
            val path = left.removeFirstOrNull() ?: return null
            if (path == failsAt) throw IOException("damaged")
            text = path.toByteArray()
            return Packed(path, path.endsWith('/'), size = text.size + (if (isShort) 1L else 0L))
        }

        override fun read(buffer: ByteArray): Int {
            if (text.isEmpty()) return -1
            return text.size.also {
                text.copyInto(buffer)
                text = ByteArray(0)
            }
        }

        override fun close() {
            isClosed = true
        }
    }

    private fun archive(path: String) = File(root, path).apply { parentFile!!.mkdirs() }.writeText("packed")
    private fun file(name: String) = files.read().files.single { it.name == name }
    private fun all() = root.walkTopDown().filter { it.isFile }.map { it.relativeTo(root).path }.toSet()
    private fun unpack(name: String, vararg paths: String) = files.unpack(file(name), { Fake(paths.toList()) })

    @Test
    fun `without a folder inside it has the name of the archive`() {
        archive("Bandcamp/Kreator - Vol. 2.zip")
        assertEquals("Bandcamp/Kreator - Vol. 2", unpack("Kreator - Vol. 2.zip", "1.mp3", "cover.jpg"))
        assertEquals(setOf("Bandcamp/Kreator - Vol. 2.zip", "Bandcamp/Kreator - Vol. 2/1.mp3", "Bandcamp/Kreator - Vol. 2/cover.jpg"), all())
        assertEquals(listOf(File(root, "Bandcamp/Kreator - Vol. 2/1.mp3")), files.changes.map { it.new })
    }

    @Test
    fun `the only folder inside gives its name and gets what was next to it`() {
        archive("x.rar")
        assertEquals("Coma of Souls", unpack("x.rar", "Coma of Souls/1.mp3", "Coma of Souls/Scans/back.jpg", "info.txt", "__MACOSX/._1.mp3", ".DS_Store"))
        assertEquals(setOf("x.rar", "Coma of Souls/1.mp3", "Coma of Souls/Scans/back.jpg", "Coma of Souls/info.txt"), all())
    }

    @Test
    fun `several folders stay together with the name of the archive`() {
        archive("Discography.7z")
        assertEquals("Discography", unpack("Discography.7z", "A/", "A/1.mp3", "B/1.mp3"))
        assertEquals(setOf("Discography.7z", "Discography/A/1.mp3", "Discography/B/1.mp3"), all())
    }

    @Test
    fun `a folder that is already there is not touched`() {
        archive("Album.zip")
        archive("Album/1.mp3")
        assertEquals("Album (2)", unpack("Album.zip", "1.mp3"))
        assertEquals("Album (3)", unpack("Album.zip", "Album/1.mp3"))
        assertEquals("packed", File(root, "Album/1.mp3").readText())
        assertEquals("Album/1.mp3", File(root, "Album (3)/1.mp3").readText())
    }

    @Test
    fun `nothing is left of one that fails or is stopped`() {
        archive("Album.zip")
        lateinit var fake: Fake
        assertThrows(IOException::class.java) { files.unpack(file("Album.zip"), { Fake(listOf("1.mp3", "2.mp3"), failsAt = "2.mp3").also { fake = it } }) }
        assertTrue(fake.isClosed)
        assertThrows(IOException::class.java) { files.unpack(file("Album.zip"), { Fake(listOf("1.mp3"), isShort = true) }) }
        assertThrows(IOException::class.java) { files.unpack(file("Album.zip"), { Fake(emptyList()) }) }
        var count = 0
        assertThrows(IllegalStateException::class.java) { files.unpack(file("Album.zip"), { Fake(listOf("1.mp3", "2.mp3")) }, { if (++count == 4) error("stop") }) }
        assertEquals(listOf("Album.zip"), root.list()!!.toList())
        assertTrue(files.changes.isEmpty())
    }

    @Test
    fun `nothing gets out of its folder`() {
        assertEquals(listOf("etc", "passwd"), PackedPaths.segments("../../etc/passwd"))
        assertEquals(listOf("C_", "a", "b.mp3"), PackedPaths.segments("C:\\a\\..\\b.mp3"))
        assertNull(PackedPaths.segments(".."))
        archive("Album.zip")
        unpack("Album.zip", "../../out.mp3", "/abs.mp3")
        assertEquals(setOf("Album.zip", "Album/out.mp3", "Album/abs.mp3"), all())
        assertFalse(File(temp.root, "out.mp3").exists())
    }

    @Test
    fun `names that only differ in their case don't write over each other`() {
        archive("Album.zip")
        unpack("Album.zip", "1.mp3", "1.MP3")
        assertEquals(setOf("Album.zip", "Album/1.mp3", "Album/1 (2).MP3"), all())
    }

    @Test
    fun `the parts of an archive go together`() {
        assertEquals(NewFileKind.ARCHIVE, NewFileKind.of("a.part01.rar"))
        assertEquals(NewFileKind.ARCHIVE_PART, NewFileKind.of("a.part10.rar"))
        assertEquals(NewFileKind.ARCHIVE, NewFileKind.of("a.7z.001"))
        assertEquals(NewFileKind.ARCHIVE_PART, NewFileKind.of("a.r00"))
        assertEquals(NewFileKind.SONG, NewFileKind.of("a.zip.mp3"))
        assertEquals("a", ArchiveName.of("a.part01.rar")?.base)
        val names = listOf("a.part2.rar", "a.part10.rar", "b.part2.rar", "a.part1.rar", "a.rar", "a.r01", "a.r00", "a.zip")
        assertEquals(listOf("a.part1.rar", "a.part2.rar", "a.part10.rar"), ArchiveName.volumes("a.part1.rar", names))
        assertEquals(listOf("a.rar", "a.r00", "a.r01"), ArchiveName.volumes("a.rar", names))
        assertEquals(listOf("a.zip"), ArchiveName.volumes("a.zip", names))
        names.forEach(::archive)
        files.trashArchive(file("a.part1.rar"))
        files.deleteArchive(file("a.rar"))
        assertEquals(setOf("b.part2.rar", "a.zip"), root.listFiles()!!.filter { it.isFile }.map { it.name }.toSet())
        assertEquals(3, files.trashed().size)
    }
}

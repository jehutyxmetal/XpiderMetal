package com.jehutyx.apps.xpidermetal

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.jehutyx.apps.xpidermetal.data.newmusic.LibArchiveFiles
import com.jehutyx.apps.xpidermetal.data.newmusic.PasswordException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.io.IOException
import java.nio.charset.Charset
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** The RAR files are samples of the tests of libarchive. */
@RunWith(AndroidJUnit4::class)
class LibArchiveFilesTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()

    private fun sample(name: String): File = File(instrumentation.targetContext.cacheDir, name).also { file ->
        instrumentation.context.assets.open(name).use { input -> file.outputStream().use { input.copyTo(it) } }
    }

    private fun read(file: File): Map<String, Int> = try {
        LibArchiveFiles(listOf(file.path)).use { archive ->
            val buffer = ByteArray(1000)
            generateSequence { archive.next() }.filterNot { it.isFolder }.associate { packed ->
                packed.path to generateSequence { archive.read(buffer).takeIf { it >= 0 } }.sum()
            }
        }
    } finally {
        file.delete()
    }

    @Test
    fun bothKindsOfRarAreRead() {
        assertEquals(mapOf("test.txt" to 20, "testdir/test.txt" to 20), read(sample("rar4.rar")))
        assertEquals((1..4).associate { "test$it.bin" to 4096 }, read(sample("rar5.rar")))
    }

    @Test
    fun oneWithPasswordSaysIt() {
        assertThrows(PasswordException::class.java) { read(sample("locked.rar")) }
    }

    @Test
    fun namesOfAnyZipAreRead() {
        for (charset in listOf(Charsets.UTF_8, Charset.forName("IBM437"))) {
            val file = File(instrumentation.targetContext.cacheDir, "names.zip")
            ZipOutputStream(file.outputStream(), charset).use { zip ->
                zip.putNextEntry(ZipEntry("Años/Canción.mp3"))
                zip.write(ByteArray(300_000) { it.toByte() })
            }
            assertEquals(mapOf("Años/Canción.mp3" to 300_000), read(file))
        }
    }

    @Test
    fun whatIsNotAnArchiveFails() {
        val file = File(instrumentation.targetContext.cacheDir, "no.zip").apply { writeText("this is not an archive ".repeat(50)) }
        assertThrows(IOException::class.java) { read(file) }
    }
}

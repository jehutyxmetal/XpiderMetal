package com.jehutyx.apps.xpidermetal

import com.jehutyx.apps.xpidermetal.data.lyrics.DocumentOpener
import com.jehutyx.apps.xpidermetal.data.lyrics.SafeFileReplacer
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.FilterOutputStream
import java.io.IOException
import java.io.OutputStream

class SafeFileReplacerTest {

    @get:Rule val tmp = TemporaryFolder()

    private val original = ByteArray(200_000) { (it % 251).toByte() }
    private val updated = ByteArray(210_000) { (it % 241).toByte() }

    private val song by lazy { tmp.newFile("song.mp3").apply { writeBytes(original) } }
    private val newContent by lazy { tmp.newFile("new.mp3").apply { writeBytes(updated) } }
    private val backups by lazy { File(tmp.root, "backups") }

    /** Like SAF "wt": truncates on open. The first [failures] writes die halfway through. */
    private inner class Opener(var failures: Int = 0, val error: () -> Throwable = { IOException("disk full") }) : DocumentOpener {
        override fun openInput(uri: String) = File(uri).inputStream()
        override fun openOutput(uri: String): OutputStream {
            val out = File(uri).outputStream()
            if (failures-- <= 0) return out
            return object : FilterOutputStream(out) {
                var written = 0
                override fun write(b: ByteArray, off: Int, len: Int) {
                    if (written > 50_000) throw error()
                    out.write(b, off, len)
                    written += len
                }
            }
        }
    }

    private fun assertNoLeftovers() = assertEquals(emptyList<String>(), backups.list().orEmpty().toList())

    @Test
    fun replacesContentAndDropsBackup() {
        SafeFileReplacer(backups, Opener()).replace(song.path, newContent)
        assertArrayEquals(updated, song.readBytes())
        assertNoLeftovers()
    }

    @Test
    fun restoresOriginalWhenWriteFailsHalfway() {
        assertThrows(IOException::class.java) {
            SafeFileReplacer(backups, Opener(failures = 1)).replace(song.path, newContent)
        }
        assertArrayEquals(original, song.readBytes())
        assertNoLeftovers()
    }

    @Test
    fun keepsBackupWhenRestoreAlsoFailsAndRecoversLater() {
        val broken = SafeFileReplacer(backups, Opener(failures = 2))
        assertThrows(IOException::class.java) { broken.replace(song.path, newContent) }

        // A new save must not overwrite the only good copy
        assertThrows(IOException::class.java) { SafeFileReplacer(backups, Opener()).replace(song.path, newContent) }

        SafeFileReplacer(backups, Opener()).recoverPending()
        assertArrayEquals(original, song.readBytes())
        assertNoLeftovers()
    }

    @Test
    fun recoversAfterTheProcessDiesMidWrite() {
        // An Error skips the in-process restore, like a killed process would
        val killed = SafeFileReplacer(backups, Opener(failures = 1) { ThreadDeath() })
        assertThrows(ThreadDeath::class.java) { killed.replace(song.path, newContent) }

        SafeFileReplacer(backups, Opener()).recoverPending()
        assertArrayEquals(original, song.readBytes())
        assertNoLeftovers()
    }
}

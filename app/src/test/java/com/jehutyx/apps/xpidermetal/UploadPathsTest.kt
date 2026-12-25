package com.jehutyx.apps.xpidermetal

import com.jehutyx.apps.xpidermetal.core.util.UploadPaths
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UploadPathsTest {
    @Test
    fun namesAreAlwaysASingleValidName() {
        assertEquals("AC_DC", UploadPaths.cleanName("AC/DC"))
        assertEquals("_", UploadPaths.cleanName(".."))
        assertEquals("_._.._etc", UploadPaths.cleanName("../../etc"))
        assertEquals("_", UploadPaths.cleanName("   "))
        assertEquals("What_", UploadPaths.cleanName("What?"))
        assertEquals("Svěcený", UploadPaths.cleanName("Sve\u030Ccen\u0079\u0301"))
        for (name in listOf("../x", "a\\..\\b", "...", "a\u0000b", "~/x")) {
            val clean = UploadPaths.cleanName(name)
            assertFalse(clean, clean.contains('/') || clean.contains('\\') || clean == ".." || clean.startsWith("."))
        }
        assertEquals("01. Song.mp3", UploadPaths.cleanFileName("01. Song.mp3"))
        val long = UploadPaths.cleanFileName("ñ".repeat(300) + ".flac")
        assertTrue(long.endsWith(".flac") && long.toByteArray().size <= 205)
    }

    @Test
    fun existingFoldersAreUsed() {
        val existing = listOf("Asgard", "2026 - Coronach", "Kinship (2024)", "1984", "Motorhead", "!!!")
        assertEquals("2026 - Coronach", UploadPaths.findFolder(existing, "Coronach"))
        assertEquals("Kinship (2024)", UploadPaths.findFolder(existing, "kinship"))
        assertEquals("1984", UploadPaths.findFolder(existing, "1984"))
        assertEquals("Motorhead", UploadPaths.findFolder(existing, "Motörhead"))
        assertEquals("!!!", UploadPaths.findFolder(existing, "!!!"))
        assertNull(UploadPaths.findFolder(existing, "???"))
        assertNull(UploadPaths.findFolder(existing, "Coronach II"))
    }

    @Test
    fun theSameSongIsFoundWithAnotherNameOrFormat() {
        val existing = listOf("cover.jpg", "01 - Hunderprest.flac", "02. Kinchyle.lrc", "1-03 The Art of Resurrection.mp3")
        assertEquals("01 - Hunderprest.flac", UploadPaths.findSimilar(existing, "01. Hunderprest.mp3"))
        assertEquals("1-03 The Art of Resurrection.mp3", UploadPaths.findSimilar(existing, "The Art Of Resurrection.mp3"))
        assertNull(UploadPaths.findSimilar(existing, "02. Kinchyle.mp3"))
        assertNull(UploadPaths.findSimilar(existing, "04. Hunder.mp3"))
        assertNull(UploadPaths.findSimilar(listOf("Song 1.mp3"), "Song 2.mp3"))
    }
}

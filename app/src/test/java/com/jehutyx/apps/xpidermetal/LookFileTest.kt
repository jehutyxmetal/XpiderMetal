package com.jehutyx.apps.xpidermetal

import com.jehutyx.apps.xpidermetal.core.model.CustomThemePalette
import com.jehutyx.apps.xpidermetal.core.model.FrameStyle
import com.jehutyx.apps.xpidermetal.core.model.Look
import com.jehutyx.apps.xpidermetal.core.model.LookFile
import com.jehutyx.apps.xpidermetal.core.model.PresetBuild
import com.jehutyx.apps.xpidermetal.core.model.ThemeMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LookFileTest {
    @Test
    fun everyBuildIsReadAsItWasWritten() {
        PresetBuild.entries.forEach {
            val file = LookFile.read(LookFile.write("Mi build ñ", it.look))!!
            assertEquals("Mi build ñ", file.name)
            assertEquals(it.look.normalized(), file.look)
        }
        // All of it is in the file, also what is as usual
        assertTrue("\"frame\": \"SPIKES\"" in LookFile.write("x", Look()))
    }

    @Test
    fun otherFilesAreNotBuilds() {
        listOf("", "{", "[]", "null", "{}", "{\"look\":1}", "{\"look\":{}}", "{\"settings\":{\"theme\":\"NOTHING\"}}", "ID3\u0000").forEach { assertNull(it, LookFile.read(it)) }
    }

    @Test
    fun whatIsWrittenByHandIsMadeSafe() {
        val text = LookFile.write("n".repeat(90) + "\n", Look(theme = ThemeMode.CUSTOM, palette = CustomThemePalette("Mine", primaryArgb = 0x00123456)))
            .replace("\"SPIKES\"", "\"HOLOGRAM\"").replace("\"visualizerSize\": 1.0", "\"visualizerSize\": 900")
        val file = LookFile.read("\uFEFF$text")!!
        assertEquals(LookFile.MAX_NAME, file.name.length)
        assertEquals(0xFF123456, file.look.palette!!.primaryArgb)
        assertEquals(FrameStyle.SPIKES, file.look.frame)
        assertTrue(file.look.visualizerSize < 10f)
    }

    @Test
    fun theSameOneIsNotAddedTwice() {
        val file = LookFile(name = "Mine", look = Look().normalized())
        val other = file.copy(look = PresetBuild.DEMO_TAPE.look.normalized())
        val first = LookFile.newBuilds(listOf(file, file, other), emptyList(), "Loaded")
        assertEquals(listOf("Mine", "Mine (2)"), first.map { it.name })
        assertTrue(LookFile.newBuilds(listOf(file, other), first, "Loaded").isEmpty())
        assertEquals("Loaded", LookFile.newBuilds(listOf(file.copy(name = "")), first, "Loaded").single().name)
    }

    @Test
    fun theNameCanBeThatOfAFile() {
        assertEquals("XpiderMetal - AC_DC_.json", LookFile.fileName("AC/DC?"))
        assertEquals("XpiderMetal - build.json", LookFile.fileName(".."))
    }
}

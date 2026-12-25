package com.jehutyx.apps.xpidermetal

import com.jehutyx.apps.xpidermetal.core.model.AppComponents
import com.jehutyx.apps.xpidermetal.core.model.ComponentLicense
import com.jehutyx.apps.xpidermetal.core.model.licenseParagraphs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class AppComponentsTest {

    @Test
    fun `every license comes with its text`() {
        ComponentLicense.entries.mapNotNull { it.asset }.forEach { asset ->
            assertTrue(asset, licenseParagraphs(File("src/main/assets/$asset").readText()).size > 2)
        }
    }

    @Test
    fun `every font of the app is listed`() {
        val listed = AppComponents.mapNotNull { it.name?.lowercase()?.replace(' ', '_') }
        File("src/main/res/font").listFiles().orEmpty().forEach { font ->
            assertTrue(font.name, listed.any { font.name.startsWith(it) })
        }
    }

    @Test
    fun `joins the lines of a paragraph and keeps the paragraphs apart`() {
        assertEquals(
            listOf("Title", "One line and another.", "Next"),
            licenseParagraphs("   Title\n\n  One line\n  and another.\n   \nNext\n")
        )
    }
}

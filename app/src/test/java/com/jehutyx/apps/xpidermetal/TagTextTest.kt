package com.jehutyx.apps.xpidermetal

import com.jehutyx.apps.xpidermetal.core.util.TagText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TagTextTest {
    /** UTF-8 read as if it were Western, as Android does. */
    private fun broken(text: String) = String(text.toByteArray(), Charsets.ISO_8859_1)

    @Test
    fun fixesWhatAndroidBreaks() {
        listOf("Číše Zla", "Nesmíš Se Dát", "Motörhead", "É", "Кино").forEach {
            assertEquals(it, TagText.better(it, broken(it)))
        }
        // As it is in a library, with the quotes and symbols of Windows
        assertEquals("Svěcený Oheň", TagText.better("Svěcený Oheň", "SvÄ›cenÃ½ OheÅˆ"))
        assertEquals("Číše Zla", TagText.repaired("ÄŒÃ\u00ADÅ¡e Zla"))
    }

    @Test
    fun keepsWhatAndroidGetsRight() {
        assertNull(TagText.better("Same", "Same"))
        assertNull(TagText.better(" ", "File name"))
        // The file doesn't say it is Cyrillic, or UTF-8
        assertNull(TagText.better("Êèíî", "Кино"))
        assertNull(TagText.better(broken("Motörhead"), "Motörhead"))
        assertEquals("Motörhead", TagText.better(broken("Motörhead"), broken("Motörhead") + " "))
    }

    @Test
    fun goodTextIsNotRepaired() {
        listOf("Plain", "Motörhead", "Tomás De Torquemada", "Trest A Spása", "Číše Zla", "Кино", "“Live”").forEach {
            assertNull(it, TagText.repaired(it))
        }
    }
}

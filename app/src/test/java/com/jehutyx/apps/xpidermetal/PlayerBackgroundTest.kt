package com.jehutyx.apps.xpidermetal

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import com.jehutyx.apps.xpidermetal.core.model.BackgroundEffect
import com.jehutyx.apps.xpidermetal.ui.theme.AlbumArtPaletteExtractor.darkened
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayerBackgroundTest {
    @Test
    fun `white text can be read on any solid color`() {
        listOf(0xFFFFFFFF, 0xFFFFEE00, 0xFFFF0000, 0xFF00FFFF, 0xFF000000).forEach {
            val contrast = 1.05f / (darkened(it.toInt()).luminance() + 0.05f)
            assertTrue("$contrast", contrast >= 7f)
        }
    }

    @Test
    fun `the solid color keeps the hue`() {
        val color = Color(darkened(0xFFCC2020.toInt()).toArgb())
        assertTrue(color.red > 2 * color.green)
        assertEquals(color.green, color.blue, 0.01f)
    }

    @Test
    fun `only the color and nothing go without the picture`() {
        assertEquals(listOf(BackgroundEffect.COLOR, BackgroundEffect.NONE), BackgroundEffect.entries.filterNot { it.showsPicture })
    }
}

package com.jehutyx.apps.xpidermetal

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.jehutyx.apps.xpidermetal.ui.theme.HuicholScheme
import com.jehutyx.apps.xpidermetal.ui.theme.huicholTokens
import com.jehutyx.apps.xpidermetal.core.model.TitleFont
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HuicholThemeTest {
    private fun contrast(a: Color, b: Color): Float {
        val (dark, light) = listOf(a.luminance(), b.luminance()).sorted()
        return (light + 0.05f) / (dark + 0.05f)
    }

    @Test
    fun theTextCanBeReadOnEachSurface() = HuicholScheme.run {
        val pairs = mapOf(
            "primary" to (onPrimary to primary), "secondary" to (onSecondary to secondary), "tertiary" to (onTertiary to tertiary),
            "background" to (onBackground to background), "surface" to (onSurface to surface), "variant" to (onSurfaceVariant to surfaceVariant),
            "error" to (error to surfaceVariant), "errorContainer" to (onErrorContainer to errorContainer),
            "signal" to (huicholTokens(TitleFont.METAL).signal to background)
        )
        pairs.forEach { (name, colors) -> assertTrue("$name ${contrast(colors.first, colors.second)}", contrast(colors.first, colors.second) >= 4.5f) }
    }

    @Test
    fun theSongsOnlyHaveOrnateLettersWhenAsked() {
        assertNotNull(huicholTokens(TitleFont.METAL).songFont)
        assertNotNull(huicholTokens(TitleFont.CINZEL).songFont)
        assertNull(huicholTokens(TitleFont.METAL_SONGS).songFont)
    }
}

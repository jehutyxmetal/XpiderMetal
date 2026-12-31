package com.jehutyx.apps.xpidermetal

import com.jehutyx.apps.xpidermetal.core.model.CustomThemePalette
import com.jehutyx.apps.xpidermetal.core.model.DarkModePreference
import com.jehutyx.apps.xpidermetal.core.model.FrameStyle
import com.jehutyx.apps.xpidermetal.core.model.Look
import com.jehutyx.apps.xpidermetal.core.model.LookFile
import com.jehutyx.apps.xpidermetal.core.model.OwnBuild
import com.jehutyx.apps.xpidermetal.core.model.PresetBuild
import com.jehutyx.apps.xpidermetal.core.model.ProgressEffect
import com.jehutyx.apps.xpidermetal.core.model.ThemeMode
import com.jehutyx.apps.xpidermetal.core.model.TitleFont
import com.jehutyx.apps.xpidermetal.core.model.VisualizerStyle
import com.jehutyx.apps.xpidermetal.core.util.CoverEffect
import com.jehutyx.apps.xpidermetal.core.model.LyricsIcon
import com.jehutyx.apps.xpidermetal.core.model.LyricsIcons
import com.jehutyx.apps.xpidermetal.core.util.LyricsCue
import com.jehutyx.apps.xpidermetal.core.util.LyricsCues
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LookBuildTest {
    @Test
    fun thePresetsAreAllDifferent() {
        val looks = PresetBuild.entries.map { it.look.normalized() }
        assertEquals(looks.size, looks.toSet().size)
        looks.filter { it.theme == ThemeMode.CUSTOM }.forEach { assertNotNull(it.palette) }
    }

    @Test
    fun whatIsNotSeenDoesNotCount() {
        val hidden = Look(palette = CustomThemePalette.Presets[2], hasVisualizer = false, visualizer = VisualizerStyle.BARS, visualizerSize = 1.4f)
        assertEquals(Look(hasVisualizer = false), hidden.normalized())
        val metal = Look(theme = ThemeMode.METAL_DARK)
        assertEquals(metal, metal.copy(darkMode = DarkModePreference.LIGHT).normalized())
    }

    @Test
    fun theOwnOnesAreSavedAndPutTogether() {
        val all = PresetBuild.entries.map { OwnBuild(it.name, "My ${it.name}", it.look) }
        assertEquals(all, OwnBuild.decode(OwnBuild.encode(all)))
        assertTrue(OwnBuild.decode(null).isEmpty())
        assertTrue(OwnBuild.decode("{broken").isEmpty())

        val renamed = all[1].copy(name = "Other")
        assertEquals(listOf(all[0], renamed, all[2]), OwnBuild.merge(listOf(all[0], all[1]), listOf(renamed, all[2])))
    }

    @Test
    fun oneOfALaterVersionIsStillRead() {
        val text = OwnBuild.encode(listOf(OwnBuild("1", "Mine", Look(frame = FrameStyle.NEON, effect = CoverEffect.BLOOD))))
        val later = text.replace("NEON", "HOLOGRAM").replace("\"name\"", "\"extra\":1,\"name\"")
        val read = OwnBuild.decode(later).single()
        assertEquals(FrameStyle.SPIKES, read.look.frame)
        assertEquals(CoverEffect.BLOOD, read.look.effect)
    }

    @Test
    fun theLyricsAlwaysHaveAnIconWhenTheyAreNotSung() {
        val none = LyricsIcons(LyricsIcon.NONE, LyricsIcon.NONE, LyricsIcon.NONE)
        assertEquals(LyricsIcons(voice = LyricsIcon.NONE), Look(lyricsIcons = none).normalized().lyricsIcons)
        // In the language of the user, as the sample writes it
        listOf("[Guitar solo]", "[Solo de guitarra]").forEach { assertEquals(LyricsCue.GUITAR_SOLO, LyricsCues.of(it)) }
    }

    @Test
    fun theLetteringOnlyCountsWithTheHuicholTheme() {
        val huichol = Look(theme = ThemeMode.HUICHOL, titleFont = TitleFont.CINZEL)
        assertEquals(huichol, huichol.copy(darkMode = DarkModePreference.LIGHT).normalized())
        assertEquals(Look(), Look(titleFont = TitleFont.CINZEL).normalized())
        val build = listOf(OwnBuild("1", "Mine", huichol))
        assertEquals(build, OwnBuild.decode(OwnBuild.encode(build)))
        assertEquals(huichol, LookFile.read(LookFile.write("Mine", huichol))?.look)
    }

    @Test
    fun aBuildFromBeforeTheHuicholThemeIsTheSame() {
        val text = """[{"id":"1","name":"Old","look":{"theme":"METAL_DARK","frame":"NEON","progress":"TAPE"}}]"""
        val look = OwnBuild.decode(text).single().look
        assertEquals(Look(theme = ThemeMode.METAL_DARK, frame = FrameStyle.NEON, progress = ProgressEffect.TAPE), look)
    }
}

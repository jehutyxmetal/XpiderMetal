package com.jehutyx.apps.xpidermetal

import com.jehutyx.apps.xpidermetal.core.audio.AutoEqualizer
import com.jehutyx.apps.xpidermetal.core.audio.SongFeatures
import com.jehutyx.apps.xpidermetal.core.model.EqPreset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AutoEqualizerTest {
    private fun sound(energy: Float, brightness: Float) = SongFeatures(120f, energy, brightness, 0, 1000, null, null)

    @Test
    fun theGenreDecidesAndSeveralAreMixed() {
        assertEquals(EqPreset.BLACK_METAL.bandLevelsMb, AutoEqualizer.curveOf("Atmospheric Black Metal", null).levelsMb)
        val both = AutoEqualizer.curveOf("Black Metal/Speed Metal", null)
        assertEquals(375, both.levelsMb.first())
        assertEquals("Black Metal/Speed Metal", both.genre)
        // The general ones only if there is nothing better
        assertEquals(EqPreset.METAL.bandLevelsMb, AutoEqualizer.curveOf("Metal", null).levelsMb)
        assertEquals(EqPreset.ROCK.bandLevelsMb, AutoEqualizer.curveOf("Gothic Rock", null).levelsMb)
    }

    @Test
    fun darkRecordsGetTrebleAndShrillOnesLose() {
        val usual = AutoEqualizer.curveOf("Death Metal", sound(0.8f, 0.45f)).levelsMb
        assertEquals(EqPreset.DEATH_METAL.bandLevelsMb, usual)
        assertTrue(AutoEqualizer.curveOf("Death Metal", sound(0.8f, 0.2f)).levelsMb.last() > usual.last())
        assertTrue(AutoEqualizer.curveOf("Death Metal", sound(0.8f, 0.8f)).levelsMb.last() < usual.last())
    }

    @Test
    fun withoutAnythingNothingChanges() {
        val curve = AutoEqualizer.curveOf("No genre", null)
        assertEquals(EqPreset.FLAT.bandLevelsMb, curve.levelsMb)
        assertNull(curve.genre)
        assertNull(AutoEqualizer.recommend("No genre", emptyList()))
    }

    @Test
    fun recommendsThePresetOfTheGenre() {
        val expected = mapOf(
            "Black Metal" to EqPreset.BLACK_METAL, "Melodic Death Metal" to EqPreset.DEATH_METAL, "Doom Metal" to EqPreset.DOOM_SLUDGE,
            "Power Metal" to EqPreset.POWER_SYMPHONIC, "Hard Rock" to EqPreset.ROCK, "#Baladas En Ingles" to EqPreset.POP_LATIN,
            "Heavy Metal" to EqPreset.CLASSIC_METAL, "Electronic" to EqPreset.ELECTRONIC, "Soundtrack" to EqPreset.ACOUSTIC
        )
        expected.forEach { (genre, preset) -> assertEquals(genre, preset, AutoEqualizer.recommend(genre, emptyList())!!.preset) }
        // However its songs sound
        for (sound in listOf(sound(0.1f, 0.05f), sound(0.95f, 0.95f))) {
            expected.forEach { (genre, preset) -> assertEquals(genre, preset, AutoEqualizer.recommend(genre, listOf(sound))!!.preset) }
        }
        val bySound = AutoEqualizer.recommend("No genre", listOf(sound(0.3f, 0.45f)))!!
        assertEquals(EqPreset.ACOUSTIC, bySound.preset)
        assertEquals(1, bySound.songs)
    }
}

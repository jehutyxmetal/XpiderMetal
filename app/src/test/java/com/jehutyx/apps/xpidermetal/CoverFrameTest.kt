package com.jehutyx.apps.xpidermetal

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import com.jehutyx.apps.xpidermetal.ui.player.FrameOutline
import com.jehutyx.apps.xpidermetal.ui.player.frameColors
import com.jehutyx.apps.xpidermetal.ui.player.levelAt
import org.junit.Assert.assertEquals
import org.junit.Test

class CoverFrameTest {

    private val a = Color.Red
    private val b = Color.Green
    private val c = Color.Blue

    @Test
    fun eachBeatMovesTheColorsAround() {
        assertEquals(listOf(a, b, c), frameColors(listOf(a, b, c), 0))
        assertEquals(listOf(b, c, a), frameColors(listOf(a, b, c), 1))
    }

    @Test
    fun twoColorsAlternate() {
        assertEquals(listOf(a, b, a, b), frameColors(listOf(a, b), 0))
    }

    @Test
    fun manyColorsComeInFourAtATime() {
        val steps = listOf(a, b, c, Color.White, Color.Black)
        assertEquals(listOf(b, c, Color.White, Color.Black), frameColors(steps, 1))
        assertEquals(listOf(Color.Black, a, b, c), frameColors(steps, 4))
    }

    @Test
    fun theOutlineGoesAroundClockwise() {
        val outline = FrameOutline(100f, 60f, 10f, Offset(5f, 5f))
        fun check(x: Float, y: Float, point: Offset) {
            assertEquals(x, point.x, 0.01f)
            assertEquals(y, point.y, 0.01f)
        }
        check(55f, 5f, outline.at(0f, 0f))
        check(105f, 35f, outline.at(0.25f, 0f))
        check(55f, 65f, outline.at(0.5f, 0f))
        check(5f, 35f, outline.at(0.75f, 0f))
        check(55f, 5f, outline.at(1f, 0f))
        // Outwards on each side
        check(55f, 1f, outline.at(0f, 4f))
        check(109f, 35f, outline.at(0.25f, 4f))
        check(55f, 69f, outline.at(0.5f, 4f))
        check(1f, 35f, outline.at(0.75f, 4f))
    }

    @Test
    fun theBassIsAboveAndBelowAndTheTurnHasNoSeam() {
        val levels = FloatArray(16) { 1f - it / 15f }
        assertEquals(1f, levelAt(levels, 0f), 0.001f)
        assertEquals(0f, levelAt(levels, 0.25f), 0.001f)
        assertEquals(1f, levelAt(levels, 0.5f), 0.001f)
        assertEquals(levelAt(levels, 0.01f), levelAt(levels, 0.99f), 0.001f)
    }
}

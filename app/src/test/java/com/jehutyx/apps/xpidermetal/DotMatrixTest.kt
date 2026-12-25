package com.jehutyx.apps.xpidermetal

import com.jehutyx.apps.xpidermetal.core.util.DotMatrix
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

class DotMatrixTest {

    private fun gray(value: Int) = (0xFF shl 24) or (value shl 16) or (value shl 8) or value

    @Test
    fun `each dot is the average of its own part of the picture`() {
        // 2x2 dots of 2x2 pixels, already with the whole range
        val pixels = intArrayOf(
            gray(0), gray(0), gray(255), gray(255),
            gray(0), gray(0), gray(255), gray(255),
            gray(0), gray(255), gray(0), gray(0),
            gray(255), gray(0), gray(0), gray(0)
        )
        val levels = DotMatrix.levels(pixels, cells = 2, samples = 2)
        assertEquals(0f, levels[0], 0.01f)
        assertEquals(1f, levels[1], 0.01f)
        assertEquals(0f, levels[3], 0.01f)
    }

    @Test
    fun `a dark cover uses the whole range`() {
        val levels = DotMatrix.levels(IntArray(100) { gray(it / 3) }, cells = 10, samples = 1)
        assertEquals(0f, levels.min(), 0.001f)
        assertEquals(1f, levels.max(), 0.001f)
    }

    @Test
    fun `a flat cover is left as it is`() {
        val levels = DotMatrix.levels(IntArray(16) { gray(0) }, cells = 4, samples = 1)
        assertArrayEquals(FloatArray(16), levels, 0f)
    }
}

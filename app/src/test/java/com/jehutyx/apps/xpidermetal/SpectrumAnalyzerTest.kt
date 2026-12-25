package com.jehutyx.apps.xpidermetal

import com.jehutyx.apps.xpidermetal.core.util.SpectrumAnalyzer
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.sin

class SpectrumAnalyzerTest {
    private val analyzer = SpectrumAnalyzer(32)

    private fun levelsOf(hz: Double, amplitude: Double, start: Int = 0) = FloatArray(32).also { levels ->
        val ring = FloatArray(SpectrumAnalyzer.WINDOW)
        for (i in ring.indices) {
            ring[(start + i) % ring.size] = (amplitude * sin(2 * PI * hz * i / 44_100)).toFloat()
        }
        analyzer.analyze(ring, start, 44_100f, levels)
    }

    private fun loudest(levels: FloatArray) = levels.indices.maxBy { levels[it] }

    @Test
    fun eachToneIsLoudestInItsOwnBand() {
        // 32 bands from 45 Hz to 14 kHz, each one 1.196 times higher than the one before
        assertTrue(loudest(levelsOf(100.0, 0.3)) in 3..5)
        assertTrue(loudest(levelsOf(1_000.0, 0.3)) in 16..18)
        assertTrue(loudest(levelsOf(8_000.0, 0.1)) in 28..29)
        // Wherever the oldest sample is
        assertTrue(loudest(levelsOf(1_000.0, 0.3, start = 700)) in 16..18)
    }

    @Test
    fun silenceIsNothingAndLouderIsMore() {
        assertTrue(levelsOf(1_000.0, 0.0).all { it == 0f })
        assertTrue(levelsOf(1_000.0, 0.02).max() < levelsOf(1_000.0, 0.1).max())
    }
}

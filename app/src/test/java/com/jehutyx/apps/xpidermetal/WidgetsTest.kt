package com.jehutyx.apps.xpidermetal

import com.jehutyx.apps.xpidermetal.core.model.LrcLine
import com.jehutyx.apps.xpidermetal.core.model.SurpriseEra
import com.jehutyx.apps.xpidermetal.widget.LyricsMoment
import com.jehutyx.apps.xpidermetal.widget.SurpriseWidgets
import org.junit.Assert.assertEquals
import org.junit.Test

class WidgetsTest {
    @Test
    fun theLyricsShowTheLineThatIsSungBetweenItsNeighbours() {
        val lines = listOf(LrcLine(1_000, "one"), LrcLine(2_000, "♪"), LrcLine(3_000, " three "))
        assertEquals(LyricsMoment("", "♪", "one"), LyricsMoment.at(lines, -1))
        assertEquals(LyricsMoment("", "one", "♪"), LyricsMoment.at(lines, 0))
        assertEquals(LyricsMoment("one", "♪", "three"), LyricsMoment.at(lines, 1))
        assertEquals(LyricsMoment("♪", "three", ""), LyricsMoment.at(lines, 2))
    }

    @Test
    fun theSurpriseSkipsTheGenerationsWithoutSongs() {
        val counts = mapOf(SurpriseEra.ANYTHING to 9, SurpriseEra.GEN_X to 4, SurpriseEra.BETA to 5)
        assertEquals(SurpriseEra.GEN_X, SurpriseWidgets.next(SurpriseEra.ANYTHING, 1, counts))
        assertEquals(SurpriseEra.BETA, SurpriseWidgets.next(SurpriseEra.GEN_X, 1, counts))
        assertEquals(SurpriseEra.ANYTHING, SurpriseWidgets.next(SurpriseEra.BETA, 1, counts))
        assertEquals(SurpriseEra.BETA, SurpriseWidgets.next(SurpriseEra.ANYTHING, -1, counts))
        assertEquals(SurpriseEra.ANYTHING, SurpriseWidgets.next(SurpriseEra.ANYTHING, 1, emptyMap()))
    }
}

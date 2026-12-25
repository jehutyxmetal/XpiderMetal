package com.jehutyx.apps.xpidermetal

import com.jehutyx.apps.xpidermetal.core.model.LrcLine
import com.jehutyx.apps.xpidermetal.core.util.LyricsCues
import com.jehutyx.apps.xpidermetal.core.util.LyricsText
import org.junit.Assert.assertEquals
import org.junit.Test

class LyricsTextTest {

    private val old = listOf(LrcLine(1_000, "one"), LrcLine(2_000, "two"), LrcLine(3_000, "three"))

    private fun times(text: String) = LyricsText.apply(old, text).map { it.timestampMs }

    @Test
    fun sameTextKeepsEverything() = assertEquals(old, LyricsText.apply(old, LyricsText.toPlain(old)))

    @Test
    fun correctedLineKeepsItsTime() = assertEquals(listOf(1_000L, 2_000L, 3_000L), times("one\nTWO!\nthree"))

    @Test
    fun newAndRemovedLinesDontMoveTheOthers() {
        assertEquals(listOf(1_000L, -1L, 2_000L, 3_000L), times("one\nnew\ntwo\nthree"))
        assertEquals(listOf(1_000L, 3_000L), times("one\nthree"))
        assertEquals(emptyList<Long>(), times("\n \n"))
    }

    @Test
    fun pastedTimesReplaceTheOldOnes() = assertEquals(listOf(5_000L), times("[00:05.00]five"))

    @Test
    fun linesWithoutTimeAreSpreadBetweenTheirNeighbors() {
        val lines = listOf(LrcLine(-1, "a"), LrcLine(4_000, "b"), LrcLine(-1, ""), LrcLine(-1, "c"), LrcLine(6_000, "d"), LrcLine(-1, "e"))
        assertEquals(listOf(2_000L, 4_000L, 5_000L, 6_000L, 7_000L), LyricsText.fillTimes(lines, 8_000).map { it.timestampMs })
    }

    @Test
    fun lyricsWithoutTimesStayPlain() {
        val plain = listOf(LrcLine(-1, "a"), LrcLine(-1, ""), LrcLine(-1, "b"))
        assertEquals(plain, LyricsText.fillTimes(plain, 10_000))
    }

    @Test
    fun onlyTitlesOfPartsAreHeadings() {
        assertEquals(
            listOf(true, true, false, false, false),
            listOf("[Verse 1]", "[Chorus: James]", "[Guitar solo]", "♪", "Sing").map(LyricsCues::isHeading)
        )
    }
}

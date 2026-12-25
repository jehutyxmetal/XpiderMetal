package com.jehutyx.apps.xpidermetal

import com.jehutyx.apps.xpidermetal.core.model.LrcLine
import com.jehutyx.apps.xpidermetal.core.model.LrcWord
import com.jehutyx.apps.xpidermetal.core.util.LrcParser
import com.jehutyx.apps.xpidermetal.ui.lyrics.lyricsPosition
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LyricsPositionTest {
    private val lines = listOf(
        LrcLine(1_000L, "one two", listOf(LrcWord(1_000L, "one"), LrcWord(1_130L, "two"))),
        LrcLine(1_260L, "three")
    )

    @Test
    fun `the next change is a word or a line`() {
        assertEquals(1_000L, LrcParser.nextChangeAfter(lines, 0L))
        assertEquals(1_130L, LrcParser.nextChangeAfter(lines, 1_000L))
        assertEquals(1_260L, LrcParser.nextChangeAfter(lines, 1_130L))
        assertNull(LrcParser.nextChangeAfter(lines, 1_260L))
    }

    @Test
    fun `lines and words light up when they begin and not with the next tick`() = runBlocking {
        val start = System.nanoTime()
        val now = { 950L + (System.nanoTime() - start) / 1_000_000L }
        val ticks = flow {
            repeat(5) {
                emit(now())
                delay(100L)
            }
        }
        val seen = lyricsPosition(ticks, lines, now).toList()
        listOf(1_000L, 1_130L, 1_260L).forEach { begins ->
            val late = seen.first { it >= begins } - begins
            assertTrue("$late ms late", late < 40L)
        }
    }

    @Test
    fun `a paused song doesn't move on`() = runBlocking {
        assertEquals(listOf(950L), lyricsPosition(flowOf(950L), lines) { 950L }.toList())
    }
}

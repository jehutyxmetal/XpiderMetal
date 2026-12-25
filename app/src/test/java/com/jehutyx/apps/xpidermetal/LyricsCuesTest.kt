package com.jehutyx.apps.xpidermetal

import com.jehutyx.apps.xpidermetal.core.model.LrcLine
import com.jehutyx.apps.xpidermetal.core.util.LyricsCue
import com.jehutyx.apps.xpidermetal.core.util.LyricsCues
import org.junit.Assert.assertEquals
import org.junit.Test

class LyricsCuesTest {

    @Test
    fun recognizesTheMarksOfInstrumentalParts() {
        listOf("", "  ", "♪", "♪♪♪", "***", "[Instrumental]", "(Intro)", "[Drum solo]", "[Bass Solo: Harris]").forEach {
            assertEquals(it, LyricsCue.MUSIC, LyricsCues.of(it))
        }
        listOf(
            LyricsCues.GUITAR_SOLO_TEXT, "Guitar solo", "[Solo: Hanneman]", "[Lead: King]", "(Solo)", "[Solo de guitarra]",
            "[Kerry King solo]", "(Guitar Solo 2)", "Solo de guitarra"
        ).forEach { assertEquals(it, LyricsCue.GUITAR_SOLO, LyricsCues.of(it)) }
    }

    @Test
    fun whatIsSungIsVoice() {
        listOf(
            "Seek and destroy", "Solo", "Solo tú y yo", "(Solo tú y yo)", "(Lead me home)", "I play my guitar",
            "(Die! Die! Die!)", "666", "[Chorus]", "Break the oath"
        ).forEach { assertEquals(it, LyricsCue.VOICE, LyricsCues.of(it)) }
    }

    @Test
    fun aLongGapIsMusic() {
        val lines = listOf(LrcLine(10_000, "One two three"), LrcLine(14_000, "Four five six"), LrcLine(60_000, "Seven"))
        assertEquals(LyricsCue.MUSIC, LyricsCues.at(lines, -1, 0))
        assertEquals(LyricsCue.VOICE, LyricsCues.at(lines, 0, 13_900))
        assertEquals(LyricsCue.VOICE, LyricsCues.at(lines, 1, 17_000))
        assertEquals(LyricsCue.MUSIC, LyricsCues.at(lines, 1, 30_000))
        assertEquals(LyricsCue.MUSIC, LyricsCues.at(lines, 2, 90_000))
    }
}

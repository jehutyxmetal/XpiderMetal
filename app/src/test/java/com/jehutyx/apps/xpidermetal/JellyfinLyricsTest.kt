package com.jehutyx.apps.xpidermetal

import com.jehutyx.apps.xpidermetal.core.model.LyricsSourceType
import com.jehutyx.apps.xpidermetal.core.util.JellyfinLyrics
import com.jehutyx.apps.xpidermetal.core.util.JellyfinLyrics.Cue
import com.jehutyx.apps.xpidermetal.core.util.JellyfinLyrics.Line
import com.jehutyx.apps.xpidermetal.core.util.LrcParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class JellyfinLyricsTest {
    private fun local(text: String) = LrcParser.parse(text, LyricsSourceType.LOCAL_LRC)

    @Test
    fun syncedLinesKeepTheirTimes() {
        val lyrics = JellyfinLyrics.parse(listOf(Line("One", 1_500), Line("", 3_000), Line("Two", 4_250)))!!
        assertTrue(lyrics.isSynced)
        assertEquals(listOf(1_500L, 3_000L, 4_250L), lyrics.lines.map { it.timestampMs })
        assertEquals("[00:01.50]One\n[00:03.00]\n[00:04.25]Two", lyrics.rawText)
    }

    @Test
    fun textWithoutTimesIsPlain() {
        assertFalse(JellyfinLyrics.parse(listOf(Line("One", null), Line("Two", null)))!!.isSynced)
        assertFalse(JellyfinLyrics.parse(listOf(Line("One", 0), Line("Two", 0)))!!.isSynced)
        assertNull(JellyfinLyrics.parse(emptyList()))
        assertNull(JellyfinLyrics.parse(listOf(Line(" ", null))))
    }

    @Test
    fun cuesBecomeWords() {
        val line = Line("Blood fire", 1_000, listOf(Cue(0, 6, 1_000), Cue(6, 99, 1_500)))
        val words = JellyfinLyrics.parse(listOf(line))!!.lines.single().words
        assertEquals(listOf("Blood" to 1_000L, "fire" to 1_500L), words.map { it.text to it.timestampMs })
        assertFalse(JellyfinLyrics.parse(listOf(line.copy(cues = line.cues.take(1))))!!.isEnhanced)
    }

    @Test
    fun theOffsetIsAppliedBeforeSending() {
        assertEquals("[00:01.50]One\n", JellyfinLyrics.toFile(local("[ar:Band]\n[offset:500]\n[00:02.00]One")))
        assertEquals("One\n\nTwo\n", JellyfinLyrics.toFile(local("One\r\n\r\nTwo")))
    }

    @Test
    fun comparesWhatIsSeenAndHeard() {
        val mine = local("[00:01.50]One  fire\n[00:03.00]\n[00:04.257]Two")
        val theirs = JellyfinLyrics.parse(listOf(Line("One fire", 1_500), Line("Two", 4_250)))!!
        assertTrue(JellyfinLyrics.areSame(mine, theirs))
        assertFalse(JellyfinLyrics.areSame(local("[00:01.60]One fire\n[00:04.25]Two"), theirs))
        assertFalse(JellyfinLyrics.areSame(local("[00:01.50]One\n[00:04.25]Two"), theirs))
        assertFalse(JellyfinLyrics.areSame(local("One fire\nTwo"), theirs))
    }
}

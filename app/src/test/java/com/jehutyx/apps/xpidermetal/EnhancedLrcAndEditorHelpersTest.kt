package com.jehutyx.apps.xpidermetal

import com.jehutyx.apps.xpidermetal.core.model.LrcLine
import com.jehutyx.apps.xpidermetal.core.model.LyricsSourceType
import com.jehutyx.apps.xpidermetal.core.util.LrcParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EnhancedLrcAndEditorHelpersTest {

    @Test
    fun findsActiveWordIndexInEnhancedLrcLine() {
        val raw = "[00:10.00]<00:10.00>Black <00:10.50>metal <00:11.20>ist <00:11.60>Krieg"
        val parsed = LrcParser.parse(raw, LyricsSourceType.LOCAL_LRC)
        val line = parsed.lines.first()

        assertEquals(-1, LrcParser.findActiveWordIndex(line, 9_500L))
        assertEquals(0, LrcParser.findActiveWordIndex(line, 10_100L))
        assertEquals(1, LrcParser.findActiveWordIndex(line, 10_900L))
        assertEquals(2, LrcParser.findActiveWordIndex(line, 11_300L))
        assertEquals(3, LrcParser.findActiveWordIndex(line, 14_000L))
    }

    @Test
    fun interpolatesWordTimestampsAndSerializesEnhancedLrc() {
        val line = LrcLine(timestampMs = 20_000L, text = "Seek and destroy")
        val enhanced = LrcParser.interpolateWordTimestamps(line, nextLineTimestampMs = 23_150L)
        assertTrue(enhanced.isEnhanced)
        assertEquals(3, enhanced.words.size)
        assertEquals(20_000L, enhanced.words[0].timestampMs)
        assertEquals("Seek", enhanced.words[0].text)
        assertEquals("destroy", enhanced.words[2].text)
        assertTrue(enhanced.words[1].timestampMs > enhanced.words[0].timestampMs)
        assertTrue(enhanced.words[2].timestampMs > enhanced.words[1].timestampMs)

        val serialized = LrcParser.serialize(listOf(enhanced), synced = true)
        assertTrue(serialized.contains("[00:20.00]<00:20.00>Seek"))
        assertTrue(serialized.contains("<00:21.00>and"))
    }

    @Test
    fun parsesUserTimestampInputsAndStripsTimestampsCleanly() {
        assertEquals(83_450L, LrcParser.parseTimestampInput("01:23.45"))
        assertEquals(83_450L, LrcParser.parseTimestampInput("[1:23.45]"))
        assertEquals(65_000L, LrcParser.parseTimestampInput("01:05"))
        assertNull(LrcParser.parseTimestampInput("invalid"))

        val raw = """
            [ar:Iron Maiden]
            [00:05.00]<00:05.00>Run <00:05.40>to <00:05.70>the <00:06.00>hills
            [00:10.00]Run for your lives
        """.trimIndent()
        val stripped = LrcParser.stripTimestamps(raw)
        assertEquals("Run to the hills\nRun for your lives", stripped)
    }
}

package com.jehutyx.apps.xpidermetal

import com.jehutyx.apps.xpidermetal.data.ai.ForcedLyricsAligner
import com.jehutyx.apps.xpidermetal.data.ai.TimedWord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ForcedLyricsAlignerTest {

    @Test
    fun alignsNoisyMetalTranscriptToKnownLyricsAndInterpolatesGrowledLine() {
        val knownLyrics = """
            Inside Crystal Mountain
            Evil takes its form
            Commandments are forged in stone
        """.trimIndent()

        // Simulate Whisper catching line 1 & line 3 clearly while missing growled line 2
        val asrWords = listOf(
            TimedWord("Inside", 10_000L, 10_400L),
            TimedWord("Crystal", 10_500L, 11_000L),
            TimedWord("Mountan", 11_100L, 11_700L), // fuzzy match for "Mountain"
            TimedWord("Commandments", 20_000L, 20_700L),
            TimedWord("are", 20_800L, 21_000L),
            TimedWord("forged", 21_100L, 21_500L),
            TimedWord("in", 21_600L, 21_800L),
            TimedWord("stone", 21_900L, 22_400L)
        )

        val aligned = ForcedLyricsAligner.alignTranscriptToKnownLyrics(
            knownPlainLyrics = knownLyrics,
            timedWords = asrWords,
            trackDurationMs = 30_000L,
            produceEnhancedLrc = true
        )

        assertEquals(3, aligned.size)
        assertEquals(10_000L, aligned[0].timestampMs)
        assertEquals(20_000L, aligned[2].timestampMs)
        // Unmatched middle line should be interpolated cleanly between 10s and 20s
        assertTrue(aligned[1].timestampMs in 11_000L..19_000L)
        // Enhanced LRC words populated for karaoke
        assertTrue(aligned[0].isEnhanced)
        assertEquals(3, aligned[0].words.size)
        assertEquals(10_500L, aligned[0].words[1].timestampMs)
    }

    @Test
    fun offlineVocalEnvelopeAlignerSkipsLongInstrumentalIntro() {
        // 100 frames @ 100ms = 10s track: 0..3s silent intro, 3..8s active vocals, 8..10s outro
        val scores = FloatArray(100) { idx ->
            when (idx) {
                in 30..79 -> 0.85f
                else -> 0.05f
            }
        }
        val knownLyrics = """
            Freezing moon
            Follow the freezing moon
        """.trimIndent()

        val aligned = ForcedLyricsAligner.alignLyricsWithVocalEnvelope(
            knownPlainLyrics = knownLyrics,
            vocalScores = scores,
            frameStepMs = 100,
            trackDurationMs = 10_000L,
            produceEnhancedLrc = true
        )

        assertEquals(2, aligned.size)
        // First vocal line should start around ~3s (after instrumental intro), not at 0s
        assertTrue("Expected start near 3000ms, got ${aligned[0].timestampMs}", aligned[0].timestampMs in 2600L..3400L)
        assertTrue(aligned[1].timestampMs > aligned[0].timestampMs)
        assertTrue(aligned[0].isEnhanced)
    }
}

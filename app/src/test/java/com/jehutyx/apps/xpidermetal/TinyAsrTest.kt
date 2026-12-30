package com.jehutyx.apps.xpidermetal

import com.jehutyx.apps.xpidermetal.data.ai.ForcedLyricsAligner
import com.jehutyx.apps.xpidermetal.data.ai.TimedWord
import com.jehutyx.apps.xpidermetal.data.ai.TinyAsrDecoding
import com.jehutyx.apps.xpidermetal.data.ai.TinyAsrDecoding.Token
import com.jehutyx.apps.xpidermetal.data.ai.TinyAsrDecoding.Window
import com.jehutyx.apps.xpidermetal.data.ai.TinyAsrFeatures
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.sin

class TinyAsrTest {

    @Test
    fun `hears the same as the original in Python`() {
        val sound = FloatArray(16_000) {
            val t = it / 16_000.0
            (0.4 * sin(2 * PI * 440 * t) + 0.2 * sin(2 * PI * (1_000 + 1_500 * t) * t) + 0.05).toFloat()
        }
        val features = TinyAsrFeatures.of(sound)
        assertEquals(100 * TinyAsrFeatures.BANDS, features.size)
        // Calculated with onnx-asr
        mapOf(
            (0 to 0) to -4.713313f, (0 to 40) to -1.1700563f, (3 to 13) to 2.6554773f, (50 to 20) to -7.325897f,
            (50 to 79) to -15.942385f, (99 to 5) to -2.6874583f, (99 to 60) to 4.9696026f
        ).forEach { (place, expected) ->
            assertEquals("$place", expected, features[place.first * TinyAsrFeatures.BANDS + place.second], 0.02f)
        }
    }

    @Test
    fun `the windows keep each moment once`() {
        for (duration in listOf(500L, 20_000L, 20_001L, 35_000L, 248_123L)) {
            val windows = TinyAsrDecoding.windows(duration)
            assertEquals(0L, windows.first().keepFromMs)
            assertEquals(duration, windows.last().endMs)
            assertEquals(Long.MAX_VALUE, windows.last().keepToMs)
            windows.zipWithNext { a, b -> assertEquals(a.keepToMs, b.keepFromMs) }
            assertTrue(windows.all { it.endMs - it.startMs <= TinyAsrDecoding.WINDOW_MS })
        }
        assertTrue(TinyAsrDecoding.windows(0L).isEmpty())
    }

    @Test
    fun `takes the likely tokens of the language and goes on after a blank or three tokens`() {
        val spanish = checkNotNull(TinyAsrDecoding.languageId("es"))
        // By steps: a word, then nothing. The Italian token is louder but doesn't count
        val asked = mutableListOf<Pair<Int, Int>>()
        val tokens = TinyAsrDecoding.tokens(3, spanish, { a, b -> (a to b).also { asked += it } }) { step, (_, last) ->
            FloatArray(4_128).also { scores ->
                scores[2_100] = 9f
                val wanted = when {
                    step == 0 && last == 0 -> 1_066
                    step == 0 && last == 1_066 -> 12
                    step == 2 -> 50
                    else -> 0
                }
                scores[wanted] = 5f
            }
        }
        // The 12 marks the end of a turn: the model has to know it, but it is not text
        assertEquals(listOf(Token(1_066, 0), Token(50, 2), Token(50, 2), Token(50, 2)), tokens)
        assertEquals(listOf(0 to 0, 0 to 1_066, 1_066 to 12), asked.take(3))
    }

    @Test
    fun `joins the pieces in words with their time and leaves out the edges`() {
        val vocabulary = listOf("<blk>", "▁cry", "stal", "▁moun", "tain", ",")
        val tokens = listOf(Token(1, 10), Token(2, 12), Token(3, 100), Token(4, 105), Token(5, 106), Token(1, 490))
        val words = TinyAsrDecoding.words(tokens, vocabulary, Window(15_000, 35_000, 17_500, 32_500))
        assertEquals(listOf(TimedWord("mountain,", 19_000, 19_280)), words)
    }

    @Test
    fun `only knows some languages`() {
        assertEquals(0, TinyAsrDecoding.languageId("en"))
        assertEquals(3, TinyAsrDecoding.languageId("pt-BR"))
        assertNull(TinyAsrDecoding.languageId("de"))
    }

    @Test
    fun `a few words by chance are not enough`() {
        val lyrics = (1..10).joinToString("\n") { "forged beneath mountain number$it" }
        fun words(vararg text: String) = text.mapIndexed { i, word -> TimedWord(word, i * 1_000L, i * 1_000L + 300) }
        assertFalse(TinyAsrDecoding.recognizedEnough(ForcedLyricsAligner.recognizedFraction(lyrics, words("yeah", "mountain"))))
        assertTrue(TinyAsrDecoding.recognizedEnough(ForcedLyricsAligner.recognizedFraction(lyrics, words("Forged", "beneath", "mountan", "forged"))))
        assertEquals(0f, ForcedLyricsAligner.recognizedFraction("", words("yeah")), 0f)
    }
}

package com.jehutyx.apps.xpidermetal

import com.jehutyx.apps.xpidermetal.core.audio.VoicePieces
import com.jehutyx.apps.xpidermetal.core.util.Mood
import com.jehutyx.apps.xpidermetal.data.ai.MoodAiService
import com.jehutyx.apps.xpidermetal.data.ai.OllamaClient
import com.jehutyx.apps.xpidermetal.data.ai.TimedWord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder

class OllamaTest {
    @Test
    fun theAddressCanBeWrittenInAnyWay() {
        fun url(text: String) = OllamaClient.baseUrl(text)?.toString()
        assertEquals("http://192.168.1.20:11434/", url(" 192.168.1.20 "))
        assertEquals("http://192.168.1.20:8080/", url("192.168.1.20:8080"))
        assertEquals("http://mac.local:11434/", url("http://mac.local/"))
        assertEquals("http://mac.local/", url("http://mac.local:80"))
        assertEquals("https://ollama.example.com/", url("https://ollama.example.com"))
        assertEquals("https://example.com/ollama", url("https://example.com/ollama/"))
        assertEquals("http://[fd00::1]:11434/", url("http://[fd00::1]"))
        assertNull(url(" "))
        assertNull(url("not an address"))
    }

    @Test
    fun knowsWhatEachModelCanDo() {
        // As Ollama 0.40 answers
        val models = OllamaClient.parseModels(
            """{"models":[
            {"name":"qwen3:4b","details":{"family":"qwen3"},"capabilities":["completion","tools","thinking"]},
            {"name":"gemma4:e2b","capabilities":["completion","vision","audio"]},
            {"name":"embeddinggemma","capabilities":["embedding"]},
            {"name":"gpt-oss:120b-cloud","remote_host":"https://ollama.com:443","capabilities":["completion"]}]}"""
        ).associateBy { it.name }
        assertEquals(4, models.size)
        assertFalse(models.getValue("qwen3:4b").hears)
        assertTrue(models.getValue("gemma4:e2b").run { hears && writes && !isCloud })
        assertFalse(models.getValue("embeddinggemma").writes)
        assertTrue(models.getValue("gpt-oss:120b-cloud").isCloud)
        // An old server does not tell it
        assertTrue(OllamaClient.parseModels("""{"models":[{"name":"llama3"}]}""").single().hears)
        assertTrue(OllamaClient.parseModels("<html>").isEmpty())
    }

    @Test
    fun readsBothKindsOfErrors() {
        assertEquals("model 'nope' not found", OllamaClient.errorOf("""{"error":"model 'nope' not found"}"""))
        assertEquals("no audio", OllamaClient.errorOf("""{"error":{"message":"no audio","type":"invalid_request_error"}}"""))
        assertNull(OllamaClient.errorOf("Bad gateway"))
    }

    @Test
    fun readsTheMoodOfOllama() {
        assertEquals(Mood.MELANCHOLY, MoodAiService.parseMood("""{ "mood": "MELANCHOLY", "reason": "Doom." }""")?.mood)
        assertNull(MoodAiService.parseMood("I think you are sad"))
    }

    @Test
    fun cutsWhereNobodySings() {
        // Voice, except in the frames from 70 to 80 and from 150 on
        val voice = FloatArray(200) { if (it in 70..80 || it >= 150) 0f else 1f }
        val pieces = VoicePieces.cut(voice, shortest = 50, longest = 100)
        assertEquals(0..69, pieces.first())
        assertEquals(149, pieces.last().last)
        assertTrue(pieces.all { it.last - it.first < 100 })
        assertEquals(139, pieces.sumOf { it.last - it.first + 1 })
        assertTrue(VoicePieces.cut(FloatArray(200), 50, 100).isEmpty())
        assertTrue(VoicePieces.cut(FloatArray(0), 50, 100).isEmpty())
    }

    @Test
    fun writesAWavFile() {
        val wav = VoicePieces.wav(floatArrayOf(9f, 0f, 1f, -1f, 9f), 1, 4, 16_000)
        val buffer = ByteBuffer.wrap(wav).order(ByteOrder.LITTLE_ENDIAN)
        assertEquals(44 + 6, wav.size)
        assertEquals("RIFF", String(wav, 0, 4))
        assertEquals("WAVEfmt ", String(wav, 8, 8))
        assertEquals(wav.size - 8, buffer.getInt(4))
        assertEquals(16_000, buffer.getInt(24))
        assertEquals(6, buffer.getInt(40))
        assertEquals(listOf<Short>(0, 32_767, -32_767), List(3) { buffer.getShort(44 + it * 2) })
    }

    @Test
    fun spreadsTheWordsOfAPiece() {
        val words = TimedWord.spread(" Into the  void\n", 1_000L, 4_000L)
        assertEquals(listOf("Into", "the", "void"), words.map { it.text })
        assertEquals(listOf(1_000L, 2_000L, 3_000L), words.map { it.startMs })
        assertEquals(4_000L, words.last().endMs)
        assertTrue(TimedWord.spread("", 0L, 10L).isEmpty())
    }
}

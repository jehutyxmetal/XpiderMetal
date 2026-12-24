package com.xpidermetal.app

import com.xpidermetal.app.core.model.AiSyncEngine
import com.xpidermetal.app.core.model.AudioFormat
import com.xpidermetal.app.core.model.MoodSource
import com.xpidermetal.app.core.model.Track
import com.xpidermetal.app.core.model.moodSource
import com.xpidermetal.app.core.util.Mood
import com.xpidermetal.app.data.ai.MoodAiService
import com.xpidermetal.app.data.ai.SongImageAiService
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Base64
import java.util.Locale

class AiRequestsTest {
    private val track = Track(
        id = 1L, contentUri = "content://private/1", title = "T1", artist = "Band", album = "Al", albumId = 1,
        albumArtUri = null, genre = "Doom", durationMs = 1000, trackNumber = 1, year = 2000, folderPath = "Music/Secret",
        fileName = "", format = AudioFormat.MP3, bitrateKbps = 0, sizeBytes = 0, dateAddedSec = 0
    )

    @Test
    fun `only those that can write tell a mood`() {
        assertEquals(MoodSource.GEMINI, AiSyncEngine.GEMINI_AUDIO.moodSource)
        assertEquals(MoodSource.OPENAI, AiSyncEngine.OPENAI_WHISPER.moodSource)
        assertEquals(MoodSource.OLLAMA, AiSyncEngine.OLLAMA.moodSource)
        assertNull(AiSyncEngine.WHISPERX_SERVER.moodSource)
        assertNull(AiSyncEngine.LOCAL_ON_DEVICE.moodSource)
    }

    @Test
    fun `asks OpenAI for a mood and reads it`() {
        val body = Json.parseToJsonElement(MoodAiService.openAiBody(listOf(track), Locale.ENGLISH)).jsonObject
        val question = body["messages"]!!.jsonArray.single().jsonObject["content"]!!.jsonPrimitive.content
        assertTrue(track.title in question)
        val answer = """{"choices":[{"message":{"content":"{\"mood\":\"EPIC\",\"reason\":\" Big. \"}"}}]}"""
        assertEquals(Mood.EPIC to "Big.", MoodAiService.parseOpenAi(answer)?.let { it.mood to it.reason })
        assertNull(MoodAiService.parseOpenAi("""{"error":{}}"""))
    }

    @Test
    fun `asks Gemini for an image of the lyrics`() {
        val body = Json.parseToJsonElement(SongImageAiService.requestBody(track, "A \"line\"\n" + "x".repeat(10_000))).jsonObject
        val prompt = body["contents"]!!.jsonArray.single().jsonObject["parts"]!!.jsonArray.single().jsonObject["text"]!!.jsonPrimitive.content
        assertTrue("A \"line\"" in prompt && track.title in prompt)
        assertTrue(prompt.length < 7_000)
    }

    @Test
    fun `takes the finished image and not the drafts`() {
        fun part(bytes: ByteArray, isThought: Boolean) =
            """{"thought":$isThought,"inlineData":{"mimeType":"image/png","data":"${Base64.getEncoder().encodeToString(bytes)}"}}"""
        val answer = """{"candidates":[{"content":{"parts":[{"text":"Here"},${part(byteArrayOf(7, 8), false)},${part(byteArrayOf(1), true)}]}}]}"""
        assertArrayEquals(byteArrayOf(7, 8), SongImageAiService.parse(answer))
        assertNull(SongImageAiService.parse("""{"candidates":[{"finishReason":"IMAGE_SAFETY"}]}"""))
        assertNull(SongImageAiService.parse("""{"candidates":[{"content":{"parts":[{"text":"No"}]}}]}"""))
    }
}

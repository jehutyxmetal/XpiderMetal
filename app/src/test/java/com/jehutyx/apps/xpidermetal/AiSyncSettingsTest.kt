package com.jehutyx.apps.xpidermetal

import com.jehutyx.apps.xpidermetal.core.model.AiSyncEngine
import com.jehutyx.apps.xpidermetal.core.model.AiSyncSettings
import com.jehutyx.apps.xpidermetal.core.model.MoodSource
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AiSyncSettingsTest {

    @Test
    fun aCloudEngineNeedsItsOwnKey() {
        assertFalse(AiSyncSettings().isReady)
        assertTrue(AiSyncSettings(geminiApiKey = "k").isReady)
        assertFalse(AiSyncSettings(preferredEngine = AiSyncEngine.OPENAI_WHISPER, geminiApiKey = "k").isReady)
        assertFalse(AiSyncSettings(preferredEngine = AiSyncEngine.WHISPERX_SERVER).isReady)
    }

    @Test
    fun theOneOfThePhoneIsAlwaysReady() {
        assertTrue(AiSyncSettings(preferredEngine = AiSyncEngine.LOCAL_ON_DEVICE).isReady)
    }

    @Test
    fun ollamaNeedsAServerAndAModelForEachUse() {
        val server = AiSyncSettings(preferredEngine = AiSyncEngine.OLLAMA, ollamaUrl = "192.168.1.20")
        assertFalse(server.isReady)
        assertTrue(server.copy(ollamaLyricsModel = "gemma4:e2b").isReady)
        assertFalse(server.copy(ollamaLyricsModel = "gemma4:e2b").isReadyFor(MoodSource.OLLAMA))
        assertTrue(server.copy(ollamaMoodModel = "qwen3:4b").isReadyFor(MoodSource.OLLAMA))
    }
}

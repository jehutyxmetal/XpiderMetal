package com.xpidermetal.app

import com.xpidermetal.app.core.model.AiSyncEngine
import com.xpidermetal.app.core.model.AiSyncSettings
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
}

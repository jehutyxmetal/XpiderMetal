package com.jehutyx.apps.xpidermetal.data.ai

import android.util.Log
import com.jehutyx.apps.xpidermetal.core.model.GeminiUsage
import com.jehutyx.apps.xpidermetal.data.prefs.AppSettingsRepository
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

/** Counts the tokens of every answer of Gemini, also of those that are of no use to the app. */
@Singleton
class GeminiUsageTracker @Inject constructor(private val settingsRepository: AppSettingsRepository) {
    /** What [answer] used, or null if it doesn't tell it. */
    suspend fun count(answer: String): GeminiUsage? {
        val usage = GeminiUsageReader.read(answer) ?: return null
        try {
            // They are used even if the user no longer waits for the answer
            withContext(NonCancellable) { settingsRepository.addGeminiUsage(usage) }
        } catch (e: IOException) {
            Log.w("GeminiUsage", "The tokens could not be saved", e)
        }
        return usage
    }
}

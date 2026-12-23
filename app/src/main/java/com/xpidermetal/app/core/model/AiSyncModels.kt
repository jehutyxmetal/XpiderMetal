package com.xpidermetal.app.core.model

import androidx.annotation.StringRes
import com.xpidermetal.app.R

enum class AiSyncEngine(@StringRes val nameRes: Int, @StringRes val subtitleRes: Int) {
    GEMINI_AUDIO(R.string.engine_gemini, R.string.engine_gemini_desc),
    OPENAI_WHISPER(R.string.engine_openai, R.string.engine_openai_desc),
    WHISPERX_SERVER(R.string.engine_whisperx, R.string.engine_whisperx_desc),
    LOCAL_ON_DEVICE(R.string.engine_local, R.string.engine_local_desc)
}

data class LocalAiModelSpec(
    val id: String,
    val displayName: String,
    val approxSizeMb: Int,
    @StringRes val descriptionRes: Int,
    val downloadUrl: String,
    val fileName: String
) {
    companion object {
        const val SILERO_VAD_ID = "silero_vad_v5"

        /**
         * On-demand downloadable quantized ONNX models stored in app internal storage (`filesDir/ai_models/`)
         * so the Play Store APK stays lightweight.
         */
        val Catalog: List<LocalAiModelSpec> = listOf(
            LocalAiModelSpec(
                id = SILERO_VAD_ID,
                displayName = "Silero VAD v5",
                approxSizeMb = 2,
                descriptionRes = R.string.model_silero_desc,
                // Pinned: the inputs the app sends are the ones this version expects
                downloadUrl = "https://github.com/snakers4/silero-vad/raw/v5.1.2/src/silero_vad/data/silero_vad.onnx",
                fileName = "silero_vad_v5.onnx"
            )
        )
    }
}

data class AiSyncSettings(
    val preferredEngine: AiSyncEngine = AiSyncEngine.GEMINI_AUDIO,
    val geminiApiKey: String = "",
    val geminiModel: String = "gemini-2.5-flash",
    val openAiApiKey: String = "",
    val whisperXServerUrl: String = "",
    val whisperXAuthToken: String = "",
    val generateEnhancedWordTimings: Boolean = true
) {
    fun isReady(engine: AiSyncEngine): Boolean = when (engine) {
        AiSyncEngine.GEMINI_AUDIO -> geminiApiKey.isNotBlank()
        AiSyncEngine.OPENAI_WHISPER -> openAiApiKey.isNotBlank()
        AiSyncEngine.WHISPERX_SERVER -> whisperXServerUrl.isNotBlank()
        AiSyncEngine.LOCAL_ON_DEVICE -> true
    }

    /** The preferred one, or the one of the phone if that one still needs a key. */
    val usableEngine: AiSyncEngine
        get() = preferredEngine.takeIf(::isReady) ?: AiSyncEngine.LOCAL_ON_DEVICE
}

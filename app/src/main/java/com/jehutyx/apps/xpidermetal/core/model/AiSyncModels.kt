package com.jehutyx.apps.xpidermetal.core.model

import androidx.annotation.StringRes
import com.jehutyx.apps.xpidermetal.R

enum class AiSyncEngine(@StringRes val nameRes: Int, @StringRes val subtitleRes: Int) {
    GEMINI_AUDIO(R.string.engine_gemini, R.string.engine_gemini_desc),
    OPENAI_WHISPER(R.string.engine_openai, R.string.engine_openai_desc),
    OLLAMA(R.string.engine_ollama, R.string.engine_ollama_desc),
    LOCAL_APP(R.string.engine_local_app, R.string.engine_local_app_desc),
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
    val ollamaUrl: String = "",
    /** One that can listen. */
    val ollamaLyricsModel: String = "",
    val ollamaMoodModel: String = "",
    /** An AI app of the phone, that only knows how to write. */
    val localApp: LocalAiApp = LocalAiApp.POCKETPAL,
    val localUrl: String = localApp.address,
    /** Empty for the one that the app has loaded. */
    val localModel: String = "",
    val localApiKey: String = "",
    /** Of LLM Hub or a Stable Diffusion server. With it, the images are not asked to Gemini. */
    val localImageUrl: String = "",
    val localImageKey: String = "",
    val whisperXServerUrl: String = "",
    val whisperXAuthToken: String = "",
    val generateEnhancedWordTimings: Boolean = true
) {
    /** Whether the chosen one has the key or the address that it needs. */
    val isReady: Boolean get() = when (preferredEngine) {
        AiSyncEngine.GEMINI_AUDIO -> geminiApiKey.isNotBlank()
        AiSyncEngine.OPENAI_WHISPER -> openAiApiKey.isNotBlank()
        AiSyncEngine.OLLAMA -> ollamaUrl.isNotBlank() && ollamaLyricsModel.isNotBlank()
        AiSyncEngine.WHISPERX_SERVER -> whisperXServerUrl.isNotBlank()
        // The lyrics are done as without connection, because these don't listen
        AiSyncEngine.LOCAL_APP, AiSyncEngine.LOCAL_ON_DEVICE -> true
    }

    fun isReadyFor(source: MoodSource): Boolean = when (source) {
        MoodSource.PHONE -> true
        MoodSource.GEMINI -> geminiApiKey.isNotBlank()
        MoodSource.OPENAI -> openAiApiKey.isNotBlank()
        MoodSource.LOCAL_APP -> localUrl.isNotBlank()
        MoodSource.OLLAMA -> ollamaUrl.isNotBlank() && ollamaMoodModel.isNotBlank()
    }
}

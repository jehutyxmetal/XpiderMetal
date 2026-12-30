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

data class LocalAiModelFile(
    val name: String,
    val url: String,
    /** If it is known, a file that is not exactly the expected one is not installed. */
    val sha256: String? = null,
    val sizeBytes: Long? = null
)

data class LocalAiModelSpec(
    val id: String,
    val displayName: String,
    val approxSizeMb: Int,
    @StringRes val descriptionRes: Int,
    val files: List<LocalAiModelFile>
) {
    companion object {
        const val SILERO_VAD_ID = "silero_vad_v5"
        const val TINY_ASR_ID = "tinyasr_en_es_it_pt"
        const val TINY_ASR_ENCODER = "tinyasr_encoder.int4.onnx"
        const val TINY_ASR_DECODER = "tinyasr_decoder.int4.onnx"
        const val TINY_ASR_JOINER = "tinyasr_joiner.int4.onnx"
        const val TINY_ASR_TOKENS = "tinyasr_tokens.json"

        /** Always the same version, which is the one that the app knows how to use. */
        private const val TINY_ASR_URL =
            "https://huggingface.co/istupakov/tinyasr-onnx/resolve/86d0678ca1338824e6229c982fe08586fa0dc9db/en-es-it-pt"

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
                files = listOf(
                    LocalAiModelFile(
                        name = "silero_vad_v5.onnx",
                        url = "https://github.com/snakers4/silero-vad/raw/v5.1.2/src/silero_vad/data/silero_vad.onnx"
                    )
                )
            ),
            LocalAiModelSpec(
                id = TINY_ASR_ID,
                displayName = "TinyASR",
                approxSizeMb = 47,
                descriptionRes = R.string.model_tinyasr_desc,
                files = listOf(
                    LocalAiModelFile(
                        TINY_ASR_ENCODER, "$TINY_ASR_URL/encoder.int4.onnx",
                        "5bedde8ca40dfc3d89088d703a093bddfd95fa8470a99584963779bc44f869a0", 42_566_985
                    ),
                    LocalAiModelFile(
                        TINY_ASR_DECODER, "$TINY_ASR_URL/decoder.int4.onnx",
                        "f774b87357e47877a2e50aa7138149f5cdd176782087a0927b10535b4cbf5868", 2_400_814
                    ),
                    LocalAiModelFile(
                        TINY_ASR_JOINER, "$TINY_ASR_URL/joiner.int4.onnx",
                        "fe8ee2bb7cc35ed28dadae3dfa564c506fde9a0e5013fdd9d776a8b74150e77d", 2_152_402
                    ),
                    LocalAiModelFile(
                        TINY_ASR_TOKENS, "$TINY_ASR_URL/tokens.json",
                        "cc4e4f55f92782678576ee99898a2fe25e55600481f00598aa5e147254223d37", 44_997
                    )
                )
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

package com.xpidermetal.app.core.model

enum class AiSyncEngine(val displayName: String, val subtitle: String) {
    GEMINI_AUDIO(
        "Gemini Audio API (Nube)",
        "Máxima precisión en black/death metal: alinea audio real con la letra conocida"
    ),
    OPENAI_WHISPER(
        "OpenAI Whisper API (Nube)",
        "Timestamps por palabra + alineación forzada contra tu letra conocida"
    ),
    WHISPERX_SERVER(
        "Servidor propio WhisperX",
        "Tu PC/servidor local con WhisperX/Demucs (HTTP multipart)"
    ),
    LOCAL_ON_DEVICE(
        "Local On-Device (Offline)",
        "Modelo ONNX descargable bajo demanda + detector vocal local sin internet"
    )
}

data class LocalAiModelSpec(
    val id: String,
    val displayName: String,
    val approxSizeMb: Int,
    val description: String,
    val downloadUrl: String,
    val fileName: String
) {
    companion object {
        /**
         * On-demand downloadable quantized ONNX models stored in app internal storage (`filesDir/ai_models/`)
         * so the Play Store APK stays lightweight.
         */
        val Catalog: List<LocalAiModelSpec> = listOf(
            LocalAiModelSpec(
                id = "silero_vad_v5",
                displayName = "Silero VAD v5 (Detector vocal ligero)",
                approxSizeMb = 2,
                description = "Detecta voz/guturales vs intros instrumentales y solos de guitarra con ONNX Runtime (~2 MB).",
                downloadUrl = "https://github.com/snakers4/silero-vad/raw/master/src/silero_vad/data/silero_vad.onnx",
                fileName = "silero_vad_v5.onnx"
            ),
            LocalAiModelSpec(
                id = "whisper_tiny_int8",
                displayName = "Whisper Tiny Int8 (Encoder ONNX)",
                approxSizeMb = 42,
                description = "Modelo Whisper cuantizado compacto para alineación offline rápida (~42 MB).",
                downloadUrl = "https://huggingface.co/csukuangfj/sherpa-onnx-whisper-tiny/resolve/main/tiny-encoder.int8.onnx",
                fileName = "whisper_tiny_encoder.int8.onnx"
            ),
            LocalAiModelSpec(
                id = "whisper_base_int8",
                displayName = "Whisper Base Int8 (Multilingüe)",
                approxSizeMb = 82,
                description = "Mayor precisión en inglés, español, latín y alemán/nórdico (~82 MB).",
                downloadUrl = "https://huggingface.co/csukuangfj/sherpa-onnx-whisper-base/resolve/main/base-encoder.int8.onnx",
                fileName = "whisper_base_encoder.int8.onnx"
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
    val selectedLocalModelId: String = LocalAiModelSpec.Catalog.first().id,
    val generateEnhancedWordTimings: Boolean = true
)

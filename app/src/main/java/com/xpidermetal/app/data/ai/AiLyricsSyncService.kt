package com.xpidermetal.app.data.ai

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import android.content.Context
import android.net.Uri
import android.util.Base64
import com.xpidermetal.app.core.model.AiSyncEngine
import com.xpidermetal.app.core.model.AiSyncSettings
import com.xpidermetal.app.core.model.AudioFormat
import com.xpidermetal.app.core.model.LrcLine
import com.xpidermetal.app.core.model.LyricsSourceType
import com.xpidermetal.app.core.model.Track
import com.xpidermetal.app.core.util.LrcParser
import com.xpidermetal.app.data.prefs.AppSettingsRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.File
import java.nio.FloatBuffer
import java.nio.LongBuffer
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

data class AiSyncResult(
    val lines: List<LrcLine>,
    val engineUsed: AiSyncEngine,
    val note: String
)

/**
 * Multi-engine AI Auto-Synchronization orchestrator for XpiderMetal:
 * - [AiSyncEngine.GEMINI_AUDIO]: Multimodal forced alignment sending audio + known lyrics
 * - [AiSyncEngine.OPENAI_WHISPER]: Whisper verbose_json word timestamps + Needleman-Wunsch forced alignment
 * - [AiSyncEngine.WHISPERX_SERVER]: Self-hosted WhisperX HTTP endpoint + forced alignment
 * - [AiSyncEngine.LOCAL_ON_DEVICE]: Offline 16kHz PCM decode + ONNX Runtime Silero VAD / acoustic envelope alignment
 */
@Singleton
class AiLyricsSyncService @Inject constructor(
    @ApplicationContext private val context: Context,
    private val baseHttpClient: OkHttpClient,
    private val settingsRepository: AppSettingsRepository,
    private val pcmDecoder: AudioPcmDecoder,
    private val localModelManager: LocalModelManager
) {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    private val aiHttpClient: OkHttpClient by lazy {
        baseHttpClient.newBuilder()
            .connectTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(120, TimeUnit.SECONDS)
            .readTimeout(180, TimeUnit.SECONDS)
            .build()
    }

    suspend fun autoSync(
        track: Track,
        knownPlainLyrics: String,
        overrideEngine: AiSyncEngine? = null
    ): Result<AiSyncResult> = withContext(Dispatchers.IO) {
        val settings = settingsRepository.aiSyncSettings.first()
        val engine = overrideEngine ?: settings.preferredEngine
        val cleanPlain = LrcParser.stripTimestamps(knownPlainLyrics)

        runCatching {
            when (engine) {
                AiSyncEngine.GEMINI_AUDIO -> syncWithGeminiAudio(track, cleanPlain, settings)
                AiSyncEngine.OPENAI_WHISPER -> syncWithOpenAiWhisper(track, cleanPlain, settings)
                AiSyncEngine.WHISPERX_SERVER -> syncWithWhisperXServer(track, cleanPlain, settings)
                AiSyncEngine.LOCAL_ON_DEVICE -> syncLocallyOnDevice(track, cleanPlain, settings)
            }
        }
    }

    // ---- 1. Gemini Audio API (Multimodal Forced Alignment) ----

    private fun syncWithGeminiAudio(
        track: Track,
        knownPlainLyrics: String,
        settings: AiSyncSettings
    ): AiSyncResult {
        val apiKey = settings.geminiApiKey.trim()
        require(apiKey.isNotEmpty()) {
            "Configura tu Gemini API Key en Ajustes → Autosincronización IA."
        }

        val audioBytes = readTrackAudioBytes(track)
        require(audioBytes.size <= 19_000_000) {
            "El archivo supera 19 MB para envío directo a Gemini. Usa MP3/M4A/Opus o el servidor WhisperX / motor local."
        }
        val base64Audio = Base64.encodeToString(audioBytes, Base64.NO_WRAP)
        val mimeType = formatToMimeType(track.format)

        val prompt = buildString {
            appendLine("You are an expert music & metal audio-to-lyrics forced aligner.")
            appendLine("Listen carefully to the audio (even harsh, growled, shrieked, or distorted vocals).")
            if (knownPlainLyrics.isNotBlank()) {
                appendLine("Align EVERY line of the EXACT lyrics provided below to the audio.")
                appendLine("Do NOT rewrite, translate, or omit lyric lines.")
            } else {
                appendLine("Transcribe the vocals and align every line to the audio.")
            }
            if (settings.generateEnhancedWordTimings) {
                appendLine("Output ONLY valid LRC format with timestamps `[mm:ss.xx]` at the start of each line (and optional word timestamps `<mm:ss.xx>` if confident).")
            } else {
                appendLine("Output ONLY valid LRC format with `[mm:ss.xx]` at the start of every line.")
            }
            appendLine("Do not wrap the response in markdown code fences or add explanations.")
            if (knownPlainLyrics.isNotBlank()) {
                appendLine("\nKNOWN LYRICS:")
                appendLine(knownPlainLyrics)
            }
        }

        val payload = buildJsonObject {
            put("contents", buildJsonArray {
                addJsonObject {
                    put("parts", buildJsonArray {
                        addJsonObject {
                            put("inline_data", buildJsonObject {
                                put("mime_type", mimeType)
                                put("data", base64Audio)
                            })
                        }
                        addJsonObject {
                            put("text", prompt)
                        }
                    })
                }
            })
            put("generationConfig", buildJsonObject {
                put("temperature", 0.1)
            })
        }.toString()

        val url = "https://generativelanguage.googleapis.com/v1beta/models/${settings.geminiModel}:generateContent?key=$apiKey"
        val req = Request.Builder()
            .url(url)
            .post(payload.toRequestBody("application/json; charset=utf-8".toMediaType()))
            .build()

        aiHttpClient.newCall(req).execute().use { resp ->
            val bodyStr = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                error("Gemini API HTTP ${resp.code}: ${bodyStr.take(220)}")
            }
            val text = extractGeminiText(bodyStr)
                ?: error("Gemini no devolvió texto LRC válido.")
            val cleanedLrc = text
                .removePrefix("```lrc").removePrefix("```")
                .removeSuffix("```").trim()
            val parsed = LrcParser.parse(cleanedLrc, LyricsSourceType.LOCAL_LRC)
            require(parsed.isSynced && parsed.lines.isNotEmpty()) {
                "La respuesta de Gemini no contenía timestamps LRC válidos."
            }
            return AiSyncResult(
                lines = parsed.lines,
                engineUsed = AiSyncEngine.GEMINI_AUDIO,
                note = "Alineado con ${settings.geminiModel} (${parsed.lines.size} líneas)."
            )
        }
    }

    // ---- 2. OpenAI Whisper API (Word Timestamps + Forced Alignment DP) ----

    private fun syncWithOpenAiWhisper(
        track: Track,
        knownPlainLyrics: String,
        settings: AiSyncSettings
    ): AiSyncResult {
        val apiKey = settings.openAiApiKey.trim()
        require(apiKey.isNotEmpty()) {
            "Configura tu OpenAI API Key en Ajustes → Autosincronización IA."
        }

        val audioBytes = readTrackAudioBytes(track)
        require(audioBytes.size <= 25_000_000) {
            "OpenAI Whisper limita archivos a 25 MB. Usa un archivo comprimido o WhisperX / Local."
        }

        val multipart = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart(
                "file",
                track.fileName,
                audioBytes.toRequestBody(formatToMimeType(track.format).toMediaType())
            )
            .addFormDataPart("model", "whisper-1")
            .addFormDataPart("response_format", "verbose_json")
            .addFormDataPart("timestamp_granularities[]", "word")
            .addFormDataPart("timestamp_granularities[]", "segment")
            .apply {
                if (knownPlainLyrics.isNotBlank()) {
                    addFormDataPart("prompt", knownPlainLyrics.take(800))
                }
            }
            .build()

        val req = Request.Builder()
            .url("https://api.openai.com/v1/audio/transcriptions")
            .header("Authorization", "Bearer $apiKey")
            .post(multipart)
            .build()

        aiHttpClient.newCall(req).execute().use { resp ->
            val bodyStr = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                error("OpenAI Whisper HTTP ${resp.code}: ${bodyStr.take(220)}")
            }
            val words = parseWhisperVerboseJsonWords(bodyStr)
            val aligned = ForcedLyricsAligner.alignTranscriptToKnownLyrics(
                knownPlainLyrics = knownPlainLyrics,
                timedWords = words,
                trackDurationMs = track.durationMs,
                produceEnhancedLrc = settings.generateEnhancedWordTimings
            )
            require(aligned.isNotEmpty()) { "Whisper no devolvió segmentos utilizables." }
            return AiSyncResult(
                lines = aligned,
                engineUsed = AiSyncEngine.OPENAI_WHISPER,
                note = "Alineado con OpenAI Whisper (${words.size} palabras detectadas → ${aligned.size} líneas)."
            )
        }
    }

    // ---- 3. Self-Hosted WhisperX / Custom Alignment Server ----

    private fun syncWithWhisperXServer(
        track: Track,
        knownPlainLyrics: String,
        settings: AiSyncSettings
    ): AiSyncResult {
        val url = settings.whisperXServerUrl.trim()
        require(url.startsWith("http://") || url.startsWith("https://")) {
            "Configura la URL de tu servidor WhisperX en Ajustes → Autosincronización IA."
        }

        val audioBytes = readTrackAudioBytes(track)
        val multipart = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart(
                "file",
                track.fileName,
                audioBytes.toRequestBody(formatToMimeType(track.format).toMediaType())
            )
            .apply {
                if (knownPlainLyrics.isNotBlank()) {
                    addFormDataPart("lyrics", knownPlainLyrics)
                }
            }
            .build()

        val reqBuilder = Request.Builder()
            .url(url)
            .post(multipart)
        if (settings.whisperXAuthToken.isNotBlank()) {
            reqBuilder.header("Authorization", "Bearer ${settings.whisperXAuthToken.trim()}")
        }

        aiHttpClient.newCall(reqBuilder.build()).execute().use { resp ->
            val bodyStr = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                error("Servidor WhisperX HTTP ${resp.code}: ${bodyStr.take(220)}")
            }

            // Support servers returning raw LRC directly OR WhisperX JSON (`segments` / `words`)
            if (LrcParser.isSynced(bodyStr)) {
                val parsed = LrcParser.parse(bodyStr, LyricsSourceType.LOCAL_LRC)
                return AiSyncResult(
                    lines = parsed.lines,
                    engineUsed = AiSyncEngine.WHISPERX_SERVER,
                    note = "Sincronizado directamente por servidor WhisperX (${parsed.lines.size} líneas)."
                )
            }

            val words = parseWhisperVerboseJsonWords(bodyStr)
            val aligned = ForcedLyricsAligner.alignTranscriptToKnownLyrics(
                knownPlainLyrics = knownPlainLyrics,
                timedWords = words,
                trackDurationMs = track.durationMs,
                produceEnhancedLrc = settings.generateEnhancedWordTimings
            )
            require(aligned.isNotEmpty()) { "El servidor WhisperX no devolvió datos de alineación reconocibles." }
            return AiSyncResult(
                lines = aligned,
                engineUsed = AiSyncEngine.WHISPERX_SERVER,
                note = "Alineado con servidor WhisperX (${words.size} palabras → ${aligned.size} líneas)."
            )
        }
    }

    // ---- 4. Local On-Device Engine (Offline PCM + ONNX Runtime VAD + Forced Envelope Aligner) ----

    private suspend fun syncLocallyOnDevice(
        track: Track,
        knownPlainLyrics: String,
        settings: AiSyncSettings
    ): AiSyncResult {
        require(knownPlainLyrics.isNotBlank()) {
            "El modo local offline necesita la letra plana primero (búscala en Metal-Archives / Genius o pégala en Texto/LRC)."
        }

        val decoded = pcmDecoder.decodeToMono16k(Uri.parse(track.contentUri))
        val frameSamples = 512 // 32 ms @ 16 kHz
        val frameStepMs = 32

        val vadFile = localModelManager.getInstalledModelFile("silero_vad_v5")
        val selectedFile = localModelManager.getInstalledModelFile(settings.selectedLocalModelId)

        val (scores, engineDetail) = if (vadFile != null) {
            val onnxProbs = runSileroVadOnnx(vadFile, decoded.samples)
            if (onnxProbs != null && onnxProbs.isNotEmpty()) {
                onnxProbs to "Silero VAD ONNX local"
            } else {
                pcmDecoder.computeVocalBandEnvelope(decoded.samples, frameSamples) to
                    "Envolvente vocal DSP local (respaldo)"
            }
        } else {
            val dspNote = if (selectedFile != null) {
                "Envolvente vocal DSP + modelo ${selectedFile.name}"
            } else {
                "Envolvente vocal DSP offline (descarga Silero VAD ONNX en Ajustes para mayor precisión)"
            }
            pcmDecoder.computeVocalBandEnvelope(decoded.samples, frameSamples) to dspNote
        }

        val aligned = ForcedLyricsAligner.alignLyricsWithVocalEnvelope(
            knownPlainLyrics = knownPlainLyrics,
            vocalScores = scores,
            frameStepMs = frameStepMs,
            trackDurationMs = decoded.durationMs.coerceAtLeast(track.durationMs),
            produceEnhancedLrc = settings.generateEnhancedWordTimings
        )
        require(aligned.isNotEmpty()) { "No se pudieron alinear las líneas en modo local." }

        return AiSyncResult(
            lines = aligned,
            engineUsed = AiSyncEngine.LOCAL_ON_DEVICE,
            note = "Alineado offline con $engineDetail (${aligned.size} líneas). Ajusta el offset si hace falta."
        )
    }

    /**
     * Runs Silero VAD v5 ONNX model on 16kHz PCM audio using ONNX Runtime Android (`OrtEnvironment`)
     * to produce neural speech/vocal probabilities per 32ms (512-sample) window.
     */
    private fun runSileroVadOnnx(modelFile: File, pcm16k: FloatArray): FloatArray? = runCatching {
        val env = OrtEnvironment.getEnvironment()
        env.createSession(modelFile.absolutePath).use { session ->
            val windowSize = 512
            val frameCount = pcm16k.size / windowSize
            if (frameCount <= 0) return@use FloatArray(0)

            val probs = FloatArray(frameCount)
            var state = FloatArray(2 * 1 * 128) // Silero v5 LSTM state shape [2, 1, 128]
            val srTensor = OnnxTensor.createTensor(env, LongBuffer.wrap(longArrayOf(16_000L)), longArrayOf(1))
            val inputNames = session.inputNames

            try {
                for (f in 0 until frameCount) {
                    val chunk = pcm16k.copyOfRange(f * windowSize, (f + 1) * windowSize)
                    val inputTensor = OnnxTensor.createTensor(env, FloatBuffer.wrap(chunk), longArrayOf(1, windowSize.toLong()))
                    val stateTensor = OnnxTensor.createTensor(env, FloatBuffer.wrap(state), longArrayOf(2, 1, 128))

                    try {
                        val inputs = buildMap<String, OnnxTensor> {
                            put("input", inputTensor)
                            if ("state" in inputNames) put("state", stateTensor)
                            if ("sr" in inputNames) put("sr", srTensor)
                        }
                        session.run(inputs).use { results ->
                            val outProb = results[0].value
                            probs[f] = when (outProb) {
                                is Array<*> -> (outProb.firstOrNull() as? FloatArray)?.firstOrNull() ?: 0f
                                is FloatArray -> outProb.firstOrNull() ?: 0f
                                else -> 0f
                            }.coerceIn(0f, 1f)

                            if (results.size() > 1) {
                                val nextState = results[1].value
                                if (nextState is Array<*>) {
                                    state = flatten3dFloat(nextState) ?: state
                                }
                            }
                        }
                    } finally {
                        inputTensor.close()
                        stateTensor.close()
                    }
                }
            } finally {
                srTensor.close()
            }
            probs
        }
    }.getOrNull()

    private fun flatten3dFloat(arr: Array<*>): FloatArray? = runCatching {
        val out = FloatArray(2 * 1 * 128)
        var k = 0
        for (d0 in arr) {
            for (d1 in d0 as Array<*>) {
                for (v in d1 as FloatArray) {
                    if (k < out.size) out[k++] = v
                }
            }
        }
        out
    }.getOrNull()

    private fun readTrackAudioBytes(track: Track): ByteArray {
        return context.contentResolver.openInputStream(Uri.parse(track.contentUri))?.use {
            it.readBytes()
        } ?: error("No se pudo abrir el archivo de audio para enviarlo al motor IA.")
    }

    private fun formatToMimeType(format: AudioFormat): String = when (format) {
        AudioFormat.MP3 -> "audio/mpeg"
        AudioFormat.FLAC -> "audio/flac"
        AudioFormat.M4A -> "audio/mp4"
        AudioFormat.OGG -> "audio/ogg"
        AudioFormat.OPUS -> "audio/opus"
        AudioFormat.UNKNOWN -> "audio/mpeg"
    }

    internal fun parseWhisperVerboseJsonWords(bodyStr: String): List<TimedWord> {
        val root = runCatching { json.parseToJsonElement(bodyStr).jsonObject }.getOrNull()
            ?: return emptyList()
        val result = mutableListOf<TimedWord>()

        // 1. Top-level `words` array (OpenAI Whisper verbose_json)
        root["words"]?.jsonArray?.forEach { el ->
            extractTimedWord(el.jsonObject)?.let(result::add)
        }
        if (result.isNotEmpty()) return result

        // 2. WhisperX / segment-nested `segments[].words[]` or segment-level fallback
        root["segments"]?.jsonArray?.forEach { segEl ->
            val seg = segEl.jsonObject
            val segWords = seg["words"]?.jsonArray
            if (segWords != null && segWords.isNotEmpty()) {
                segWords.forEach { wEl -> extractTimedWord(wEl.jsonObject)?.let(result::add) }
            } else {
                val text = seg["text"]?.jsonPrimitive?.content?.trim().orEmpty()
                val startSec = seg["start"]?.jsonPrimitive?.doubleOrNull
                val endSec = seg["end"]?.jsonPrimitive?.doubleOrNull
                if (text.isNotEmpty() && startSec != null) {
                    val startMs = (startSec * 1000.0).toLong().coerceAtLeast(0L)
                    val endMs = ((endSec ?: (startSec + 2.0)) * 1000.0).toLong().coerceAtLeast(startMs + 100L)
                    val tokens = text.split(Regex("""\s+""")).filter { it.isNotBlank() }
                    val step = (endMs - startMs).toDouble() / tokens.size.coerceAtLeast(1).toDouble()
                    tokens.forEachIndexed { idx, tok ->
                        val ws = startMs + (idx * step).toLong()
                        result.add(TimedWord(tok, ws, ws + step.toLong().coerceAtLeast(80L)))
                    }
                }
            }
        }
        return result
    }

    private fun extractTimedWord(obj: JsonObject): TimedWord? {
        val word = (obj["word"] ?: obj["text"])?.jsonPrimitive?.content?.trim().orEmpty()
        val start = obj["start"]?.jsonPrimitive?.doubleOrNull ?: return null
        val end = obj["end"]?.jsonPrimitive?.doubleOrNull ?: (start + 0.25)
        if (word.isEmpty()) return null
        return TimedWord(
            text = word,
            startMs = (start * 1000.0).toLong().coerceAtLeast(0L),
            endMs = (end * 1000.0).toLong().coerceAtLeast((start * 1000.0).toLong() + 40L)
        )
    }

    private fun extractGeminiText(bodyStr: String): String? = runCatching {
        val root = json.parseToJsonElement(bodyStr).jsonObject
        root["candidates"]?.jsonArray?.firstOrNull()
            ?.jsonObject?.get("content")
            ?.jsonObject?.get("parts")?.jsonArray
            ?.mapNotNull { it.jsonObject["text"]?.jsonPrimitive?.content }
            ?.joinToString("\n")
            ?.trim()
            ?.takeIf { it.isNotBlank() }
    }.getOrNull()
}

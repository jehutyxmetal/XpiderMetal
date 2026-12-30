package com.jehutyx.apps.xpidermetal.data.ai

import com.jehutyx.apps.xpidermetal.R
import com.jehutyx.apps.xpidermetal.core.model.LocalAiModelSpec
import com.jehutyx.apps.xpidermetal.core.util.AppStrings
import com.jehutyx.apps.xpidermetal.core.util.LocalNetwork
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import android.content.Context
import android.net.Uri
import android.util.Base64
import android.util.Log
import com.jehutyx.apps.xpidermetal.core.audio.VoicePieces
import com.jehutyx.apps.xpidermetal.core.model.AiSyncEngine
import com.jehutyx.apps.xpidermetal.core.model.AiSyncSettings
import com.jehutyx.apps.xpidermetal.core.model.AudioFormat
import com.jehutyx.apps.xpidermetal.core.model.GeminiUsage
import com.jehutyx.apps.xpidermetal.core.model.LrcLine
import com.jehutyx.apps.xpidermetal.core.model.LyricsSourceType
import com.jehutyx.apps.xpidermetal.core.model.Track
import com.jehutyx.apps.xpidermetal.core.util.LrcParser
import com.jehutyx.apps.xpidermetal.core.util.LyricsCues
import com.jehutyx.apps.xpidermetal.data.prefs.AppSettingsRepository
import com.jehutyx.apps.xpidermetal.data.translate.TextTranslator
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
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
import java.io.InputStream
import java.nio.FloatBuffer
import java.nio.LongBuffer
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

data class AiSyncResult(
    val lines: List<LrcLine>,
    val engineUsed: AiSyncEngine,
    val note: String,
    /** Only with Gemini, and only if it tells it. */
    val usage: GeminiUsage? = null
)

/**
 * Multi-engine AI Auto-Synchronization orchestrator for XpiderMetal:
 * - [AiSyncEngine.GEMINI_AUDIO]: Multimodal forced alignment sending audio + known lyrics
 * - [AiSyncEngine.OPENAI_WHISPER]: Whisper verbose_json word timestamps + Needleman-Wunsch forced alignment
 * - [AiSyncEngine.OLLAMA]: the Ollama server of the user, which tells the words of short pieces + forced alignment
 * - [AiSyncEngine.WHISPERX_SERVER]: Self-hosted WhisperX HTTP endpoint + forced alignment
 * - [AiSyncEngine.LOCAL_ON_DEVICE]: Offline 16kHz PCM decode + the words of [TinyAsr], or Silero VAD / acoustic envelope alignment
 */
@Singleton
class AiLyricsSyncService @Inject constructor(
    @ApplicationContext private val context: Context,
    private val baseHttpClient: OkHttpClient,
    private val settingsRepository: AppSettingsRepository,
    private val pcmDecoder: AudioPcmDecoder,
    private val localModelManager: LocalModelManager,
    private val tinyAsr: TinyAsr,
    private val translator: TextTranslator,
    private val ollama: OllamaClient,
    private val geminiUsage: GeminiUsageTracker,
    private val strings: AppStrings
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
                AiSyncEngine.OLLAMA -> syncWithOllama(track, cleanPlain, settings)
                AiSyncEngine.WHISPERX_SERVER -> syncWithWhisperXServer(track, cleanPlain, settings)
                // Those apps can't listen
                AiSyncEngine.LOCAL_APP, AiSyncEngine.LOCAL_ON_DEVICE -> syncLocallyOnDevice(track, cleanPlain, settings)
            }
        }
    }

    // ---- 1. Gemini Audio API (Multimodal Forced Alignment) ----

    private suspend fun syncWithGeminiAudio(
        track: Track,
        knownPlainLyrics: String,
        settings: AiSyncSettings
    ): AiSyncResult {
        val apiKey = settings.geminiApiKey.trim()
        require(apiKey.isNotEmpty()) {
            strings.get(R.string.ai_error_gemini_key)
        }

        // Gemini lists M4A as audio/m4a, not audio/mp4
        val mimeType = if (track.format == AudioFormat.M4A) "audio/m4a" else formatToMimeType(track.format)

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
            appendLine("Mark an instrumental part longer than 10 seconds with a line that only has ♪, and a guitar solo with the line ${LyricsCues.GUITAR_SOLO_TEXT}.")
            appendLine("Do not wrap the response in markdown code fences or add explanations.")
            if (knownPlainLyrics.isNotBlank()) {
                appendLine("\nKNOWN LYRICS:")
                appendLine(knownPlainLyrics)
            }
        }

        // Big songs are not read into memory: they are streamed to the Files API
        val knownLength = audioLength(track)
        val audioBytes = if (knownLength == null || knownLength <= GeminiFileUploader.MAX_INLINE_BYTES) {
            readTrackAudioBytes(track)
        } else {
            null
        }
        if (audioBytes != null && audioBytes.size <= GeminiFileUploader.MAX_INLINE_BYTES) {
            val audioPart = buildJsonObject {
                put("inline_data", buildJsonObject {
                    put("mime_type", mimeType)
                    put("data", Base64.encodeToString(audioBytes, Base64.NO_WRAP))
                })
            }
            return requestGeminiAlignment(audioPart, prompt, apiKey, settings)
        }

        val length = audioBytes?.size?.toLong() ?: knownLength ?: error(strings.get(R.string.ai_error_open_audio))
        require(length <= GeminiFileUploader.MAX_FILE_BYTES) {
            strings.get(R.string.ai_error_gemini_size)
        }
        val uploader = GeminiFileUploader(aiHttpClient) { strings.get(R.string.ai_error_gemini_processing) }
        return uploader.withUploadedFile(
            apiKey = apiKey,
            mimeType = mimeType,
            length = length,
            open = { audioBytes?.inputStream() ?: openTrackAudio(track) }
        ) { fileUri ->
            val audioPart = buildJsonObject {
                put("file_data", buildJsonObject {
                    put("mime_type", mimeType)
                    put("file_uri", fileUri)
                })
            }
            requestGeminiAlignment(audioPart, prompt, apiKey, settings)
        }
    }

    private suspend fun requestGeminiAlignment(
        audioPart: JsonObject,
        prompt: String,
        apiKey: String,
        settings: AiSyncSettings
    ): AiSyncResult {
        val payload = buildJsonObject {
            put("contents", buildJsonArray {
                addJsonObject {
                    put("parts", buildJsonArray {
                        add(audioPart)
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

        val url = "https://generativelanguage.googleapis.com/v1beta/models/${settings.geminiModel}:generateContent"
        val req = Request.Builder()
            .url(url)
            .header("x-goog-api-key", apiKey)
            .post(payload.toRequestBody("application/json; charset=utf-8".toMediaType()))
            .build()

        val answer = aiHttpClient.newCall(req).execute().use { resp ->
            val bodyStr = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                error("Gemini API HTTP ${resp.code}: ${bodyStr.take(220)}")
            }
            bodyStr
        }
        val usage = geminiUsage.count(answer)
        val text = extractGeminiText(answer)
            ?: error(strings.get(R.string.ai_error_gemini_empty))
        val cleanedLrc = text
            .removePrefix("```lrc").removePrefix("```")
            .removeSuffix("```").trim()
        val parsed = LrcParser.parse(cleanedLrc, LyricsSourceType.LOCAL_LRC)
        require(parsed.isSynced && parsed.lines.isNotEmpty()) {
            strings.get(R.string.ai_error_gemini_no_times)
        }
        return AiSyncResult(
            lines = parsed.lines,
            engineUsed = AiSyncEngine.GEMINI_AUDIO,
            note = strings.get(R.string.ai_note_aligned, settings.geminiModel, parsed.lines.size),
            usage = usage
        )
    }

    // ---- 2. OpenAI Whisper API (Word Timestamps + Forced Alignment DP) ----

    private fun syncWithOpenAiWhisper(
        track: Track,
        knownPlainLyrics: String,
        settings: AiSyncSettings
    ): AiSyncResult {
        val apiKey = settings.openAiApiKey.trim()
        require(apiKey.isNotEmpty()) {
            strings.get(R.string.ai_error_openai_key)
        }

        val audioBytes = readTrackAudioBytes(track)
        require(audioBytes.size <= 25_000_000) {
            strings.get(R.string.ai_error_openai_size)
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
            require(aligned.isNotEmpty()) { strings.get(R.string.ai_error_whisper_empty) }
            return AiSyncResult(
                lines = aligned,
                engineUsed = AiSyncEngine.OPENAI_WHISPER,
                note = strings.get(R.string.ai_note_aligned, "OpenAI Whisper", aligned.size)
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
            strings.get(R.string.ai_error_whisperx_url)
        }

        val parsedUrl = requireNotNull(url.toHttpUrlOrNull()) { strings.get(R.string.ai_error_whisperx_url) }
        require(parsedUrl.isHttps || LocalNetwork.isLocalHost(parsedUrl.host)) {
            strings.get(R.string.ai_error_whisperx_insecure)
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
                error("WhisperX HTTP ${resp.code}: ${bodyStr.take(220)}")
            }

            // Support servers returning raw LRC directly OR WhisperX JSON (`segments` / `words`)
            if (LrcParser.isSynced(bodyStr)) {
                val parsed = LrcParser.parse(bodyStr, LyricsSourceType.LOCAL_LRC)
                return AiSyncResult(
                    lines = parsed.lines,
                    engineUsed = AiSyncEngine.WHISPERX_SERVER,
                    note = strings.get(R.string.ai_note_aligned, "WhisperX", parsed.lines.size)
                )
            }

            val words = parseWhisperVerboseJsonWords(bodyStr)
            val aligned = ForcedLyricsAligner.alignTranscriptToKnownLyrics(
                knownPlainLyrics = knownPlainLyrics,
                timedWords = words,
                trackDurationMs = track.durationMs,
                produceEnhancedLrc = settings.generateEnhancedWordTimings
            )
            require(aligned.isNotEmpty()) { strings.get(R.string.ai_error_whisperx_empty) }
            return AiSyncResult(
                lines = aligned,
                engineUsed = AiSyncEngine.WHISPERX_SERVER,
                note = strings.get(R.string.ai_note_aligned, "WhisperX", aligned.size)
            )
        }
    }

    // ---- Ollama ----

    /** Its models tell what is sung but not when, so it gets the song in pieces of a few seconds. */
    private suspend fun syncWithOllama(track: Track, knownPlainLyrics: String, settings: AiSyncSettings): AiSyncResult {
        require(settings.ollamaUrl.isNotBlank() && settings.ollamaLyricsModel.isNotBlank()) { strings.get(R.string.ollama_error_setup) }
        val decoded = pcmDecoder.decodeToMono16k(Uri.parse(track.contentUri))
        val frame = OLLAMA_FRAME
        val voice = pcmDecoder.computeVocalBandEnvelope(decoded.samples, frame)
        val framesPerSecond = decoded.sampleRate / frame.toFloat()
        val words = mutableListOf<TimedWord>()
        for (piece in VoicePieces.cut(voice, (5 * framesPerSecond).toInt(), (11 * framesPerSecond).toInt())) {
            currentCoroutineContext().ensureActive()
            val from = piece.first * frame
            val to = minOf((piece.last + 1) * frame, decoded.samples.size)
            // Too short for a word
            if (to - from < decoded.sampleRate / 2) continue
            val text = ollama.transcribe(settings.ollamaUrl, settings.ollamaLyricsModel, VoicePieces.wav(decoded.samples, from, to, decoded.sampleRate))
            words += TimedWord.spread(text, from * 1000L / decoded.sampleRate, to * 1000L / decoded.sampleRate)
        }
        require(words.isNotEmpty()) { strings.get(R.string.ollama_error_no_words) }
        val aligned = ForcedLyricsAligner.alignTranscriptToKnownLyrics(
            knownPlainLyrics = knownPlainLyrics,
            timedWords = words,
            trackDurationMs = track.durationMs,
            produceEnhancedLrc = settings.generateEnhancedWordTimings
        )
        require(aligned.isNotEmpty()) { strings.get(R.string.ollama_error_no_words) }
        return AiSyncResult(aligned, AiSyncEngine.OLLAMA, strings.get(R.string.ai_note_aligned, "Ollama", aligned.size))
    }

    // ---- 4. Local On-Device Engine (Offline PCM + ONNX Runtime VAD + Forced Envelope Aligner) ----

    private suspend fun syncLocallyOnDevice(
        track: Track,
        knownPlainLyrics: String,
        settings: AiSyncSettings
    ): AiSyncResult {
        require(knownPlainLyrics.isNotBlank()) {
            strings.get(R.string.ai_error_local_needs_lyrics)
        }

        val decoded = pcmDecoder.decodeToMono16k(Uri.parse(track.contentUri))
        alignWithTinyAsr(decoded, track, knownPlainLyrics, settings)?.let { return it }

        val frameSamples = SileroVadInput.FRAME_SAMPLES // 32 ms @ 16 kHz
        val frameStepMs = 32

        val vadFile = localModelManager.getInstalledModelFile(LocalAiModelSpec.SILERO_VAD_ID)
        val vadScores = vadFile?.let { runSileroVadOnnx(it, decoded.samples) }?.takeIf { it.isNotEmpty() }
        val usableVadScores = vadScores?.takeIf(SileroVadInput::foundEnoughVoice)
        val scores = usableVadScores ?: pcmDecoder.computeVocalBandEnvelope(decoded.samples, frameSamples)
        val engineDetail = strings.get(
            when {
                usableVadScores != null -> R.string.ai_detail_silero
                vadScores != null -> R.string.ai_detail_envelope_no_voice
                vadFile != null -> R.string.ai_detail_envelope_fallback
                else -> R.string.ai_detail_envelope
            }
        )

        val aligned = ForcedLyricsAligner.alignLyricsWithVocalEnvelope(
            knownPlainLyrics = knownPlainLyrics,
            vocalScores = scores,
            frameStepMs = frameStepMs,
            trackDurationMs = decoded.durationMs.coerceAtLeast(track.durationMs),
            produceEnhancedLrc = settings.generateEnhancedWordTimings
        )
        require(aligned.isNotEmpty()) { strings.get(R.string.ai_error_local_failed) }

        return AiSyncResult(
            lines = aligned,
            engineUsed = AiSyncEngine.LOCAL_ON_DEVICE,
            note = strings.get(R.string.ai_note_aligned_offline, engineDetail, aligned.size)
        )
    }

    /** Null if the model is not installed, doesn't know the language or gets too few words, as with harsh vocals. */
    private suspend fun alignWithTinyAsr(
        decoded: DecodedAudio16k,
        track: Track,
        knownPlainLyrics: String,
        settings: AiSyncSettings
    ): AiSyncResult? {
        if (!tinyAsr.isInstalled) return null
        val languageId = TinyAsrDecoding.languageId(translator.languageOf(knownPlainLyrics) ?: "en") ?: return null
        val words = try {
            tinyAsr.recognize(decoded.samples, languageId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("TinyAsr", "It could not listen to the song", e)
            null
        } ?: return null
        val recognized = ForcedLyricsAligner.recognizedFraction(knownPlainLyrics, words)
        Log.i("TinyAsr", "${words.size} words, ${(recognized * 100).toInt()} % of the lyrics")
        if (!TinyAsrDecoding.recognizedEnough(recognized)) return null

        val aligned = ForcedLyricsAligner.alignTranscriptToKnownLyrics(
            knownPlainLyrics = knownPlainLyrics,
            timedWords = words,
            trackDurationMs = decoded.durationMs.coerceAtLeast(track.durationMs),
            produceEnhancedLrc = settings.generateEnhancedWordTimings
        )
        if (aligned.isEmpty()) return null
        return AiSyncResult(
            lines = aligned,
            engineUsed = AiSyncEngine.LOCAL_ON_DEVICE,
            note = strings.get(R.string.ai_note_aligned_offline, strings.get(R.string.ai_detail_tinyasr), aligned.size)
        )
    }

    /**
     * Runs Silero VAD v5 ONNX model on 16kHz PCM audio using ONNX Runtime Android (`OrtEnvironment`)
     * to produce neural speech/vocal probabilities per 32ms (512-sample) window.
     */
    private fun runSileroVadOnnx(modelFile: File, pcm16k: FloatArray): FloatArray? = runCatching {
        val env = OrtEnvironment.getEnvironment()
        env.createSession(modelFile.absolutePath).use { session ->
            val frameCount = pcm16k.size / SileroVadInput.FRAME_SAMPLES
            if (frameCount <= 0) return@use FloatArray(0)

            val probs = FloatArray(frameCount)
            var state = FloatArray(2 * 1 * 128) // Silero v5 LSTM state shape [2, 1, 128]
            val srTensor = OnnxTensor.createTensor(env, LongBuffer.wrap(longArrayOf(16_000L)), longArrayOf(1))
            val inputNames = session.inputNames

            try {
                for (f in 0 until frameCount) {
                    val chunk = SileroVadInput.window(pcm16k, f)
                    val inputTensor = OnnxTensor.createTensor(env, FloatBuffer.wrap(chunk), longArrayOf(1, chunk.size.toLong()))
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

    private fun openTrackAudio(track: Track): InputStream =
        context.contentResolver.openInputStream(Uri.parse(track.contentUri))
            ?: error(strings.get(R.string.ai_error_open_audio))

    private fun readTrackAudioBytes(track: Track): ByteArray = openTrackAudio(track).use { it.readBytes() }

    /** The real size of the file, or null when its provider does not tell it. */
    private fun audioLength(track: Track): Long? = runCatching {
        context.contentResolver.openAssetFileDescriptor(Uri.parse(track.contentUri), "r")?.use { it.length }
    }.getOrNull()?.takeIf { it > 0 }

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

    private companion object {
        /** 32 ms at 16 kHz. */
        const val OLLAMA_FRAME = 512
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

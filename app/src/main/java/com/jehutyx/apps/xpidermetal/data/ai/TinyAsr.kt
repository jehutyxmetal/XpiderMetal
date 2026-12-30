package com.jehutyx.apps.xpidermetal.data.ai

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import com.jehutyx.apps.xpidermetal.core.model.LocalAiModelSpec
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.serialization.json.Json
import java.io.File
import java.nio.FloatBuffer
import java.nio.LongBuffer
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Speech recognition of Telegram, inside the phone. It is made for speech, so of a song it only gets some words: enough
 * to place lyrics that are already known, but not to write them.
 */
@Singleton
class TinyAsr @Inject constructor(private val models: LocalModelManager) {
    val isInstalled: Boolean get() = models.getInstalledModelFiles(LocalAiModelSpec.TINY_ASR_ID) != null

    /** The words of [samples], mono at 16 kHz, or null if the model is not installed. */
    suspend fun recognize(samples: FloatArray, languageId: Int): List<TimedWord>? {
        val files = models.getInstalledModelFiles(LocalAiModelSpec.TINY_ASR_ID)?.associateBy { it.name } ?: return null
        fun file(name: String): File = files.getValue(name)
        val vocabulary = Json.decodeFromString<List<String>>(file(LocalAiModelSpec.TINY_ASR_TOKENS).readText())
        val environment = OrtEnvironment.getEnvironment()
        return OrtSession.SessionOptions().use { options ->
            options.setIntraOpNumThreads(Runtime.getRuntime().availableProcessors().coerceIn(1, MOST_THREADS))
            environment.createSession(file(LocalAiModelSpec.TINY_ASR_ENCODER).absolutePath, options).use { encoder ->
                // Tiny steps, for which more threads would only be in the way
                OrtSession.SessionOptions().use { single ->
                    single.setIntraOpNumThreads(1)
                    environment.createSession(file(LocalAiModelSpec.TINY_ASR_DECODER).absolutePath, single).use { decoder ->
                        environment.createSession(file(LocalAiModelSpec.TINY_ASR_JOINER).absolutePath, single).use { joiner ->
                            val rate = AudioPcmDecoder.TARGET_SAMPLE_RATE
                            TinyAsrDecoding.windows(samples.size * 1_000L / rate).flatMap { window ->
                                currentCoroutineContext().ensureActive()
                                val from = (window.startMs * rate / 1_000).toInt()
                                val to = (window.endMs * rate / 1_000).toInt().coerceAtMost(samples.size)
                                // It writes the last word only after some silence
                                val piece = samples.copyOfRange(from, to).copyOf(to - from + rate * SILENCE_MS / 1_000)
                                val tokens = Listener(environment, encoder, decoder, joiner).listen(piece, languageId)
                                TinyAsrDecoding.words(tokens, vocabulary, window)
                            }
                        }
                    }
                }
            }
        }
    }

    private class Listener(
        private val environment: OrtEnvironment,
        private val encoder: OrtSession,
        private val decoder: OrtSession,
        private val joiner: OrtSession
    ) {
        fun listen(samples: FloatArray, languageId: Int): List<TinyAsrDecoding.Token> {
            val features = TinyAsrFeatures.of(samples)
            val frames = features.size / TinyAsrFeatures.BANDS
            if (frames == 0) return emptyList()
            val sound: FloatArray
            val steps: Int
            floats(features, 1, frames.toLong(), TinyAsrFeatures.BANDS.toLong()).use { input ->
                longs(longArrayOf(frames.toLong()), 1).use { length ->
                    longs(longArrayOf(languageId.toLong()), 1).use { language ->
                        encoder.run(mapOf("features" to input, "features_lens" to length, "language_id" to language)).use {
                            sound = floatsOf(it, "encoder_out")
                            val told = (it.get("encoder_out_lens").get() as OnnxTensor).longBuffer.get(0).toInt()
                            steps = minOf(told, sound.size / WIDTH)
                        }
                    }
                }
            }
            return TinyAsrDecoding.tokens(steps, languageId, ::predict) { step, prediction -> join(sound, step, prediction) }
        }

        private fun predict(beforeLast: Int, last: Int): FloatArray =
            longs(longArrayOf(beforeLast.toLong(), last.toLong()), 1, 2).use { tokens ->
                decoder.run(mapOf("tokens" to tokens)).use { floatsOf(it, "decoder_out") }
            }

        private fun join(sound: FloatArray, step: Int, prediction: FloatArray): FloatArray =
            floats(sound.copyOfRange(step * WIDTH, (step + 1) * WIDTH), 1, WIDTH.toLong()).use { heard ->
                floats(prediction, 1, WIDTH.toLong()).use { expected ->
                    joiner.run(mapOf("encoder_out" to heard, "decoder_out" to expected)).use { floatsOf(it, "logits") }
                }
            }

        private fun floats(values: FloatArray, vararg shape: Long) =
            OnnxTensor.createTensor(environment, FloatBuffer.wrap(values), shape)

        private fun longs(values: LongArray, vararg shape: Long) =
            OnnxTensor.createTensor(environment, LongBuffer.wrap(values), shape)

        private fun floatsOf(result: OrtSession.Result, name: String): FloatArray {
            val buffer = (result.get(name).get() as OnnxTensor).floatBuffer
            return FloatArray(buffer.remaining()).also { buffer.get(it) }
        }
    }

    private companion object {
        const val WIDTH = 512
        const val MOST_THREADS = 4
        const val SILENCE_MS = 800
    }
}

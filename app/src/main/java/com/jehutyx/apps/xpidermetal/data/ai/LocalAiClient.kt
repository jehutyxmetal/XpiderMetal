package com.jehutyx.apps.xpidermetal.data.ai

import com.jehutyx.apps.xpidermetal.R
import com.jehutyx.apps.xpidermetal.core.util.AppStrings
import com.jehutyx.apps.xpidermetal.core.util.LocalNetwork
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import okhttp3.HttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.util.Base64
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/** With a message for the user. */
class LocalAiException(message: String) : Exception(message)

/**
 * Talks to an AI that runs in the phone or near it: PocketPal AI, llama.cpp or Ollama inside Termux, and any other one
 * that answers like OpenAI. The images come from LLM Hub, or from a server
 * of Stable Diffusion.
 */
@Singleton
class LocalAiClient @Inject constructor(
    baseHttpClient: OkHttpClient,
    private val strings: AppStrings
) {
    private val client by lazy {
        baseHttpClient.newBuilder()
            .connectTimeout(10, TimeUnit.SECONDS)
            // A phone may need minutes to write a few words
            .readTimeout(10, TimeUnit.MINUTES)
            .build()
    }

    /** A phone needs much longer for an image. */
    private val imageClient by lazy { client.newBuilder().readTimeout(30, TimeUnit.MINUTES).build() }

    /** Those that the app has loaded or can load. */
    suspend fun models(address: String, key: String): List<String> =
        parseModels(send(request(endpoint(address, CHAT_PORT, "v1/models"), key).build()))

    /** The answer should follow [schema], but not all of the apps make sure of it. */
    suspend fun ask(address: String, key: String, model: String, question: String, schema: JsonObject): String {
        val used = model.ifBlank { models(address, key).firstOrNull() }
            ?: throw LocalAiException(strings.get(R.string.local_app_error_no_model))
        val body = chatBody(used, question, schema).toRequestBody(JSON)
        val answer = send(request(endpoint(address, CHAT_PORT, "v1/chat/completions"), key).post(body).build())
        return parseChat(answer) ?: throw LocalAiException(strings.get(R.string.local_app_error_answer))
    }

    /**
     * The file of the image. LLM Hub answers like OpenAI, and the servers of Stable Diffusion in their own way. Nobody has
     * to know which one it is: the first ones are asked first, and the others don't have that page.
     */
    suspend fun image(address: String, key: String, prompt: String): ByteArray {
        val answer = sendForImage(request(endpoint(address, IMAGE_PORT, "v1/images/generations"), key), openAiImageBody(prompt))
            ?: sendForImage(request(endpoint(address, IMAGE_PORT, "sdapi/v1/txt2img"), key), imageBody(prompt))
            ?: throw LocalAiException(strings.get(R.string.local_image_error))
        return parseImage(answer) ?: throw LocalAiException(strings.get(R.string.song_image_none))
    }

    /** Null if the server doesn't have that page. */
    private suspend fun sendForImage(request: Request.Builder, body: String): String? = try {
        runInterruptible(Dispatchers.IO) {
            imageClient.newCall(request.post(body.toRequestBody(JSON)).build()).execute().use { response ->
                val text = response.body?.string().orEmpty()
                when {
                    response.isSuccessful -> text
                    response.code == 404 || response.code == 405 -> null
                    response.code == 401 -> throw LocalAiException(strings.get(R.string.local_image_error_key))
                    else -> throw LocalAiException(
                        strings.get(R.string.local_app_error_server, OllamaClient.errorOf(text) ?: "HTTP ${response.code}")
                    )
                }
            }
        }
    } catch (_: IOException) {
        throw LocalAiException(strings.get(R.string.local_image_error))
    }

    private fun request(url: HttpUrl, key: String) =
        Request.Builder().url(url).apply { if (key.isNotBlank()) header("Authorization", "Bearer ${key.trim()}") }

    private fun endpoint(address: String, port: Int, path: String): HttpUrl {
        // Some apps show their address with the version of the protocol
        val base = OllamaClient.baseUrl(address.trim().trimEnd('/').removeSuffix("/v1"), port)
            ?: throw LocalAiException(strings.get(R.string.local_app_error_address))
        if (!base.isHttps && !LocalNetwork.isLocalHost(base.host)) throw LocalAiException(strings.get(R.string.local_app_error_insecure))
        return base.newBuilder().addPathSegments(path).build()
    }

    private suspend fun send(request: Request): String = try {
        runInterruptible(Dispatchers.IO) {
            client.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    // What PocketPal and llama.cpp say while there is no model
                    if (response.code == 503) throw LocalAiException(strings.get(R.string.local_app_error_no_model))
                    throw LocalAiException(strings.get(R.string.local_app_error_server, OllamaClient.errorOf(body) ?: "HTTP ${response.code}"))
                }
                body
            }
        }
    } catch (_: IOException) {
        throw LocalAiException(strings.get(R.string.local_app_error_network))
    }

    internal companion object {
        /** Of PocketPal and of llama.cpp. */
        private const val CHAT_PORT = 8080
        /** Of LLM Hub. */
        private const val IMAGE_PORT = 8642
        private val JSON = "application/json; charset=utf-8".toMediaType()

        fun chatBody(model: String, question: String, schema: JsonObject): String = buildJsonObject {
            put("model", model)
            put("stream", false)
            put("max_tokens", 512)
            // Otherwise a small model spends all of its words thinking
            putJsonObject("chat_template_kwargs") { put("enable_thinking", false) }
            putJsonArray("messages") {
                addJsonObject {
                    put("role", "user")
                    put("content", question)
                }
            }
            putJsonObject("response_format") {
                put("type", "json_schema")
                putJsonObject("json_schema") {
                    put("name", "answer")
                    put("strict", true)
                    put("schema", schema)
                }
            }
        }.toString()

        fun imageBody(prompt: String): String = buildJsonObject {
            put("prompt", prompt)
            put("negative_prompt", "text, letters, words, watermark, logo, signature, blurry")
            put("width", 512)
            put("height", 512)
            put("steps", 20)
        }.toString()

        fun openAiImageBody(prompt: String): String = buildJsonObject {
            put("prompt", prompt)
            put("n", 1)
            put("size", "1024x1024")
            put("response_format", "b64_json")
        }.toString()

        fun parseModels(answer: String): List<String> = runCatching {
            Json.parseToJsonElement(answer).jsonObject["data"]!!.jsonArray.map { it.jsonObject["id"]!!.jsonPrimitive.content }
        }.getOrDefault(emptyList())

        /** Only its JSON: small models like to say something around it. */
        fun parseChat(answer: String): String? = runCatching {
            val message = Json.parseToJsonElement(answer).jsonObject["choices"]!!.jsonArray.first().jsonObject["message"]!!.jsonObject
            val text = message["content"]!!.jsonPrimitive.content
            text.substring(text.indexOf('{'), text.lastIndexOf('}') + 1)
        }.getOrNull()

        fun parseImage(answer: String): ByteArray? = runCatching {
            val root = Json.parseToJsonElement(answer).jsonObject
            val image = root["images"]?.jsonArray?.first()?.jsonPrimitive?.content
                ?: root["data"]!!.jsonArray.first().jsonObject["b64_json"]!!.jsonPrimitive.content
            Base64.getMimeDecoder().decode(image.substringAfter("base64,"))
        }.getOrNull()?.takeIf { it.isNotEmpty() }
    }
}

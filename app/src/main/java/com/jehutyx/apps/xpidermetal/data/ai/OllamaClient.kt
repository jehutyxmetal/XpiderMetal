package com.jehutyx.apps.xpidermetal.data.ai

import com.jehutyx.apps.xpidermetal.R
import com.jehutyx.apps.xpidermetal.core.util.AppStrings
import com.jehutyx.apps.xpidermetal.core.util.LocalNetwork
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

data class OllamaModel(
    val name: String,
    /** It can write, which is enough for the mood. */
    val writes: Boolean,
    /** It can listen, which the lyrics need. */
    val hears: Boolean,
    /** The server passes what it gets to the cloud of Ollama. */
    val isCloud: Boolean
)

/** With a message for the user. */
class OllamaException(message: String) : Exception(message)

/** Talks to the Ollama server of the user. */
@Singleton
class OllamaClient @Inject constructor(
    baseHttpClient: OkHttpClient,
    private val strings: AppStrings
) {
    private val client by lazy {
        baseHttpClient.newBuilder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .writeTimeout(60, TimeUnit.SECONDS)
            // The first question also has to load the model
            .readTimeout(5, TimeUnit.MINUTES)
            .build()
    }

    suspend fun models(address: String): List<OllamaModel> =
        parseModels(send(Request.Builder().url(endpoint(address, "api/tags")).build()))

    /** The answer follows [schema]. */
    suspend fun ask(address: String, model: String, question: String, schema: JsonObject): String {
        val body = buildJsonObject {
            put("model", model)
            put("stream", false)
            put("think", false)
            put("format", schema)
            putJsonArray("messages") {
                addJsonObject {
                    put("role", "user")
                    put("content", question)
                }
            }
        }.toString()
        val answer = send(
            Request.Builder().url(endpoint(address, "api/chat")).post(body.toRequestBody("application/json; charset=utf-8".toMediaType())).build()
        )
        return runCatching {
            Json.parseToJsonElement(answer).jsonObject["message"]!!.jsonObject["content"]!!.jsonPrimitive.content
        }.getOrElse { throw OllamaException(strings.get(R.string.ollama_error_answer)) }
    }

    /** What is said, or sung, in a WAV file. */
    suspend fun transcribe(address: String, model: String, wav: ByteArray): String {
        val body = MultipartBody.Builder().setType(MultipartBody.FORM)
            .addFormDataPart("model", model)
            .addFormDataPart("file", "song.wav", wav.toRequestBody("audio/wav".toMediaType()))
            .build()
        val answer = send(Request.Builder().url(endpoint(address, "v1/audio/transcriptions")).post(body).build())
        return runCatching { Json.parseToJsonElement(answer).jsonObject["text"]!!.jsonPrimitive.content.trim() }
            .getOrElse { throw OllamaException(strings.get(R.string.ollama_error_answer)) }
    }

    private fun endpoint(address: String, path: String): HttpUrl {
        val base = baseUrl(address) ?: throw OllamaException(strings.get(R.string.ollama_error_address))
        if (!base.isHttps && !LocalNetwork.isLocalHost(base.host)) throw OllamaException(strings.get(R.string.ollama_error_insecure))
        return base.newBuilder().addPathSegments(path).build()
    }

    private suspend fun send(request: Request): String = try {
        runInterruptible(Dispatchers.IO) {
            client.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    throw OllamaException(strings.get(R.string.ollama_error_server, errorOf(body) ?: "HTTP ${response.code}"))
                }
                body
            }
        }
    } catch (_: IOException) {
        throw OllamaException(strings.get(R.string.ollama_error_network))
    }

    internal companion object {
        private const val PORT = 11_434

        /** As people write it: without the protocol or the port it is the usual one. */
        fun baseUrl(address: String, port: Int = PORT): HttpUrl? {
            val text = address.trim().trimEnd('/')
            if (text.isEmpty()) return null
            val hasProtocol = "://" in text
            val url = (if (hasProtocol) text else "http://$text").toHttpUrlOrNull() ?: return null
            val hasPort = Regex(""":\d+$""").containsMatchIn(text.substringAfter("://").substringBefore('/').substringAfterLast(']'))
            return if (hasPort || url.isHttps) url else url.newBuilder().port(port).build()
        }

        fun parseModels(answer: String): List<OllamaModel> = runCatching {
            Json.parseToJsonElement(answer).jsonObject["models"]!!.jsonArray.map { element ->
                val model = element.jsonObject
                val name = model["name"]!!.jsonPrimitive.content
                // Old servers don't tell it: then the user has to know
                val abilities = model["capabilities"]?.jsonArray?.map { it.jsonPrimitive.content }
                OllamaModel(
                    name = name,
                    writes = abilities == null || "completion" in abilities,
                    hears = abilities == null || "audio" in abilities,
                    isCloud = !model["remote_host"]?.jsonPrimitive?.contentOrNull.isNullOrEmpty() || isCloudName(name)
                )
            }.sortedBy { it.name }
        }.getOrDefault(emptyList())

        fun isCloudName(name: String): Boolean = name.endsWith("-cloud") || name.endsWith(":cloud")

        fun errorOf(body: String): String? = runCatching {
            when (val error = Json.parseToJsonElement(body).jsonObject["error"]) {
                is JsonPrimitive -> error.contentOrNull
                is JsonObject -> error["message"]?.jsonPrimitive?.contentOrNull
                else -> null
            }
        }.getOrNull()?.take(200)
    }
}

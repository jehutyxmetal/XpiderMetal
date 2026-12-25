package com.jehutyx.apps.xpidermetal.data.ai

import kotlinx.coroutines.delay
import kotlinx.coroutines.runInterruptible
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okio.BufferedSink
import okio.source
import java.io.InputStream

/**
 * Sends songs that are too big for an inline request through the Gemini Files API.
 * The file is streamed, never held in memory, and deleted from Google as soon as it was used.
 */
internal class GeminiFileUploader(
    private val client: OkHttpClient,
    private val pollDelayMs: Long = 2_000L,
    private val processingFailedMessage: () -> String
) {
    private data class RemoteFile(val name: String, val uri: String, val state: String)

    suspend fun <T> withUploadedFile(
        apiKey: String,
        mimeType: String,
        length: Long,
        open: () -> InputStream,
        block: suspend (fileUri: String) -> T
    ): T {
        val uploadUrl = startUpload(apiKey, mimeType, length)
        val uploaded = sendBytes(uploadUrl, mimeType, length, open)
        try {
            return block(awaitReady(apiKey, uploaded).uri)
        } finally {
            // Google drops it after 48 hours anyway, so a failure here must not hide the result
            runCatching {
                client.newCall(fileRequest(apiKey, uploaded.name).delete().build()).execute().close()
            }
        }
    }

    private suspend fun startUpload(apiKey: String, mimeType: String, length: Long): String = runInterruptible {
        // The song's name is not sent: Gemini does not need it
        val request = Request.Builder()
            .url("$HOST/upload/v1beta/files")
            .header("x-goog-api-key", apiKey)
            .header("X-Goog-Upload-Protocol", "resumable")
            .header("X-Goog-Upload-Command", "start")
            .header("X-Goog-Upload-Header-Content-Length", length.toString())
            .header("X-Goog-Upload-Header-Content-Type", mimeType)
            .post("""{"file":{"display_name":"audio"}}""".toRequestBody("application/json".toMediaType()))
            .build()
        client.newCall(request).execute().use { resp ->
            if (!resp.isSuccessful) {
                error("Gemini API HTTP ${resp.code}: ${resp.body?.string().orEmpty().take(220)}")
            }
            resp.header("x-goog-upload-url") ?: error("Gemini API: no upload URL")
        }
    }

    private suspend fun sendBytes(
        uploadUrl: String,
        mimeType: String,
        length: Long,
        open: () -> InputStream
    ): RemoteFile {
        val body = object : RequestBody() {
            override fun contentType(): MediaType = mimeType.toMediaType()
            override fun contentLength(): Long = length
            override fun writeTo(sink: BufferedSink) {
                open().source().use { sink.writeAll(it) }
            }
        }
        val root = fetch(
            Request.Builder()
                .url(uploadUrl)
                .header("X-Goog-Upload-Offset", "0")
                .header("X-Goog-Upload-Command", "upload, finalize")
                .post(body)
                .build()
        )
        return remoteFile(root["file"]?.jsonObject ?: root)
    }

    private suspend fun awaitReady(apiKey: String, uploaded: RemoteFile): RemoteFile {
        var file = uploaded
        repeat(MAX_POLLS) {
            when (file.state) {
                "PROCESSING" -> {
                    delay(pollDelayMs)
                    file = remoteFile(fetch(fileRequest(apiKey, file.name).build()))
                }
                "FAILED" -> error(processingFailedMessage())
                else -> return file
            }
        }
        if (file.state == "PROCESSING" || file.state == "FAILED") error(processingFailedMessage())
        return file
    }

    private fun fileRequest(apiKey: String, name: String) = Request.Builder()
        .url("$HOST/v1beta/".toHttpUrl().newBuilder().addPathSegments(name).build())
        .header("x-goog-api-key", apiKey)

    private suspend fun fetch(request: Request): JsonObject = runInterruptible {
        client.newCall(request).execute().use { resp ->
            val text = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) error("Gemini API HTTP ${resp.code}: ${text.take(220)}")
            Json.parseToJsonElement(text).jsonObject
        }
    }

    private fun remoteFile(json: JsonObject): RemoteFile {
        fun field(key: String) = json[key]?.jsonPrimitive?.content.orEmpty()
        return RemoteFile(field("name"), field("uri"), field("state")).also {
            check(it.name.isNotEmpty() && it.uri.isNotEmpty()) { "Gemini API: incomplete file data" }
        }
    }

    companion object {
        private const val HOST = "https://generativelanguage.googleapis.com"
        private const val MAX_POLLS = 60

        /** Base64 adds a third, and Google allows 20 MB for the whole request. */
        const val MAX_INLINE_BYTES = 14_000_000L
        const val MAX_FILE_BYTES = 2_000_000_000L
    }
}

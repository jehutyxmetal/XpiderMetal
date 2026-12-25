package com.jehutyx.apps.xpidermetal

import com.jehutyx.apps.xpidermetal.data.ai.GeminiFileUploader
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GeminiFileUploaderTest {
    private val audio = ByteArray(50_000) { it.toByte() }
    private val requests = mutableListOf<Request>()
    private var sent: ByteArray? = null

    private fun file(state: String) = """{"name":"files/abc","uri":"https://files.test/abc","state":"$state"}"""

    /** [states] are the answers to the upload and to each later check. */
    private fun uploader(vararg states: String, startCode: Int = 200, deleteCode: Int = 200): GeminiFileUploader {
        val pending = ArrayDeque(states.toList())
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            val request = chain.request()
            requests += request
            val answer = Response.Builder().request(request).protocol(Protocol.HTTP_1_1).message("")
            when {
                request.url.encodedPath == "/upload/v1beta/files" ->
                    answer.code(startCode).header("x-goog-upload-url", "https://upload.test/session").body("denied".toResponseBody())
                request.url.host == "upload.test" -> {
                    sent = Buffer().also { request.body!!.writeTo(it) }.readByteArray()
                    answer.code(200).body("""{"file":${file(pending.removeFirst())}}""".toResponseBody())
                }
                request.method == "DELETE" -> answer.code(deleteCode).body("{}".toResponseBody())
                else -> answer.code(200).body(file(pending.removeFirst()).toResponseBody())
            }.build()
        }.build()
        return GeminiFileUploader(client, pollDelayMs = 1) { "processing failed" }
    }

    private fun GeminiFileUploader.run(block: (String) -> String = { it }) = runBlocking {
        withUploadedFile("key", "audio/flac", audio.size.toLong(), { audio.inputStream() }) { block(it) }
    }

    private fun assertDeleted() {
        assertEquals("DELETE", requests.last().method)
        assertEquals("/v1beta/files/abc", requests.last().url.encodedPath)
    }

    @Test
    fun uploadsTheWholeFileAndDeletesItAfterUse() {
        assertEquals("https://files.test/abc", uploader("ACTIVE").run())
        assertArrayEquals(audio, sent)
        assertEquals("start", requests[0].header("X-Goog-Upload-Command"))
        assertEquals("50000", requests[0].header("X-Goog-Upload-Header-Content-Length"))
        assertEquals("audio/flac", requests[0].header("X-Goog-Upload-Header-Content-Type"))
        assertEquals("upload, finalize", requests[1].header("X-Goog-Upload-Command"))
        assertEquals(50_000L, requests[1].body!!.contentLength())
        assertNull(requests[1].header("x-goog-api-key"))
        assertDeleted()
    }

    @Test
    fun waitsUntilTheFileIsReady() {
        uploader("PROCESSING", "PROCESSING", "ACTIVE").run()
        assertEquals(2, requests.count { it.method == "GET" })
    }

    @Test
    fun aFileThatCannotBeProcessedIsReportedAndDeleted() {
        var used = false
        val failure = runCatching { uploader("PROCESSING", "FAILED").run { used = true; it } }.exceptionOrNull()
        assertEquals("processing failed", failure?.message)
        assertFalse(used)
        assertDeleted()
    }

    @Test
    fun theFileIsDeletedWhenTheAlignmentFails() {
        val failure = runCatching { uploader("ACTIVE").run { error("alignment") } }.exceptionOrNull()
        assertEquals("alignment", failure?.message)
        assertDeleted()
    }

    @Test
    fun aFailedDeleteKeepsTheResult() {
        assertEquals("https://files.test/abc", uploader("ACTIVE", deleteCode = 500).run())
    }

    @Test
    fun aRejectedUploadSendsNoAudio() {
        val failure = runCatching { uploader(startCode = 403).run() }.exceptionOrNull()
        assertTrue(failure!!.message!!.contains("HTTP 403"))
        assertNull(sent)
        assertEquals(1, requests.size)
    }
}

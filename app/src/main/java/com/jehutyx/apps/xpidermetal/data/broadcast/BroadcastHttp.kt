package com.jehutyx.apps.xpidermetal.data.broadcast

import com.jehutyx.apps.xpidermetal.data.lyrics.HttpHeaders
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/** The server answered, but not with what was asked for. */
class HttpStatusException(val code: Int) : IOException("HTTP $code")

/**
 * For the directories, the feeds and the sound of the radio and the podcasts. It is apart from the one of Jellyfin, which
 * doesn't follow redirections so that its token never leaves: here almost everything is redirected, and there is no token.
 */
@Singleton
class BroadcastHttp @Inject constructor(client: OkHttpClient) {
    val client: OkHttpClient = client.newBuilder().readTimeout(25, TimeUnit.SECONDS).build()

    /** The body of [url], which can't be longer than [maxBytes]. */
    @Throws(IOException::class)
    suspend fun get(url: String, maxBytes: Int = MAX_ANSWER): ByteArray = runInterruptible(Dispatchers.IO) {
        open(url).use { response -> response.readUpTo(maxBytes) ?: throw IOException("Too long") }
    }

    /** The caller closes it. */
    @Throws(IOException::class)
    fun open(url: String): Response {
        val request = try {
            Request.Builder().url(url).header("User-Agent", HttpHeaders.APP_USER_AGENT).build()
        } catch (e: IllegalArgumentException) {
            throw IOException(e)
        }
        val response = client.newCall(request).execute()
        if (!response.isSuccessful) {
            response.close()
            throw HttpStatusException(response.code)
        }
        return response
    }

    companion object {
        const val MAX_ANSWER = 8 * 1024 * 1024

        /** Null if there is more. */
        fun Response.readUpTo(maxBytes: Int): ByteArray? {
            val input = body?.byteStream() ?: return ByteArray(0)
            val all = ByteArrayOutputStream()
            val buffer = ByteArray(32 * 1024)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) return all.toByteArray()
                all.write(buffer, 0, count)
                if (all.size() > maxBytes) return null
            }
        }
    }
}

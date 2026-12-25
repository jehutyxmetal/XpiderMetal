package com.jehutyx.apps.xpidermetal.data.jellyfin

import com.jehutyx.apps.xpidermetal.core.util.JellyfinMedia
import kotlinx.coroutines.runBlocking
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Response
import java.io.IOException
import java.io.InterruptedIOException
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/** For the player and the covers: sends what is asked to [JellyfinMedia.HOST] to the real server. */
@Singleton
class JellyfinHttp @Inject constructor(
    client: OkHttpClient,
    private val repository: JellyfinRepository
) {
    val client: OkHttpClient = client.newBuilder()
        // A redirect could take the token to another host
        .followRedirects(false)
        .followSslRedirects(false)
        // The server may have to begin converting the song
        .readTimeout(30, TimeUnit.SECONDS)
        .addInterceptor(::intercept)
        .build()

    private fun intercept(chain: Interceptor.Chain): Response {
        val original = chain.request()
        if (original.url.host != JellyfinMedia.HOST) return chain.proceed(original)

        val session = try {
            runBlocking { repository.session() }
        } catch (e: JellyfinException) {
            throw IOException(e.failure.name, e)
        } catch (_: InterruptedException) {
            throw InterruptedIOException()
        }
        val url = session.server.newBuilder()
            .addEncodedPathSegments(original.url.encodedPath.removePrefix("/"))
            .encodedQuery(original.url.encodedQuery)
            .build()
        val request = original.newBuilder()
            .url(url)
            .header("Authorization", JellyfinClient.authorization(session.device, session.token))
            .build()
        val response = try {
            chain.proceed(request)
        } catch (e: IOException) {
            if (!chain.call().isCanceled()) repository.forgetAddress(session)
            throw e
        }
        if (response.code == 401) runBlocking { repository.endSession(session.token) }
        // As if it came from the made-up address, so the pieces of a song are asked for there too
        return response.newBuilder().request(original).build()
    }
}

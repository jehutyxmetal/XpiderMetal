package com.jehutyx.apps.xpidermetal.data.lyrics

import com.jehutyx.apps.xpidermetal.core.model.LyricsCandidate
import com.jehutyx.apps.xpidermetal.core.model.LyricsSettings
import com.jehutyx.apps.xpidermetal.core.util.NormalizedSearchQuery
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request

interface LyricsProvider {
    val name: String
    suspend fun search(
        query: NormalizedSearchQuery,
        settings: LyricsSettings
    ): List<LyricsCandidate>
}

internal object HttpHeaders {
    const val USER_AGENT =
        "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/128.0.0.0 Mobile Safari/537.36"
    const val APP_USER_AGENT = "XpiderMetal/0.2.0 (Android Music Player)"
}

internal suspend fun OkHttpClient.getString(
    url: String,
    headers: Map<String, String> = emptyMap()
): String? = withContext(Dispatchers.IO) {
    runCatching {
        val builder = Request.Builder()
            .url(url)
            .header("User-Agent", headers["User-Agent"] ?: HttpHeaders.USER_AGENT)
        headers.forEach { (k, v) -> builder.header(k, v) }
        newCall(builder.build()).execute().use { resp ->
            if (!resp.isSuccessful) return@use null
            resp.body?.string()
        }
    }.getOrNull()
}

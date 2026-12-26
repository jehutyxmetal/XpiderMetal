package com.jehutyx.apps.xpidermetal.data.band

import android.os.SystemClock
import com.jehutyx.apps.xpidermetal.core.util.MetalQueryNormalizer
import com.jehutyx.apps.xpidermetal.data.lyrics.HttpHeaders
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import javax.inject.Inject
import javax.inject.Singleton

/** The links that MusicBrainz keeps of the bands. It is free and needs no key. */
@Singleton
class MusicBrainzSource @Inject constructor(private val client: OkHttpClient) {

    private val turn = Mutex()
    private var lastCallMs = -CALL_GAP_MS

    /**
     * The page of a band in Bandcamp. Null if it isn't known, or if there was no answer.
     * @param album tells apart the bands with the same name, so nothing is found without it
     */
    suspend fun bandcampPage(artist: String, album: String): String? {
        val name = MetalQueryNormalizer.cleanArtistName(artist)
        if (name.isBlank() || album.isBlank()) return null
        val search = "$SITE/release-group".toHttpUrl().newBuilder()
            .addQueryParameter("query", "releasegroup:${quoted(MetalQueryNormalizer.cleanAlbumName(album))} AND artist:${quoted(name)}")
            .addQueryParameter("limit", "10")
        val id = get(search) { parseArtistId(it, artist, album) } ?: return null
        return get("$SITE/artist/$id".toHttpUrl().newBuilder().addQueryParameter("inc", "url-rels"), ::parseBandcampPage)
    }

    private suspend fun <T> get(url: HttpUrl.Builder, parse: (String) -> T?): T? = turn.withLock {
        val request = Request.Builder().url(url.addQueryParameter("fmt", "json").build()).header("User-Agent", HttpHeaders.APP_USER_AGENT).build()
        repeat(MAX_TRIES) {
            // It blocks those who ask more than once a second
            delay(lastCallMs + CALL_GAP_MS - SystemClock.elapsedRealtime())
            val answer = withContext(Dispatchers.IO) {
                runCatching { client.newCall(request).execute().use { it.code to it.body?.string() } }.getOrNull()
            }
            lastCallMs = SystemClock.elapsedRealtime()
            val (code, body) = answer ?: return@withLock null
            if (code == 200) return@withLock body?.let { runCatching { parse(it) }.getOrNull() }
            // It often says that it is busy, and answers a moment later
            if (code != 503) return@withLock null
        }
        null
    }

    internal companion object {
        private const val SITE = "https://musicbrainz.org/ws/2"

        /** Others are of one album, perhaps in the page of a label. */
        private val ROOTS = setOf("/", "/music", "/music/")
        private const val CALL_GAP_MS = 1_100L
        private const val MAX_TRIES = 4

        private fun quoted(text: String) = "\"" + text.replace("\\", "\\\\").replace("\"", "\\\"") + "\""

        /** Only the first artist of the album: the others are guests, or the other side of a split. */
        fun parseArtistId(body: String, artist: String, album: String): String? =
            (lenientJson.parseToJsonElement(body).jsonObject["release-groups"] as? JsonArray).orEmpty().map { it.jsonObject }
                .filter { MetalQueryNormalizer.isSameAlbum(it.textOrNull("title").orEmpty(), album) }
                .firstNotNullOfOrNull { group ->
                    ((group["artist-credit"] as? JsonArray)?.firstOrNull() as? JsonObject)?.get("artist")?.jsonObject
                        ?.takeIf { MetalQueryNormalizer.isSameArtistName(it.textOrNull("name").orEmpty(), artist) }
                        ?.textOrNull("id")
                }

        fun parseBandcampPage(body: String): String? =
            (lenientJson.parseToJsonElement(body).jsonObject["relations"] as? JsonArray).orEmpty().map { it.jsonObject }
                .filter { it.textOrNull("type") == "bandcamp" && it.textOrNull("ended") != "true" }
                .firstNotNullOfOrNull { relation ->
                    (relation["url"] as? JsonObject)?.textOrNull("resource")?.toHttpUrlOrNull()
                        ?.takeIf { it.host.endsWith(".bandcamp.com") && it.encodedPath in ROOTS }?.let { "https://${it.host}" }
                }
    }
}

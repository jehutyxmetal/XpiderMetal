package com.jehutyx.apps.xpidermetal.data.tags

import com.jehutyx.apps.xpidermetal.core.util.MetalQueryNormalizer
import com.jehutyx.apps.xpidermetal.data.band.lenientJson
import com.jehutyx.apps.xpidermetal.data.band.textOrNull
import com.jehutyx.apps.xpidermetal.data.lyrics.HttpHeaders
import com.jehutyx.apps.xpidermetal.data.lyrics.getString
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.jsoup.Jsoup
import javax.inject.Inject
import javax.inject.Singleton

data class CoverResult(
    val thumbnailUrl: String,
    val imageUrl: String,
    val album: String,
    val artist: String,
    val source: String
)

/** Covers of albums from iTunes, Deezer and Encyclopaedia Metallum. None of them needs a key. */
@Singleton
class CoverSource @Inject constructor(private val client: OkHttpClient) {

    /** Null if none of them answered. */
    suspend fun search(artist: String, album: String): List<CoverResult>? = coroutineScope {
        val words = listOf(MetalQueryNormalizer.cleanArtistName(artist), album.trim()).filter { it.isNotBlank() }.joinToString(" ")
        val answers = listOf(
            async {
                get("https://itunes.apple.com/search".toHttpUrl().newBuilder()
                    .addQueryParameter("term", words).addQueryParameter("entity", "album").addQueryParameter("limit", "12"), ::parseITunes)
            },
            async {
                get("https://api.deezer.com/search/album".toHttpUrl().newBuilder()
                    .addQueryParameter("q", words).addQueryParameter("limit", "12"), ::parseDeezer)
            },
            async { metalArchives(artist, album) }
        ).awaitAll()
        // First those whose album has the same name, whatever the source
        if (answers.all { it == null }) null else answers.filterNotNull().flatten().distinctBy { it.imageUrl }
            .sortedByDescending { MetalQueryNormalizer.isSameAlbum(it.album, album) }
    }

    suspend fun download(url: String): ByteArray? = withContext(Dispatchers.IO) {
        runCatching {
            client.newCall(Request.Builder().url(url).header("User-Agent", HttpHeaders.APP_USER_AGENT).build()).execute().use { response ->
                val source = response.body?.source()
                if (!response.isSuccessful || source == null) return@use null
                // Asks for one more than allowed, to know if there was more
                if (source.request(MAX_BYTES + 1)) null else source.readByteArray()
            }
        }.getOrNull()
    }

    private suspend fun metalArchives(artist: String, album: String): List<CoverResult>? = coroutineScope {
        val releases = get("$METAL_ARCHIVES/search/ajax-advanced/searching/albums/".toHttpUrl().newBuilder()
            .addQueryParameter("bandName", MetalQueryNormalizer.cleanArtistName(artist))
            .addQueryParameter("releaseTitle", MetalQueryNormalizer.cleanAlbumName(album)), ::parseReleases)
        // The image is only in the page of each one
        releases?.take(4)?.map { release ->
            async {
                val page = client.getString(release.url, mapOf("User-Agent" to HttpHeaders.APP_USER_AGENT))
                page?.let(::parseReleaseCover)?.let { CoverResult(it, it, release.album, release.artist, "Metal Archives") }
            }
        }?.awaitAll()?.filterNotNull()
    }

    private suspend fun <T> get(url: okhttp3.HttpUrl.Builder, parse: (String) -> T): T? =
        client.getString(url.build().toString(), mapOf("User-Agent" to HttpHeaders.APP_USER_AGENT))
            ?.let { runCatching { parse(it) }.getOrNull() }

    internal data class Release(val artist: String, val album: String, val url: String)

    internal companion object {
        private const val METAL_ARCHIVES = "https://www.metal-archives.com"
        private const val MAX_BYTES = 15L * 1024 * 1024

        fun parseITunes(body: String): List<CoverResult> = objects(body, "results").mapNotNull { item ->
            val small = item.textOrNull("artworkUrl100") ?: return@mapNotNull null
            CoverResult(
                thumbnailUrl = small.replace("100x100bb", "400x400bb"),
                imageUrl = small.replace("100x100bb", "1200x1200bb"),
                album = item.textOrNull("collectionName").orEmpty(),
                artist = item.textOrNull("artistName").orEmpty(),
                source = "iTunes"
            )
        }

        fun parseDeezer(body: String): List<CoverResult> = objects(body, "data").mapNotNull { item ->
            CoverResult(
                thumbnailUrl = item.textOrNull("cover_big") ?: return@mapNotNull null,
                imageUrl = item.textOrNull("cover_xl") ?: return@mapNotNull null,
                album = item.textOrNull("title").orEmpty(),
                artist = (item["artist"] as? JsonObject)?.textOrNull("name").orEmpty(),
                source = "Deezer"
            )
        }

        fun parseReleases(body: String): List<Release> =
            lenientJson.parseToJsonElement(body).jsonObject.getValue("aaData").jsonArray.mapNotNull { row ->
                val links = row.jsonArray.take(2).map { Jsoup.parseBodyFragment(it.jsonPrimitive.content).selectFirst("a[href]") }
                val release = links.getOrNull(1) ?: return@mapNotNull null
                val url = release.attr("href").takeIf { it.startsWith("$METAL_ARCHIVES/") } ?: return@mapNotNull null
                Release(links[0]?.text().orEmpty(), release.text(), url)
            }

        fun parseReleaseCover(html: String): String? =
            Jsoup.parse(html).selectFirst("a#cover[href]")?.attr("href")?.takeIf { it.startsWith("https://") }

        private fun objects(body: String, key: String): List<JsonObject> =
            (lenientJson.parseToJsonElement(body).jsonObject[key] as? JsonArray).orEmpty().map { it.jsonObject }
    }
}

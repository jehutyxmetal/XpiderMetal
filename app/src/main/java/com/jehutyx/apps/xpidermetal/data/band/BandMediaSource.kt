package com.jehutyx.apps.xpidermetal.data.band

import com.jehutyx.apps.xpidermetal.core.util.MetalQueryNormalizer
import com.jehutyx.apps.xpidermetal.data.lyrics.HttpHeaders
import com.jehutyx.apps.xpidermetal.data.lyrics.getString
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import org.jsoup.Jsoup
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Photos from Wikimedia Commons, names of music videos from the iTunes catalog and related artists from
 * Deezer. None of them needs a key. They are extras of the page, so a failure is the same as nothing.
 */
@Singleton
class BandMediaSource @Inject constructor(private val client: OkHttpClient) {

    /** Through Wikidata, so that they are of this band and not of whatever has the same name. */
    suspend fun photos(wikidataId: String): List<BandPhoto> {
        val claims = get(
            "https://www.wikidata.org/w/api.php".toHttpUrl().newBuilder()
                .addQueryParameter("action", "wbgetclaims")
                .addQueryParameter("format", "json")
                .addQueryParameter("entity", wikidataId)
                .addQueryParameter("property", "P373")
                .build()
        )
        val category = claims?.let { runCatching { parseCategory(it) }.getOrNull() } ?: return emptyList()
        val files = get(
            "https://commons.wikimedia.org/w/api.php".toHttpUrl().newBuilder()
                .addQueryParameter("action", "query")
                .addQueryParameter("format", "json")
                .addQueryParameter("formatversion", "2")
                .addQueryParameter("generator", "search")
                // Also what is in its subcategories: concerts, members...
                .addQueryParameter("gsrsearch", "deepcat:\"$category\" filetype:bitmap")
                .addQueryParameter("gsrnamespace", "6")
                .addQueryParameter("gsrlimit", "20")
                .addQueryParameter("prop", "imageinfo")
                .addQueryParameter("iiprop", "url|extmetadata")
                .addQueryParameter("iiurlwidth", "960")
                .addQueryParameter("iiextmetadatafilter", "Artist|LicenseShortName")
                .build()
        )
        return files?.let { runCatching { parsePhotos(it) }.getOrNull() }.orEmpty()
    }

    suspend fun videos(artist: String): List<BandVideo> {
        val body = get(
            "https://itunes.apple.com/search".toHttpUrl().newBuilder()
                .addQueryParameter("term", MetalQueryNormalizer.cleanArtistName(artist))
                .addQueryParameter("entity", "musicVideo")
                .addQueryParameter("attribute", "artistTerm")
                .addQueryParameter("limit", "50")
                .build()
        )
        return body?.let { runCatching { parseVideos(it, artist) }.getOrNull() }.orEmpty()
    }

    /** The names of the artists that Deezer considers related, the closest first. */
    suspend fun relatedArtists(artist: String): List<String> {
        val search = get(
            "https://api.deezer.com/search/artist".toHttpUrl().newBuilder()
                .addQueryParameter("q", MetalQueryNormalizer.cleanArtistName(artist))
                .addQueryParameter("limit", "10")
                .build()
        ) ?: return emptyList()
        val id = runCatching { parseDeezerId(search, artist) }.getOrNull() ?: return emptyList()
        val related = get("https://api.deezer.com/artist/$id/related?limit=50".toHttpUrl())
        return related?.let { runCatching { parseNames(it) }.getOrNull() }.orEmpty()
    }

    private suspend fun get(url: HttpUrl): String? =
        client.getString(url.toString(), mapOf("User-Agent" to HttpHeaders.APP_USER_AGENT))

    companion object {
        /** There is no free source of links to all of them, but their exact names are enough to find them. */
        fun youTubeSearch(vararg words: String): String =
            "https://www.youtube.com/results".toHttpUrl().newBuilder()
                .addQueryParameter("search_query", words.joinToString(" ")).build().toString()

        internal fun parseCategory(body: String): String? =
            lenientJson.parseToJsonElement(body).jsonObject["claims"]?.let { it as? JsonObject }
                ?.get("P373")?.jsonArray?.firstOrNull()?.jsonObject
                ?.get("mainsnak")?.jsonObject?.get("datavalue")?.jsonObject?.textOrNull("value")
                ?.replace("\"", "")

        internal fun parsePhotos(body: String): List<BandPhoto> =
            lenientJson.parseToJsonElement(body).jsonObject["query"]?.jsonObject?.get("pages")?.jsonArray.orEmpty()
                .map { it.jsonObject }
                .sortedBy { it["index"]?.jsonPrimitive?.intOrNull ?: Int.MAX_VALUE }
                .mapNotNull { page ->
                    val info = page["imageinfo"]?.jsonArray?.firstOrNull()?.jsonObject ?: return@mapNotNull null
                    val details = info["extmetadata"] as? JsonObject
                    fun detail(name: String) = (details?.get(name) as? JsonObject)?.textOrNull("value")
                        ?.let { Jsoup.parse(it).text() }?.takeIf { it.isNotBlank() }
                    BandPhoto(
                        imageUrl = info.textOrNull("thumburl") ?: return@mapNotNull null,
                        credit = listOfNotNull(detail("Artist"), detail("LicenseShortName"), "Wikimedia Commons").joinToString(" · "),
                        pageUrl = info.textOrNull("descriptionurl") ?: return@mapNotNull null
                    )
                }

        internal fun parseVideos(body: String, artist: String): List<BandVideo> =
            lenientJson.parseToJsonElement(body).jsonObject["results"]?.jsonArray.orEmpty()
                .map { it.jsonObject }
                .filter { MetalQueryNormalizer.isSameArtistName(it.textOrNull("artistName").orEmpty(), artist) }
                .mapNotNull { video ->
                    val title = video.textOrNull("trackName") ?: return@mapNotNull null
                    BandVideo(
                        title = title,
                        thumbnailUrl = video.textOrNull("artworkUrl100")?.replace("100x100bb", "480x480bb"),
                        watchUrl = youTubeSearch(artist, title)
                    )
                }
                .distinctBy { it.title.lowercase() }

        internal fun parseDeezerId(body: String, artist: String): String? =
            data(body).find { MetalQueryNormalizer.isSameArtistName(it.textOrNull("name").orEmpty(), artist) }?.textOrNull("id")

        internal fun parseNames(body: String): List<String> = data(body).mapNotNull { it.textOrNull("name") }

        private fun data(body: String): List<JsonObject> =
            (lenientJson.parseToJsonElement(body).jsonObject["data"] as? JsonArray).orEmpty().map { it.jsonObject }
    }
}

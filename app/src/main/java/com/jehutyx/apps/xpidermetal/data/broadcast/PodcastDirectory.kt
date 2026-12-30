package com.jehutyx.apps.xpidermetal.data.broadcast

import com.jehutyx.apps.xpidermetal.data.band.lenientJson
import com.jehutyx.apps.xpidermetal.data.band.textOrNull
import com.jehutyx.apps.xpidermetal.data.db.PodcastEntity
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import okhttp3.HttpUrl
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

/** The public directory of Apple. It needs no key, but it only answers some twenty times a minute: what it says is kept. */
@Singleton
class PodcastDirectory @Inject constructor(private val http: BroadcastHttp) {
    private val answers = ConcurrentHashMap<String, List<PodcastEntity>>()

    /** @param onlyMusic leaves out what only shares a word with it, such as the podcasts about working with metal */
    @Throws(IOException::class)
    suspend fun search(text: String, countryCode: String, onlyMusic: Boolean = false): List<PodcastEntity> {
        val url = url().addPathSegment("search").addQueryParameter("media", "podcast").addQueryParameter("term", text.trim())
            .addQueryParameter("country", countryCode).addQueryParameter("limit", "$RESULTS").build()
        return remember("$onlyMusic $url") { parse(String(http.get(url.toString())), onlyMusic) }
    }

    /** The most heard ones in a country. */
    @Throws(IOException::class)
    suspend fun top(category: PodcastCategory, countryCode: String): List<PodcastEntity> {
        val chart = url().addPathSegments("${countryCode.lowercase()}/rss/toppodcasts/limit=$TOP/genre=${category.id}/json").build()
        return remember("$chart") {
            val ids = parseChart(String(http.get(chart.toString())))
            if (ids.isEmpty()) return@remember emptyList()
            // The list doesn't say where the feeds are
            val details = url().addPathSegment("lookup").addQueryParameter("id", ids.joinToString(","))
                .addQueryParameter("country", countryCode).build()
            parse(String(http.get(details.toString())), onlyMusic = false)
        }
    }

    private suspend fun remember(key: String, load: suspend () -> List<PodcastEntity>): List<PodcastEntity> =
        answers[key] ?: load().also { if (it.isNotEmpty()) answers[key] = it }

    companion object {
        private const val RESULTS = 100
        private const val TOP = 50

        private fun url() = HttpUrl.Builder().scheme("https").host("itunes.apple.com")

        internal fun parse(body: String, onlyMusic: Boolean): List<PodcastEntity> =
            (root(body)["results"] as? JsonArray).orEmpty().filterIsInstance<JsonObject>()
                .filter { row -> !onlyMusic || genresOf(row).any { it == "${PodcastCategory.MUSIC.id}" } }
                .mapNotNull { row ->
                    PodcastEntity(
                        feedUrl = row.textOrNull("feedUrl")?.takeIf(::isWebAddress) ?: return@mapNotNull null,
                        title = row.textOrNull("collectionName") ?: return@mapNotNull null,
                        author = row.textOrNull("artistName").orEmpty(),
                        coverUrl = row.textOrNull("artworkUrl600") ?: row.textOrNull("artworkUrl100")
                    )
                }.distinctBy { it.feedUrl }

        private fun genresOf(row: JsonObject): List<String> =
            (row["genreIds"] as? JsonArray).orEmpty().mapNotNull { (it as? JsonPrimitive)?.contentOrNull }

        internal fun parseChart(body: String): List<String> {
            val entries = (root(body)["feed"] as? JsonObject)?.get("entry")
            // A single one comes without the list
            val all = (entries as? JsonArray)?.toList() ?: listOfNotNull(entries)
            return all.mapNotNull { entry ->
                (((entry as? JsonObject)?.get("id") as? JsonObject)?.get("attributes") as? JsonObject)?.textOrNull("im:id")
            }
        }

        private fun root(body: String): JsonObject = try {
            lenientJson.parseToJsonElement(body).jsonObject
        } catch (e: IllegalArgumentException) {
            throw IOException(e)
        }
    }
}

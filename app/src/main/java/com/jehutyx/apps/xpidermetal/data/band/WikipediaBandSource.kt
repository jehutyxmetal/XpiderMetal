package com.jehutyx.apps.xpidermetal.data.band

import com.jehutyx.apps.xpidermetal.core.util.MetalQueryNormalizer
import com.jehutyx.apps.xpidermetal.data.lyrics.HttpHeaders
import com.jehutyx.apps.xpidermetal.data.lyrics.getString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class WikipediaBandSource @Inject constructor(private val client: OkHttpClient) {

    /** @param chosen the page that the user said, or [BandOption.NONE] */
    suspend fun find(artist: String, album: String, language: String, chosen: String?): BandMatch<WikipediaArticle> {
        val name = MetalQueryNormalizer.cleanArtistName(artist)
        val noun = if (language == "es") "banda" else "band"
        val url = "https://$language.wikipedia.org/w/api.php".toHttpUrl().newBuilder()
            .addQueryParameter("action", "query")
            .addQueryParameter("format", "json")
            .addQueryParameter("formatversion", "2")
            .addQueryParameter("generator", "search")
            .addQueryParameter("gsrsearch", "intitle:\"${name.replace("\"", "")}\" $noun")
            .addQueryParameter("gsrlimit", "15")
            .addQueryParameter("prop", "extracts|description|info|pageimages|pageprops")
            .addQueryParameter("exintro", "1")
            .addQueryParameter("explaintext", "1")
            .addQueryParameter("exlimit", "max")
            .addQueryParameter("inprop", "url")
            .addQueryParameter("ppprop", "wikibase_item")
            .addQueryParameter("piprop", "thumbnail")
            .addQueryParameter("pithumbsize", "640")
            .addQueryParameter("pilimit", "max")
            .build()
            .toString()
        val body = client.getString(url, mapOf("User-Agent" to HttpHeaders.APP_USER_AGENT))
            ?: return BandMatch(BandLookup.Failed)
        val articles = runCatching { matches(body, artist, album, language) }.getOrNull() ?: return BandMatch(BandLookup.Failed)
        return matchOf(articles, chosen, { it.pageUrl }) { BandOption(it.pageUrl, it.title, it.description.orEmpty(), it.imageUrl) }
    }

    companion object {
        private val json = Json { ignoreUnknownKeys = true }
        private val QUALIFIER = Regex("""\s*\([^)]*\)\s*$""")

        // Not \b: for Java it only knows ASCII letters, and misses the beginning of "álbum"
        private const val START = """(?<!\p{L})"""
        private const val END = """(?!\p{L})"""
        private val MUSIC_ACT = Regex(
            START + """(bands?|musicians?|singers?|vocalists?|guitarists?|bassists?|drummers?|rappers?|composers?|duo|trio|""" +
                """supergroup|musical|banda|grupo|músic[oa]s?|cantantes?|cantautora?|vocalista|guitarrista|""" +
                """bajista|baterista|rapero|compositora?|dúo|supergrupo|project|proyecto)""" + END,
            RegexOption.IGNORE_CASE
        )
        private val OTHER_WORK = Regex(
            START + """(albums?|singles?|songs?|films?|discography|álbum(es)?|canción|canciones|sencillos?|película|discografía)""" + END,
            RegexOption.IGNORE_CASE
        )

        /** Those whose title is the name of the artist and that are about someone who makes music. Null if it answered with an error. */
        internal fun matches(
            body: String,
            artist: String,
            album: String,
            language: String = "en"
        ): List<WikipediaArticle>? {
            val root = json.parseToJsonElement(body).jsonObject
            if (root["error"] != null) return null
            return root["query"]?.jsonObject?.get("pages")?.jsonArray.orEmpty()
                .map { it.jsonObject }
                .filter { page ->
                    val title = page.text("title").orEmpty()
                    MetalQueryNormalizer.isSameArtistName(QUALIFIER.replace(title, ""), artist) && isMusicAct(page)
                }
                .sortedWith(
                    compareByDescending<JsonObject> { page ->
                        val extract = page.text("extract").orEmpty()
                        when {
                            album.isNotBlank() && extract.contains(
                                MetalQueryNormalizer.cleanAlbumName(album), ignoreCase = true
                            ) -> 2
                            extract.contains("metal", ignoreCase = true) -> 1
                            else -> 0
                        }
                    }.thenBy { it["index"]?.jsonPrimitive?.intOrNull ?: Int.MAX_VALUE }
                )
                .mapNotNull { page ->
                    WikipediaArticle(
                        title = page.text("title").orEmpty(),
                        description = page.text("description"),
                        extract = page.text("extract").orEmpty().trim(),
                        imageUrl = page["thumbnail"]?.jsonObject?.text("source"),
                        pageUrl = page.text("fullurl") ?: return@mapNotNull null,
                        language = language,
                        wikidataId = page["pageprops"]?.jsonObject?.text("wikibase_item")
                    )
                }
        }

        private fun isMusicAct(page: JsonObject): Boolean {
            val extract = page.text("extract").orEmpty()
            if (extract.isBlank()) return false
            // The short description says what it is; without a useful one, the first sentences do
            val qualifier = QUALIFIER.find(page.text("title").orEmpty())?.value.orEmpty()
            val summary = page.text("description").orEmpty() + " " + qualifier
            if (OTHER_WORK.containsMatchIn(summary)) return false
            return MUSIC_ACT.containsMatchIn(summary) || MUSIC_ACT.containsMatchIn(extract.take(250))
        }

        private fun JsonObject.text(key: String): String? =
            get(key)?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
    }
}

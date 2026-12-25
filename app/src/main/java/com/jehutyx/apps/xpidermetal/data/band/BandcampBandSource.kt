package com.jehutyx.apps.xpidermetal.data.band

import com.jehutyx.apps.xpidermetal.core.util.MetalQueryNormalizer
import com.jehutyx.apps.xpidermetal.data.lyrics.HttpHeaders
import com.jehutyx.apps.xpidermetal.data.lyrics.getString
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.jsoup.Jsoup
import org.jsoup.nodes.Element
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

/** A search result of Bandcamp. */
data class BandcampRef(
    val name: String,
    val location: String?,
    val tags: List<String>,
    val imageUrl: String?,
    val pageUrl: String
)

data class BandcampRelease(val title: String, val coverUrl: String?, val pageUrl: String)

data class BandcampBand(
    val ref: BandcampRef,
    /** What the band has at the top of its page, which is nearly always its logo. */
    val logoUrl: String?,
    val biography: String?,
    val releases: List<BandcampRelease>
)

/** Bandcamp has no public API: this uses the search of its website and reads the page of the band. */
@Singleton
class BandcampBandSource @Inject constructor(private val client: OkHttpClient) {

    /** @param chosen the page that the user said, or [BandOption.NONE] */
    suspend fun find(artist: String, album: String, genre: String, chosen: String?): BandMatch<BandcampBand> {
        val body = search(MetalQueryNormalizer.cleanArtistName(artist)) ?: return BandMatch(BandLookup.Failed)
        val refs = runCatching { parseSearch(body) }.getOrNull() ?: return BandMatch(BandLookup.Failed)
        val sameName = refs.filter { MetalQueryNormalizer.isSameArtistName(it.name, artist) }
        val options = sameName.map { ref ->
            BandOption(ref.pageUrl, ref.name, listOfNotNull(ref.location, ref.tags.firstOrNull()).joinToString(" · "), ref.imageUrl)
        }
        if (chosen == BandOption.NONE || sameName.isEmpty()) return BandMatch(BandLookup.NotFound, options)
        sameName.find { it.pageUrl == chosen }?.let { ref ->
            return BandMatch(load(ref)?.let { BandLookup.Found(it) } ?: BandLookup.Failed, options)
        }

        // Anyone can use any name here: only one with this album, or at least with this kind of music, is taken as right
        val bands = coroutineScope { sameName.take(MAX_PAGES).map { async { load(it) } }.awaitAll() }
        if (bands.all { it == null }) return BandMatch(BandLookup.Failed, options)
        val found = bands.filterNotNull().let { loaded ->
            loaded.find { band -> album.isNotBlank() && band.releases.any { MetalQueryNormalizer.isSameAlbum(it.title, album) } }
                ?: loaded.find { sharesGenre(it.ref.tags, genre) }
        }
        return BandMatch(found?.let { BandLookup.Found(it) } ?: BandLookup.NotFound, options)
    }

    private suspend fun load(ref: BandcampRef): BandcampBand? =
        client.getString("${ref.pageUrl}/music", mapOf("User-Agent" to HttpHeaders.APP_USER_AGENT))?.let { parsePage(it, ref) }

    private suspend fun search(name: String): String? = withContext(Dispatchers.IO) {
        val body = buildJsonObject {
            put("search_text", name)
            put("search_filter", "b")
            put("full_page", false)
        }.toString().toRequestBody("application/json".toMediaType())
        val request = Request.Builder().url(SEARCH_URL).header("User-Agent", HttpHeaders.APP_USER_AGENT).post(body).build()
        try {
            client.newCall(request).execute().use { if (it.isSuccessful) it.body?.string() else null }
        } catch (_: IOException) {
            null
        }
    }

    companion object {
        private const val SEARCH_URL = "https://bandcamp.com/api/bcsearch_public_api/1/autocomplete_elastic"
        private const val MAX_PAGES = 3
        private val WORDS = Regex("""[^\p{L}\p{N}]+""")

        internal fun parseSearch(body: String): List<BandcampRef> {
            val results = lenientJson.parseToJsonElement(body).jsonObject.getValue("auto").jsonObject["results"] as? JsonArray
            return results.orEmpty().map { it.jsonObject }.mapNotNull { item ->
                if (item.textOrNull("type") != "b" || item["is_label"]?.jsonPrimitive?.content == "true") return@mapNotNull null
                BandcampRef(
                    name = item.textOrNull("name") ?: return@mapNotNull null,
                    location = item.textOrNull("location"),
                    tags = (item["tag_names"] as? JsonArray).orEmpty().mapNotNull { (it as? JsonPrimitive)?.content },
                    imageUrl = item.textOrNull("img")?.takeIf { it.startsWith("https://") },
                    pageUrl = item.textOrNull("item_url_root")?.trimEnd('/')?.takeIf { it.startsWith("https://") } ?: return@mapNotNull null
                )
            }
        }

        internal fun parsePage(html: String, ref: BandcampRef): BandcampBand {
            val doc = Jsoup.parse(html, ref.pageUrl)
            val logo = runCatching {
                lenientJson.parseToJsonElement(doc.selectFirst("[data-band]")!!.attr("data-band")).jsonObject
                    .getValue("header_desktop").jsonObject.getValue("image").jsonObject.textOrNull("https_url")
            }.getOrNull()
            return BandcampBand(
                ref = ref,
                logoUrl = logo?.takeIf { it.startsWith("https://") },
                biography = doc.selectFirst("#bio-text")?.let(::textOf),
                releases = doc.select("li.music-grid-item").mapNotNull { item ->
                    val url = item.selectFirst("a[href]")?.absUrl("href")?.takeIf { it.startsWith("https://") } ?: return@mapNotNull null
                    val image = item.selectFirst("img")
                    // Those further down are only loaded when they come into sight
                    val cover = image?.attr("data-original")?.ifEmpty { image.attr("src") }?.takeIf { it.startsWith("https://") }
                    val title = item.selectFirst("p.title")?.ownText()?.trim().orEmpty()
                    if (title.isEmpty()) null else BandcampRelease(title, cover, url)
                }
            )
        }

        /** With its line breaks, and without the button that shows the rest. */
        private fun textOf(element: Element): String? {
            val copy = element.clone()
            copy.select(".peekaboo-link").remove()
            copy.select("br").forEach { it.after("\\n") }
            return copy.text().replace("\\n", "\n").lines().joinToString("\n") { it.trim() }
                .replace(Regex("\n{3,}"), "\n\n").trim().takeIf { it.isNotEmpty() }
        }

        /** Some word in common, such as "Metal": the tags of Bandcamp are written by the bands. */
        internal fun sharesGenre(tags: List<String>, genre: String): Boolean {
            val words = genre.lowercase().split(WORDS).filterTo(HashSet()) { it.length > 2 }
            return tags.any { tag -> tag.lowercase().split(WORDS).any { it in words } }
        }
    }
}

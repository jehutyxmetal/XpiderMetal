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
import kotlinx.serialization.json.JsonObject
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
import java.math.BigDecimal
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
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

/** What the page of an album or of a song says. */
data class BandcampAlbum(
    val title: String,
    val artist: String?,
    val coverUrl: String?,
    /** Null if it has none or if it isn't understood. */
    val releaseDate: LocalDate?,
    val label: String?,
    /** That of the digital edition. */
    val price: BandcampPrice?,
    val about: String?,
    val credits: String?,
    val tracks: List<AlbumTrack>
)

/** With an [amount] of 0 the buyer decides. */
data class BandcampPrice(val amount: BigDecimal, val currency: String)

/**
 * Bandcamp has no public API: this reads the page of the band. MusicBrainz says which one it is, and otherwise the
 * search of the website of Bandcamp.
 */
@Singleton
class BandcampBandSource @Inject constructor(
    private val client: OkHttpClient,
    private val musicBrainz: MusicBrainzSource
) {

    /** @param chosen the page that the user said, or [BandOption.NONE] */
    suspend fun find(artist: String, album: String, genre: String, chosen: String?): BandMatch<BandcampBand> {
        if (chosen == null) {
            val linked = musicBrainz.bandcampPage(artist, album)?.let { load(BandcampRef(artist, null, emptyList(), null, it)) }
            if (linked != null) return BandMatch(BandLookup.Found(linked), listOf(optionOf(linked.ref)))
        }
        val body = search(MetalQueryNormalizer.cleanArtistName(artist)) ?: return BandMatch(BandLookup.Failed)
        val refs = runCatching { parseSearch(body) }.getOrNull() ?: return BandMatch(BandLookup.Failed)
        val sameName = refs.filter { MetalQueryNormalizer.isSameArtistName(it.name, artist) }
        val options = sameName.map(::optionOf)
        // One that came from MusicBrainz may have another name in the search
        if (chosen != null && chosen != BandOption.NONE && sameName.none { it.pageUrl == chosen }) {
            val band = load(BandcampRef(artist, null, emptyList(), null, chosen)) ?: return BandMatch(BandLookup.Failed, options)
            return BandMatch(BandLookup.Found(band), listOf(optionOf(band.ref)) + options)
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

    private fun optionOf(ref: BandcampRef) =
        BandOption(ref.pageUrl, ref.name, listOfNotNull(ref.location, ref.tags.firstOrNull()).joinToString(" · "), ref.imageUrl)

    /** @param url of a [BandcampRelease] */
    suspend fun album(url: String): BandLookup<BandcampAlbum> {
        val html = client.getString(url, mapOf("User-Agent" to HttpHeaders.APP_USER_AGENT)) ?: return BandLookup.Failed
        return withContext(Dispatchers.Default) { runCatching { parseAlbum(html) }.getOrNull() }?.let { BandLookup.Found(it) } ?: BandLookup.Failed
    }

    /** See [parseAppLink]. */
    suspend fun appLinkOf(page: String, isAlbum: Boolean, album: String): String? {
        val url = if (isAlbum) page else "${page.trimEnd('/')}/music"
        val html = client.getString(url, mapOf("User-Agent" to HttpHeaders.APP_USER_AGENT)) ?: return null
        return withContext(Dispatchers.Default) { runCatching { parseAppLink(html, album) }.getOrNull() }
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
        private val DATE = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH)
        private val LENGTH = Regex("""P(\d+)H(\d+)M(\d+)S""")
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
                // Only the search knows the tags, and only the page is read when MusicBrainz gives the link
                ref = ref.copy(
                    location = ref.location ?: doc.selectFirst("#band-name-location .location")?.text()?.trim()?.ifEmpty { null },
                    imageUrl = ref.imageUrl ?: doc.selectFirst("img.band-photo")?.absUrl("src")?.takeIf { it.startsWith("https://") }
                ),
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

        /** The address that the app has for a record: the one called [album], or the first one of the page. */
        internal fun parseAppLink(html: String, album: String): String? {
            val doc = Jsoup.parse(html)
            val records = doc.select("li.music-grid-item[data-item-id]")
            val chosen = records.find { album.isNotBlank() && MetalQueryNormalizer.isSameAlbum(it.selectFirst("p.title")?.ownText().orEmpty(), album) } ?: records.firstOrNull()
            val (type, id) = if (chosen != null) {
                chosen.attr("data-item-id").let { it.substringBefore('-').take(1) to it.substringAfter('-') }
            } else {
                // A band with a single record shows it instead of the list
                val page = lenientJson.parseToJsonElement(doc.selectFirst("meta[name=bc-page-properties]")?.attr("content") ?: return null).jsonObject
                page.textOrNull("item_type").orEmpty() to page.textOrNull("item_id").orEmpty()
            }
            if (type != "a" && type != "t" || id.isEmpty() || !id.all(Char::isDigit)) return null
            return "x-bandcamp://show_tralbum?tralbum_type=$type&tralbum_id=$id"
        }

        /** From the data that the page has for the search engines. */
        internal fun parseAlbum(html: String): BandcampAlbum {
            val doc = Jsoup.parse(html)
            val data = lenientJson.parseToJsonElement(doc.selectFirst("script[type=application/ld+json]")!!.data()).jsonObject
            // A song that is sold alone has its editions one step further
            val editions = (data["albumRelease"] ?: (data["inAlbum"] as? JsonObject)?.get("albumRelease")) as? JsonArray
            val digital = editions.orEmpty().filterIsInstance<JsonObject>().let { all ->
                all.find { it.textOrNull("musicReleaseFormat") == "DigitalFormat" } ?: all.find { it.textOrNull("@id") == data.textOrNull("@id") }
            }
            val songs = ((data["track"] as? JsonObject)?.get("itemListElement") as? JsonArray).orEmpty().map { it.jsonObject }
            return BandcampAlbum(
                title = data.textOrNull("name")!!,
                artist = (data["byArtist"] as? JsonObject)?.textOrNull("name"),
                coverUrl = (data.textOrNull("image") ?: ((data["image"] as? JsonArray)?.firstOrNull() as? JsonPrimitive)?.content)
                    ?.takeIf { it.startsWith("https://") },
                releaseDate = data.textOrNull("datePublished")?.let(::dateOf),
                label = (data["recordLabel"] as? JsonObject)?.textOrNull("name"),
                price = (digital?.get("offers") as? JsonObject)?.let { offer ->
                    val amount = offer.textOrNull("price")?.toBigDecimalOrNull()
                    val currency = offer.textOrNull("priceCurrency")
                    if (amount != null && currency != null) BandcampPrice(amount, currency) else null
                },
                about = data.textOrNull("description"),
                credits = data.textOrNull("creditText"),
                tracks = songs.mapNotNull { entry ->
                    val song = entry["item"] as? JsonObject
                    val title = song?.textOrNull("name") ?: return@mapNotNull null
                    AlbumTrack(entry.textOrNull("position").orEmpty(), title, lengthOf(song.textOrNull("duration")))
                }
            )
        }

        /** Such as `16 Oct 2015 00:00:00 GMT`. */
        private fun dateOf(text: String): LocalDate? =
            runCatching { LocalDate.parse(text.split(' ').take(3).joinToString(" "), DATE) }.getOrNull()

        /** `P00H04M17S` is `4:17`. Blank for a song that can't be listened to yet. */
        private fun lengthOf(duration: String?): String {
            val (hours, minutes, seconds) = LENGTH.matchEntire(duration.orEmpty())?.destructured ?: return ""
            val total = hours.toInt() * 3600 + minutes.toInt() * 60 + seconds.toInt()
            if (total == 0) return ""
            val rest = "%02d".format(Locale.ROOT, total % 60)
            return if (total < 3600) "${total / 60}:$rest" else "${total / 3600}:${"%02d".format(Locale.ROOT, total / 60 % 60)}:$rest"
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

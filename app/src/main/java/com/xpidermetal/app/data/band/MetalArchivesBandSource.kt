package com.xpidermetal.app.data.band

import com.xpidermetal.app.core.util.MetalQueryNormalizer
import com.xpidermetal.app.data.lyrics.HttpHeaders
import com.xpidermetal.app.data.lyrics.getString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import org.jsoup.Jsoup
import javax.inject.Inject
import javax.inject.Singleton

/** Encyclopaedia Metallum has no API: this reads its search and the page of the band. */
@Singleton
class MetalArchivesBandSource @Inject constructor(private val client: OkHttpClient) {

    suspend fun find(artist: String, album: String, genre: String): BandLookup<MetalArchivesBand> {
        val url = "$BASE_URL/search/ajax-band-search/".toHttpUrl().newBuilder()
            .addQueryParameter("field", "name")
            .addQueryParameter("query", MetalQueryNormalizer.cleanArtistName(artist))
            .addQueryParameter("sEcho", "1")
            .addQueryParameter("iDisplayStart", "0")
            .addQueryParameter("iDisplayLength", "200")
            .build()
            .toString()
        val body = get(url) ?: return BandLookup.Failed
        val matches = runCatching { parseSearch(body) }.getOrNull()
            ?.filter { MetalQueryNormalizer.isSameArtistName(it.name, artist) }
            ?: return BandLookup.Failed
        if (matches.isEmpty()) return BandLookup.NotFound

        // Many bands share a name: the right one released this album, or at least plays this genre
        val chosen = matches.singleOrNull()
            ?: bandOfAlbum(artist, album)?.let { id -> matches.find { it.id == id } }
            ?: matches.find { genre.isNotBlank() && it.genre.equals(genre, ignoreCase = true) }
            ?: matches.find { genre.isNotBlank() && it.genre.contains(genre, ignoreCase = true) }
            ?: matches.first()
        return load(chosen, matches - chosen)
    }

    private suspend fun bandOfAlbum(artist: String, album: String): Long? {
        if (album.isBlank()) return null
        val url = "$BASE_URL/search/ajax-advanced/searching/albums/".toHttpUrl().newBuilder()
            .addQueryParameter("bandName", MetalQueryNormalizer.cleanArtistName(artist))
            .addQueryParameter("releaseTitle", MetalQueryNormalizer.cleanAlbumName(album))
            .addQueryParameter("sEcho", "1")
            .addQueryParameter("iDisplayStart", "0")
            .addQueryParameter("iDisplayLength", "200")
            .build()
            .toString()
        return get(url)?.let { body -> runCatching { parseBandOfAlbum(body, artist, album) }.getOrNull() }
    }

    suspend fun load(
        ref: MetalArchivesRef,
        sameName: List<MetalArchivesRef>
    ): BandLookup<MetalArchivesBand> {
        val html = get(ref.pageUrl) ?: return BandLookup.Failed
        val releases = get("$BASE_URL/band/discography/id/${ref.id}/tab/all")?.let(::parseReleases).orEmpty()
        return BandLookup.Found(parseBand(html, ref, releases).copy(sameName = sameName))
    }

    /** The names of the bands that its users recommend, the most voted first. Empty if it doesn't answer. */
    suspend fun similarTo(bandId: Long): List<String> =
        get("$BASE_URL/band/ajax-recommendations/id/$bandId/showMoreSimilar/1")?.let(::parseSimilar).orEmpty()

    private suspend fun get(url: String): String? =
        client.getString(url, mapOf("User-Agent" to HttpHeaders.APP_USER_AGENT))

    companion object {
        private const val BASE_URL = "https://www.metal-archives.com"
        private val json = Json { ignoreUnknownKeys = true; isLenient = true }
        private val BAND_ID = Regex("""/(\d+)/?(?:[?#].*)?$""")

        internal fun parseSearch(body: String): List<MetalArchivesRef> =
            json.parseToJsonElement(body).jsonObject.getValue("aaData").jsonArray.mapNotNull { row ->
                val cells = row.jsonArray.map { it.jsonPrimitive.content }
                if (cells.size < 3) return@mapNotNull null
                val link = Jsoup.parseBodyFragment(cells[0]).selectFirst("a[href]") ?: return@mapNotNull null
                val url = link.attr("href").takeIf { it.startsWith("$BASE_URL/") } ?: return@mapNotNull null
                MetalArchivesRef(
                    id = BAND_ID.find(url)?.groupValues?.get(1)?.toLongOrNull() ?: return@mapNotNull null,
                    name = link.text(),
                    genre = Jsoup.parse(cells[1]).text(),
                    country = Jsoup.parse(cells[2]).text(),
                    pageUrl = url
                )
            }

        /** The id of the band with exactly this name and album; the search also returns similar ones. */
        internal fun parseBandOfAlbum(body: String, artist: String, album: String): Long? =
            json.parseToJsonElement(body).jsonObject.getValue("aaData").jsonArray.firstNotNullOfOrNull { row ->
                val links = row.jsonArray.take(2)
                    .map { Jsoup.parseBodyFragment(it.jsonPrimitive.content).selectFirst("a[href]") }
                val band = links.getOrNull(0) ?: return@firstNotNullOfOrNull null
                val release = links.getOrNull(1) ?: return@firstNotNullOfOrNull null
                if (!MetalQueryNormalizer.isSameArtistName(band.text(), artist) ||
                    !MetalQueryNormalizer.isSameAlbum(release.text(), album)
                ) {
                    return@firstNotNullOfOrNull null
                }
                BAND_ID.find(band.attr("href"))?.groupValues?.get(1)?.toLongOrNull()
            }

        internal fun parseBand(html: String, ref: MetalArchivesRef, releases: List<BandRelease>): MetalArchivesBand {
            val doc = Jsoup.parse(html)
            val facts = doc.select("#band_stats dt").associate { dt ->
                dt.text().trim().trimEnd(':').lowercase() to dt.nextElementSibling()?.text()?.trim().orEmpty()
            }

            fun fact(vararg names: String) =
                names.firstNotNullOfOrNull { facts[it] }?.takeIf { it.isNotBlank() && !it.equals("N/A", ignoreCase = true) }

            return MetalArchivesBand(
                ref = ref,
                location = fact("location"),
                status = fact("status"),
                formedIn = fact("formed in"),
                themes = fact("themes", "lyrical themes"),
                label = fact("current label", "last label"),
                yearsActive = fact("years active"),
                lineup = doc.select("#band_tab_members_current tr.lineupRow").mapNotNull { row ->
                    val cells = row.select("> td")
                    val name = cells.firstOrNull()?.selectFirst("a")?.text() ?: return@mapNotNull null
                    BandMember(name, cells.getOrNull(1)?.text()?.replace('\u00a0', ' ')?.trim().orEmpty())
                },
                releases = releases
            )
        }

        internal fun parseSimilar(html: String): List<String> =
            Jsoup.parse(html).select("#artist_list tr[id^=recRow] > td:first-child a").map { it.text() }

        internal fun parseReleases(html: String): List<BandRelease> =
            Jsoup.parse(html).select("table.discog tbody tr").mapNotNull { row ->
                val cells = row.select("> td")
                if (cells.size < 3) return@mapNotNull null
                BandRelease(title = cells[0].text(), type = cells[1].text(), year = cells[2].text())
            }
    }
}

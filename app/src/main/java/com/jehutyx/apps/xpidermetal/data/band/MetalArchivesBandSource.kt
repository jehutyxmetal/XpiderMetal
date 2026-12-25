package com.jehutyx.apps.xpidermetal.data.band

import com.jehutyx.apps.xpidermetal.core.util.MetalQueryNormalizer
import com.jehutyx.apps.xpidermetal.data.lyrics.HttpHeaders
import com.jehutyx.apps.xpidermetal.data.lyrics.getString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element
import javax.inject.Inject
import javax.inject.Singleton

/** Encyclopaedia Metallum has no API: this reads its search and the page of the band. */
@Singleton
class MetalArchivesBandSource @Inject constructor(private val client: OkHttpClient) {

    suspend fun find(artist: String, album: String, genre: String, chosenId: String?): BandMatch<MetalArchivesBand> {
        val url = "$BASE_URL/search/ajax-band-search/".toHttpUrl().newBuilder()
            .addQueryParameter("field", "name")
            .addQueryParameter("query", MetalQueryNormalizer.cleanArtistName(artist))
            .addQueryParameter("sEcho", "1")
            .addQueryParameter("iDisplayStart", "0")
            .addQueryParameter("iDisplayLength", "200")
            .build()
            .toString()
        val body = get(url) ?: return BandMatch(BandLookup.Failed)
        val matches = runCatching { parseSearch(body) }.getOrNull()
            ?.filter { MetalQueryNormalizer.isSameArtistName(it.name, artist) }
            ?: return BandMatch(BandLookup.Failed)
        val options = matches.map { BandOption(it.id.toString(), it.name, "${it.country} · ${it.genre}", it.logoUrls.first()) }
        if (matches.isEmpty() || chosenId == BandOption.NONE) return BandMatch(BandLookup.NotFound, options)

        // Many bands share a name: the right one released this album, or at least plays this genre
        val chosen = matches.find { it.id.toString() == chosenId }
            ?: matches.singleOrNull()
            ?: bandOfAlbum(artist, album)?.let { id -> matches.find { it.id == id } }
            ?: matches.find { genre.isNotBlank() && it.genre.equals(genre, ignoreCase = true) }
            ?: matches.find { genre.isNotBlank() && it.genre.contains(genre, ignoreCase = true) }
            ?: matches.first()
        return BandMatch(load(chosen), options)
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

    private suspend fun load(ref: MetalArchivesRef): BandLookup<MetalArchivesBand> {
        val html = get(ref.pageUrl) ?: return BandLookup.Failed
        val releases = get("$BASE_URL/band/discography/id/${ref.id}/tab/all")?.let(::parseReleases).orEmpty()
        return BandLookup.Found(parseBand(html, ref, releases))
    }

    /** The photo, the bands and the projects of someone, by the address of their page. Without the band [except]. */
    suspend fun member(memberUrl: String, except: Long?): BandLookup<MemberPage> {
        if (!memberUrl.startsWith("$BASE_URL/")) return BandLookup.NotFound
        return get(memberUrl)?.let { BandLookup.Found(parseMember(it, except)) } ?: BandLookup.Failed
    }

    suspend fun album(albumUrl: String): BandLookup<AlbumPage> {
        if (!albumUrl.startsWith("$BASE_URL/")) return BandLookup.NotFound
        return get(albumUrl)?.let { BandLookup.Found(parseAlbum(it)) } ?: BandLookup.Failed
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
                lineup = doc.select("#band_tab_members_current tr.lineupRow").mapNotNull(::parseMemberRow),
                releases = releases
            )
        }

        private fun parseMemberRow(row: Element): BandMember? {
            val cells = row.select("> td")
            val link = cells.firstOrNull()?.selectFirst("a") ?: return null
            return BandMember(link.text(), cells.getOrNull(1)?.cleanText().orEmpty(), link.pageUrl())
        }

        private fun Element.cleanText(): String = text().replace('\u00a0', ' ').trim()

        private fun Element.pageUrl(): String? = attr("href").substringBefore('#').takeIf { it.startsWith("$BASE_URL/") }

        /**
         * Its images are in a folder for each of the first four digits of the id: `/images/5/3/8/538.jpg`. Only their
         * page tells the extension, so these are the usual ones, to be tried in order.
         */
        internal fun imageUrls(pageUrl: String?, suffix: String = ""): List<String> {
            val id = pageUrl?.let { BAND_ID.find(it) }?.groupValues?.get(1) ?: return emptyList()
            val folder = id.take(4).toList().joinToString("/")
            return listOf("jpg", "png", "jpeg").map { "$BASE_URL/images/$folder/$id$suffix.$it" }
        }

        internal fun parseAlbum(html: String): AlbumPage {
            val doc = Jsoup.parse(html)
            val facts = doc.select("#album_info dt").associate {
                it.text().trim().trimEnd(':').lowercase() to it.nextElementSibling()?.text()?.trim().orEmpty()
            }
            val tracks = mutableListOf<AlbumTrack>()
            var part: String? = null
            for (row in doc.select("table.table_lyrics tr")) {
                val cells = row.select("> td")
                when {
                    row.hasClass("sideRow") || row.hasClass("discRow") -> part = row.cleanText().ifBlank { null }
                    (row.hasClass("even") || row.hasClass("odd")) && cells.size >= 3 ->
                        tracks += AlbumTrack(cells[0].cleanText().trimEnd('.'), cells[1].cleanText(), cells[2].cleanText(), part)
                }
            }
            // With guests, there is also a list of everyone
            val lineup = doc.selectFirst("#album_all_members_lineup") ?: doc.selectFirst("#album_members_lineup")
            return AlbumPage(
                artist = doc.selectFirst("h2.band_name")?.text()?.takeIf { it.isNotBlank() },
                coverUrl = doc.imageUrl("cover"),
                type = facts["type"],
                releaseDate = facts["release date"],
                label = facts["label"],
                format = facts["format"],
                length = doc.selectFirst("table.table_lyrics td > strong")?.text(),
                tracks = tracks,
                lineup = lineup?.select("tr.lineupRow")?.mapNotNull(::parseMemberRow).orEmpty()
            )
        }

        private fun Document.imageUrl(id: String): String? =
            selectFirst("a#$id[href]")?.attr("href")?.takeIf { it.startsWith("https://") }

        internal fun parseMember(html: String, except: Long?): MemberPage {
            val doc = Jsoup.parse(html)
            return MemberPage(doc.imageUrl("artist"), parseMemberBands(doc, except))
        }

        /** What is behind the tabs of the page. Not the one of those who only produced or drew. */
        private fun parseMemberBands(doc: Document, except: Long?): List<MemberBand> {
            return MemberBandGroup.entries.flatMap { group ->
                doc.select("#artist_tab_${group.name.lowercase()} .member_in_band").mapNotNull { item ->
                    val title = item.selectFirst(".member_in_band_name") ?: return@mapNotNull null
                    val url = title.selectFirst("a[href]")?.pageUrl()
                    val id = url?.let { BAND_ID.find(it) }?.groupValues?.get(1)?.toLongOrNull()
                    if (id != null && id == except) return@mapNotNull null
                    val role = item.selectFirst(".member_in_band_role")?.cleanText().orEmpty()
                    MemberBand(title.text(), role, group, url)
                }
            }
        }

        internal fun parseSimilar(html: String): List<String> =
            Jsoup.parse(html).select("#artist_list tr[id^=recRow] > td:first-child a").map { it.text() }

        internal fun parseReleases(html: String): List<BandRelease> =
            Jsoup.parse(html).select("table.discog tbody tr").mapNotNull { row ->
                val cells = row.select("> td")
                if (cells.size < 3) return@mapNotNull null
                BandRelease(cells[0].text(), cells[1].text(), cells[2].text(), cells[0].selectFirst("a[href]")?.pageUrl())
            }
    }
}

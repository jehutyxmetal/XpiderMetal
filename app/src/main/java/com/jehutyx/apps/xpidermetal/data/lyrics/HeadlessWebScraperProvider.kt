package com.jehutyx.apps.xpidermetal.data.lyrics

import com.jehutyx.apps.xpidermetal.core.model.LyricsCandidate
import com.jehutyx.apps.xpidermetal.core.model.LyricsSettings
import com.jehutyx.apps.xpidermetal.core.model.LyricsSourceType
import com.jehutyx.apps.xpidermetal.core.model.ScraperSiteConfig
import com.jehutyx.apps.xpidermetal.core.util.LrcParser
import com.jehutyx.apps.xpidermetal.core.util.MetalQueryNormalizer
import com.jehutyx.apps.xpidermetal.core.util.NormalizedSearchQuery
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element
import java.net.URLEncoder
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Default background headless web scraper supporting metal-focused and mainstream sites
 * without official APIs: Encyclopaedia Metallum (Metal-Archives), Genius, DarkLyrics,
 * AZLyrics, plus any custom sites configured by the user in Settings.
 */
@Singleton
class HeadlessWebScraperProvider @Inject constructor(
    private val client: OkHttpClient
) : LyricsProvider {

    override val name: String = "Web Scraper"
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    override suspend fun search(
        query: NormalizedSearchQuery,
        settings: LyricsSettings
    ): List<LyricsCandidate> {
        if (!settings.enableHeadlessScraperByDefault) return emptyList()

        val enabledSites = settings.scraperSites.filter { it.enabled }
        val results = mutableListOf<LyricsCandidate>()

        for (site in enabledSites) {
            val found = when (site.id) {
                "metal_archives" -> scrapeMetalArchives(query)
                "genius" -> scrapeGeniusWeb(query)
                "darklyrics" -> scrapeDarkLyrics(query)
                "azlyrics" -> scrapeAzLyrics(query)
                else -> scrapeCustomSite(site, query)
            }
            results.addAll(found)
        }

        return results.sortedByDescending { it.matchScore }
    }

    /**
     * Encyclopaedia Metallum (metal-archives.com) — unmatched coverage for Black, Death, Thrash,
     * Doom, Heavy, and underground Metal subgenres.
     */
    private suspend fun scrapeMetalArchives(query: NormalizedSearchQuery): List<LyricsCandidate> {
        val ajaxUrl = "https://www.metal-archives.com/search/ajax-song-search/".toHttpUrl().newBuilder()
            .addQueryParameter("field", "title")
            .addQueryParameter("query", query.cleanTitle)
            .addQueryParameter("bandName", query.cleanArtist)
            .build()
            .toString()

        val body = client.getString(
            ajaxUrl,
            mapOf("X-Requested-With" to "XMLHttpRequest")
        ) ?: return emptyList()

        val rows = runCatching {
            json.parseToJsonElement(body).jsonObject["aaData"]?.jsonArray
        }.getOrNull() ?: return emptyList()

        val results = mutableListOf<LyricsCandidate>()
        for (rowEl in rows.take(2)) {
            val cols = rowEl.jsonArray
            if (cols.size < 5) continue
            val bandName = Jsoup.parse(cols[0].jsonPrimitive.content).text()
            val albumName = Jsoup.parse(cols[1].jsonPrimitive.content).text()
            val songTitle = Jsoup.parse(cols[3].jsonPrimitive.content).text()
            val lyricsLinkHtml = cols[4].jsonPrimitive.content
            val songId = Regex("""id="lyricsLink_(\d+)"""").find(lyricsLinkHtml)?.groupValues?.getOrNull(1)
                ?: continue

            val lyricsUrl = "https://www.metal-archives.com/release/ajax-view-lyrics/id/$songId"
            val lyricsHtml = client.getString(
                lyricsUrl,
                mapOf("X-Requested-With" to "XMLHttpRequest")
            ) ?: continue

            val plain = htmlToCleanLyrics(lyricsHtml)
            if (plain.isBlank() || plain.contains("lyrics not available", ignoreCase = true)) continue

            val score = MetalQueryNormalizer.scoreCandidate(
                query = query,
                candidateTitle = songTitle,
                candidateArtist = bandName,
                candidateDurationSec = null,
                isSynced = false
            )
            results.add(
                LyricsCandidate(
                    id = "ma:$songId",
                    source = LyricsSourceType.METAL_ARCHIVES,
                    title = songTitle,
                    artist = bandName,
                    album = albumName,
                    plainLyrics = plain,
                    sourceUrl = lyricsUrl,
                    matchScore = score
                )
            )
        }
        return results
    }

    /**
     * Genius.com headless web search & extraction without requiring an API key.
     */
    private suspend fun scrapeGeniusWeb(query: NormalizedSearchQuery): List<LyricsCandidate> {
        val url = "https://genius.com/api/search/multi".toHttpUrl().newBuilder()
            .addQueryParameter("per_page", "3")
            .addQueryParameter("q", "${query.cleanArtist} ${query.cleanTitle}")
            .build()
            .toString()

        val body = client.getString(url) ?: return emptyList()
        val sections = runCatching {
            json.parseToJsonElement(body).jsonObject["response"]
                ?.jsonObject?.get("sections")?.jsonArray
        }.getOrNull() ?: return emptyList()

        val songHits = sections.firstOrNull {
            it.jsonObject["type"]?.jsonPrimitive?.content == "song"
        }?.jsonObject?.get("hits")?.jsonArray ?: return emptyList()

        val results = mutableListOf<LyricsCandidate>()
        for (hit in songHits.take(2)) {
            val res = hit.jsonObject["result"]?.jsonObject ?: continue
            val pageUrl = res["url"]?.jsonPrimitive?.content ?: continue
            val title = res["title"]?.jsonPrimitive?.content ?: query.cleanTitle
            val artist = res["artist_names"]?.jsonPrimitive?.content ?: query.cleanArtist

            val html = client.getString(pageUrl) ?: continue
            val lyrics = extractGeniusLyrics(html)?.takeIf { it.isNotBlank() } ?: continue

            val score = MetalQueryNormalizer.scoreCandidate(
                query = query,
                candidateTitle = title,
                candidateArtist = artist,
                candidateDurationSec = null,
                isSynced = false
            )
            results.add(
                LyricsCandidate(
                    id = "genius_web:$pageUrl",
                    source = LyricsSourceType.GENIUS_WEB,
                    title = title,
                    artist = artist,
                    plainLyrics = lyrics,
                    sourceUrl = pageUrl,
                    matchScore = score
                )
            )
        }
        return results
    }

    /**
     * DarkLyrics.com — classic metal/black/death/thrash lyrics archive.
     */
    private suspend fun scrapeDarkLyrics(query: NormalizedSearchQuery): List<LyricsCandidate> {
        val q = URLEncoder.encode("${query.asciiArtist} ${query.asciiTitle}", "UTF-8")
        val searchUrl = "http://www.darklyrics.com/search?q=$q"
        val searchHtml = client.getString(searchUrl) ?: return emptyList()

        val doc = Jsoup.parse(searchHtml, searchUrl)
        val candidateLink = doc.select("div.sen h2 a[href*='/lyrics/']").firstOrNull()
            ?: return emptyList()

        val pageHref = candidateLink.absUrl("href")
        val songAnchor = pageHref.substringAfter('#', "")
        val albumPageHtml = client.getString(pageHref.substringBefore('#')) ?: return emptyList()

        val extracted = extractDarkLyricsTrack(albumPageHtml, query.cleanTitle, songAnchor)
            ?.takeIf { it.isNotBlank() } ?: return emptyList()

        val score = MetalQueryNormalizer.scoreCandidate(
            query = query,
            candidateTitle = query.cleanTitle,
            candidateArtist = query.cleanArtist,
            candidateDurationSec = null,
            isSynced = false
        )

        return listOf(
            LyricsCandidate(
                id = "darklyrics:$pageHref",
                source = LyricsSourceType.DARK_LYRICS,
                title = query.cleanTitle,
                artist = query.cleanArtist,
                plainLyrics = extracted,
                sourceUrl = pageHref,
                matchScore = score,
                isMatchVerifiable = isDarkLyricsPageOfArtist(pageHref, query.asciiArtist)
            )
        )
    }

    /**
     * AZLyrics.com — broad coverage for Rock, Hard Rock, Pop, Rap, and mainstream Metal.
     */
    private suspend fun scrapeAzLyrics(query: NormalizedSearchQuery): List<LyricsCandidate> {
        val artistSlug = query.asciiArtist.lowercase().replace(Regex("""[^a-z0-9]"""), "")
            .removePrefix("the")
        val titleSlug = query.asciiTitle.lowercase().replace(Regex("""[^a-z0-9]"""), "")
        if (artistSlug.isEmpty() || titleSlug.isEmpty()) return emptyList()

        val directUrl = "https://www.azlyrics.com/lyrics/$artistSlug/$titleSlug.html"
        val html = client.getString(directUrl) ?: return emptyList()
        val doc = Jsoup.parse(html, directUrl)

        val lyricsDiv = doc.select("div.ringtone ~ div:not([class]):not([id])").firstOrNull()
            ?: return emptyList()
        val text = htmlToCleanLyrics(lyricsDiv.html())
        if (text.length < 40) return emptyList()

        val score = MetalQueryNormalizer.scoreCandidate(
            query = query,
            candidateTitle = query.cleanTitle,
            candidateArtist = query.cleanArtist,
            candidateDurationSec = null,
            isSynced = false
        )
        return listOf(
            LyricsCandidate(
                id = "azlyrics:$directUrl",
                source = LyricsSourceType.AZ_LYRICS,
                title = query.cleanTitle,
                artist = query.cleanArtist,
                plainLyrics = text,
                sourceUrl = directUrl,
                matchScore = score
            )
        )
    }

    /**
     * Generic user-configured site scraper using URL template + CSS selector or DOM heuristic.
     */
    private suspend fun scrapeCustomSite(
        site: ScraperSiteConfig,
        query: NormalizedSearchQuery
    ): List<LyricsCandidate> {
        val url = buildSiteUrl(site.searchUrlTemplate, query)
        val html = client.getString(url) ?: return emptyList()
        val doc = Jsoup.parse(html, url)

        val extracted = if (site.lyricsCssSelector.isNotBlank()) {
            doc.select(site.lyricsCssSelector)
                .joinToString("\n\n") { htmlToCleanLyrics(it.html()) }
                .trim()
        } else {
            extractLyricsHeuristically(doc).orEmpty()
        }

        if (extracted.length < 40) return emptyList()
        val synced = LrcParser.isSynced(extracted)
        val score = MetalQueryNormalizer.scoreCandidate(
            query = query,
            candidateTitle = query.cleanTitle,
            candidateArtist = query.cleanArtist,
            candidateDurationSec = null,
            isSynced = synced
        )

        return listOf(
            LyricsCandidate(
                id = "custom:${site.id}:$url",
                source = LyricsSourceType.CUSTOM_WEB,
                sourceLabel = site.name,
                title = query.cleanTitle,
                artist = query.cleanArtist,
                syncedLyrics = if (synced) extracted else null,
                plainLyrics = if (!synced) extracted else null,
                sourceUrl = url,
                matchScore = score,
                isMatchVerifiable = false
            )
        )
    }

    companion object {
        fun buildSiteUrl(template: String, query: NormalizedSearchQuery): String {
            val encArtist = URLEncoder.encode(query.cleanArtist, "UTF-8")
            val encTitle = URLEncoder.encode(query.cleanTitle, "UTF-8")
            val encQuery = URLEncoder.encode("${query.cleanArtist} ${query.cleanTitle}", "UTF-8")
            return template
                .replace("{artist}", encArtist)
                .replace("{title}", encTitle)
                .replace("{query}", encQuery)
        }

        fun extractGeniusLyrics(html: String): String? {
            val doc = Jsoup.parse(html)
            doc.outputSettings(Document.OutputSettings().prettyPrint(false))
            val containers = doc.select("[data-lyrics-container='true']")
            if (containers.isEmpty()) return null
            // Remove contributor / header widgets inside Genius containers
            containers.select("[data-exclude-from-selection='true'], script, style").remove()
            return containers.joinToString("\n") { htmlToCleanLyrics(it.html()) }.trim()
        }

        /** DarkLyrics URLs look like `/lyrics/<artist>/<album>.html`. */
        fun isDarkLyricsPageOfArtist(pageUrl: String, asciiArtist: String): Boolean {
            fun slug(s: String) = s.lowercase().replace(Regex("""[^a-z0-9]"""), "").removePrefix("the")
            val pageArtist = slug(pageUrl.substringAfter("/lyrics/", "").substringBefore('/'))
            return pageArtist.isNotEmpty() && pageArtist == slug(asciiArtist)
        }

        fun extractDarkLyricsTrack(albumHtml: String, title: String, anchorNumber: String): String? {
            val doc = Jsoup.parse(albumHtml)
            doc.outputSettings(Document.OutputSettings().prettyPrint(false))
            val lyricsContainer = doc.selectFirst("div.lyrics") ?: return null
            val rawHtml = lyricsContainer.html()

            // DarkLyrics separates tracks with <h3><a name="1">1. Track Title</a></h3>
            val sections = rawHtml.split(Regex("""(?i)(?=<h3[^>]*>)"""))
            val targetNormalized = MetalQueryNormalizer.foldDiacritics(title).lowercase()

            val match = sections.firstOrNull { sec ->
                (anchorNumber.isNotBlank() && sec.contains("""name="$anchorNumber"""")) ||
                    MetalQueryNormalizer.foldDiacritics(Jsoup.parse(sec).select("h3").text())
                        .lowercase()
                        .contains(targetNormalized)
            } ?: return null

            val secDoc = Jsoup.parse(match)
            secDoc.outputSettings(Document.OutputSettings().prettyPrint(false))
            secDoc.select("h3, div.thanks, div.note, script").remove()
            return htmlToCleanLyrics(secDoc.body().html()).takeIf { it.length >= 25 }
        }

        fun extractLyricsHeuristically(doc: Document): String? {
            doc.outputSettings(Document.OutputSettings().prettyPrint(false))
            val knownSelectors = listOf(
                "[data-lyrics-container='true']",
                ".lyrics",
                "#lyrics",
                "[class*='lyric']",
                "[id*='lyric']",
                "pre"
            )
            for (sel in knownSelectors) {
                val els = doc.select(sel)
                if (els.isNotEmpty()) {
                    val text = els.joinToString("\n") { htmlToCleanLyrics(it.html()) }.trim()
                    if (text.lines().size >= 4 && text.length >= 60) return text
                }
            }

            // Fallback: pick block element with highest line-break / poetic density
            var best: Element? = null
            var bestScore = 0
            for (el in doc.select("div, article, section, p")) {
                if (el.select("div").size > 3) continue
                val brCount = el.select("br").size
                val textLen = el.text().length
                if (brCount >= 5 && textLen in 80..12000) {
                    val s = brCount * 10 + (textLen / 50)
                    if (s > bestScore) {
                        bestScore = s
                        best = el
                    }
                }
            }
            return best?.let { htmlToCleanLyrics(it.html()) }
        }

        fun htmlToCleanLyrics(fragmentHtml: String): String {
            val withNewlines = fragmentHtml
                .replace(Regex("""\r\n?"""), "\n")
                .replace(Regex("""(?i)\n?<br\s*/?>\n?"""), "\n")
                .replace(Regex("""(?i)</p\s*>"""), "\n\n")
                .replace(Regex("""(?i)</div\s*>"""), "\n")
            val doc = Jsoup.parseBodyFragment(withNewlines)
            doc.outputSettings(Document.OutputSettings().prettyPrint(false))
            val text = doc.body().wholeText()
            return text
                .replace("\r\n", "\n")
                .lines()
                .joinToString("\n") { it.trim() }
                .replace(Regex("""\n{3,}"""), "\n\n")
                .trim()
        }
    }
}

package com.jehutyx.apps.xpidermetal.data.broadcast

import com.jehutyx.apps.xpidermetal.data.db.PodcastEntity
import com.jehutyx.apps.xpidermetal.data.db.PodcastEpisodeEntity
import org.jsoup.Jsoup
import org.jsoup.nodes.Element
import org.jsoup.parser.Parser
import java.io.ByteArrayInputStream
import java.io.IOException
import java.security.MessageDigest
import java.time.DateTimeException
import java.time.OffsetDateTime
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeFormatterBuilder
import java.util.Locale

/** Reads the RSS of a podcast. */
object PodcastFeed {
    private val LANGUAGE = Regex("""<(?:dc:)?language>\s*(?:<!\[CDATA\[)?\s*([a-z]{2})(?![a-z])""", RegexOption.IGNORE_CASE)
    class Content(
        val podcast: PodcastEntity,
        val episodes: List<PodcastEpisodeEntity>,
        val homepage: String?,
        /** In the language of the phone. */
        val language: String?,
        val categories: String?
    )

    private const val MAX_EPISODES = 500
    private const val MAX_TEXT = 4_000
    private val SOUND_ENDINGS = listOf(".mp3", ".m4a", ".aac", ".ogg", ".opus", ".wav", ".flac")

    /** What the feeds write in place of a number, which Java doesn't know. */
    private val ZONES = mapOf(
        "UT" to "+0000", "UTC" to "+0000", "GMT" to "+0000", "Z" to "+0000", "EST" to "-0500", "EDT" to "-0400", "CST" to "-0600",
        "CDT" to "-0500", "MST" to "-0700", "MDT" to "-0600", "PST" to "-0800", "PDT" to "-0700", "CET" to "+0100", "CEST" to "+0200",
        "BST" to "+0100"
    )
    private val DATE = DateTimeFormatterBuilder().parseCaseInsensitive().appendPattern("d MMM yyyy H:mm[:ss] Z").toFormatter(Locale.US)

    /** @throws IOException if it is not the feed of a podcast */
    @Throws(IOException::class)
    fun parse(feedUrl: String, body: ByteArray, nowMs: Long): Content {
        val document = Jsoup.parse(ByteArrayInputStream(body), null, feedUrl, Parser.xmlParser())
        val channel = document.getElementsByTag("channel").first() ?: throw IOException("Not a feed")
        val title = channel.textOf("title") ?: throw IOException("Without a title")
        val episodes = document.getElementsByTag("item").mapNotNull { episodeOf(feedUrl, it) }
            .distinctBy { it.id }.sortedByDescending { it.publishedAtMs }.take(MAX_EPISODES)
        val podcast = PodcastEntity(
            feedUrl = feedUrl,
            title = title,
            author = channel.textOf("itunes:author") ?: channel.textOf("author").orEmpty(),
            coverUrl = channel.coverUrl() ?: channel.child("image")?.textOf("url")?.takeIf(::isWebAddress),
            description = plain(channel.textOf("description") ?: channel.textOf("itunes:summary")),
            addedAtMs = nowMs,
            refreshedAtMs = nowMs
        )
        return Content(
            podcast = podcast,
            episodes = episodes,
            homepage = channel.textOf("link")?.takeIf(::isWebAddress),
            language = channel.textOf("language")?.let { Locale.forLanguageTag(it.replace('_', '-')).displayLanguage.takeIf(String::isNotEmpty) }
                ?.replaceFirstChar(Char::titlecase),
            categories = channel.getElementsByTag("itunes:category").map { it.attr("text").trim() }.filter { it.isNotEmpty() }.distinct()
                .joinToString(", ").ifEmpty { null }
        )
    }

    /** The two letters of its language, from the beginning of a feed. Null if it doesn't say it there. */
    internal fun languageOf(start: ByteArray): String? =
        LANGUAGE.find(String(start).substringBefore("<item"))?.groupValues?.get(1)?.lowercase()

    private fun episodeOf(feedUrl: String, item: Element): PodcastEpisodeEntity? {
        val sound = item.children().find { it.tagName().equals("enclosure", ignoreCase = true) && isSound(it) } ?: return null
        val url = sound.attr("url").trim()
        return PodcastEpisodeEntity(
            id = idOf(feedUrl, item.textOf("guid") ?: url),
            feedUrl = feedUrl,
            title = item.textOf("title") ?: item.textOf("itunes:title") ?: url.substringAfterLast('/').substringBefore('?'),
            description = plain(item.textOf("content:encoded") ?: item.textOf("description") ?: item.textOf("itunes:summary")),
            audioUrl = url,
            coverUrl = item.coverUrl(),
            publishedAtMs = dateOf(item.textOf("pubDate")),
            durationMs = durationOf(item.textOf("itunes:duration"))
        )
    }

    private fun isSound(enclosure: Element): Boolean {
        val url = enclosure.attr("url").trim()
        val type = enclosure.attr("type").lowercase()
        return isWebAddress(url) && (type.startsWith("audio/") || SOUND_ENDINGS.any { url.substringBefore('?').endsWith(it, ignoreCase = true) })
    }

    private fun idOf(feedUrl: String, guid: String): String =
        MessageDigest.getInstance("SHA-256").digest("$feedUrl\n$guid".toByteArray()).take(16).joinToString("") { "%02x".format(it) }

    /** Only its own: an episode inside the channel also has a title. */
    private fun Element.child(name: String): Element? = children().find { it.tagName().equals(name, ignoreCase = true) }

    private fun Element.textOf(name: String): String? = child(name)?.wholeText()?.trim()?.takeIf { it.isNotEmpty() }

    private fun Element.coverUrl(): String? = child("itunes:image")?.attr("href")?.trim()?.takeIf(::isWebAddress)

    /** The descriptions are pages, with their paragraphs. */
    private fun plain(html: String?): String {
        if (html == null) return ""
        val body = Jsoup.parseBodyFragment(html).body()
        body.select("br").forEach { it.after("\\n") }
        body.select("p, li, div").forEach { it.before("\\n") }
        return body.text().replace("\\n", "\n").lines().joinToString("\n") { it.trim() }.replace(Regex("\n{3,}"), "\n\n").trim().take(MAX_TEXT)
    }

    /** As in "Tue, 29 Dec 2026 10:00:00 EST". 0 if it can't be read. */
    internal fun dateOf(text: String?): Long {
        val clean = text?.trim()?.replace(Regex("""\s+"""), " ").orEmpty()
        if (clean.isEmpty()) return 0L
        // The name of the day is often wrong, and it adds nothing
        val withoutDay = clean.substringAfter(',').trim()
        val zone = withoutDay.substringAfterLast(' ')
        val numbered = ZONES[zone.uppercase()]?.let { withoutDay.removeSuffix(zone) + it } ?: withoutDay.replace(Regex("""([+-]\d\d):(\d\d)$"""), "$1$2")
        return try {
            ZonedDateTime.parse(numbered, DATE).toInstant().toEpochMilli()
        } catch (_: DateTimeException) {
            try {
                OffsetDateTime.parse(clean).toInstant().toEpochMilli()
            } catch (_: DateTimeException) {
                0L
            }
        }
    }

    /** As in "1:02:03", "62:03" or "3723". 0 if it can't be read. */
    internal fun durationOf(text: String?): Long {
        val parts = text?.trim().orEmpty().split(':').map { it.substringBefore('.').toLongOrNull() ?: return 0L }
        if (parts.size > 3 || parts.any { it < 0 }) return 0L
        return parts.fold(0L) { total, part -> total * 60 + part } * 1000L
    }
}

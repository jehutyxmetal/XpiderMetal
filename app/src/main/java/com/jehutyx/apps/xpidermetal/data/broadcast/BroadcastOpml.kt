package com.jehutyx.apps.xpidermetal.data.broadcast

import com.jehutyx.apps.xpidermetal.data.db.PodcastEntity
import com.jehutyx.apps.xpidermetal.data.db.RadioStationEntity
import org.jsoup.Jsoup
import org.jsoup.nodes.Element
import org.jsoup.parser.Parser
import java.io.ByteArrayInputStream
import java.io.IOException
import java.util.UUID

/**
 * The stations and podcasts of the user in a file. OPML is what the podcast apps give to each other; the stations
 * go in it as sounds, with more attributes that the other apps pass over.
 */
object BroadcastOpml {
    class Content(val stations: List<RadioStationEntity>, val podcasts: List<PodcastEntity>)

    fun write(content: Content): String = buildString {
        append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n<opml version=\"2.0\">\n<head><title>XpiderMetal</title></head>\n<body>\n")
        append("<outline text=\"Podcasts\">\n")
        content.podcasts.forEach { podcast ->
            outline(
                "type" to "rss", "text" to podcast.title, "title" to podcast.title, "xmlUrl" to podcast.feedUrl,
                "author" to podcast.author, "imageUrl" to podcast.coverUrl
            )
        }
        append("</outline>\n<outline text=\"Radio\">\n")
        content.stations.forEach { station ->
            outline(
                "type" to "audio", "text" to station.name, "URL" to station.streamUrl, "imageUrl" to station.coverUrl,
                "stationId" to station.id, "tags" to station.tags, "country" to station.country, "countryCode" to station.countryCode,
                "codec" to station.codec, "bitrate" to station.bitrateKbps.takeIf { it > 0 }?.toString(),
                "isHls" to station.isHls.yes(), "isOwn" to station.isOwn.yes(), "isFavorite" to station.isFavorite.yes()
            )
        }
        append("</outline>\n</body>\n</opml>\n")
    }

    /** @throws IOException if it is not an OPML */
    @Throws(IOException::class)
    fun read(body: ByteArray): Content {
        val document = Jsoup.parse(ByteArrayInputStream(body), null, "", Parser.xmlParser())
        if (document.getElementsByTag("opml").isEmpty()) throw IOException("Not an OPML")
        // They may be inside folders
        val outlines = document.getElementsByTag("outline")
        return Content(
            stations = outlines.mapNotNull(::stationOf).distinctBy { it.id },
            podcasts = outlines.mapNotNull(::podcastOf).distinctBy { it.feedUrl }
        )
    }

    private fun podcastOf(outline: Element): PodcastEntity? {
        val feedUrl = outline.value("xmlUrl")?.takeIf(::isWebAddress) ?: return null
        return PodcastEntity(
            feedUrl = feedUrl,
            title = outline.name() ?: hostOf(feedUrl),
            author = outline.value("author").orEmpty(),
            coverUrl = outline.value("imageUrl")?.takeIf(::isWebAddress)
        )
    }

    private fun stationOf(outline: Element): RadioStationEntity? {
        if (!outline.value("type").equals("audio", ignoreCase = true)) return null
        val url = outline.value("URL")?.takeIf(::isWebAddress) ?: return null
        val id = outline.value("stationId")
        // One of another app is not in the directory, as far as it is known
        val isOwn = id == null || outline.value("isOwn") != null
        return RadioStationEntity(
            // The same one the next time that the file is read
            id = id ?: (BroadcastRepository.OWN + UUID.nameUUIDFromBytes(url.toByteArray())),
            name = outline.name() ?: hostOf(url),
            streamUrl = url,
            coverUrl = outline.value("imageUrl")?.takeIf(::isWebAddress),
            tags = outline.value("tags").orEmpty(),
            country = outline.value("country").orEmpty(),
            countryCode = outline.value("countryCode").orEmpty(),
            codec = outline.value("codec").orEmpty(),
            bitrateKbps = outline.value("bitrate")?.toIntOrNull() ?: 0,
            isHls = outline.value("isHls") != null || url.substringBefore('?').endsWith(".m3u8", ignoreCase = true),
            isOwn = isOwn,
            // Otherwise it would not be seen anywhere
            isFavorite = !isOwn || outline.value("isFavorite") != null
        )
    }

    private fun Element.name(): String? = value("title") ?: value("text")

    /** Each app writes the capital letters in its own way. */
    private fun Element.value(name: String): String? = attributes().getIgnoreCase(name).trim().ifEmpty { null }

    private fun hostOf(url: String) = url.substringAfter("://").substringBefore('/')

    private fun Boolean.yes(): String? = if (this) "true" else null

    private fun StringBuilder.outline(vararg values: Pair<String, String?>) {
        append("<outline")
        values.forEach { (name, value) -> if (!value.isNullOrEmpty()) append(" $name=\"${escaped(value)}\"") }
        append("/>\n")
    }

    private fun escaped(text: String): String = buildString {
        text.forEach { char ->
            when {
                char == '&' -> append("&amp;")
                char == '<' -> append("&lt;")
                char == '>' -> append("&gt;")
                char == '"' -> append("&quot;")
                // XML doesn't allow the rest of them
                char < ' ' -> append(' ')
                else -> append(char)
            }
        }
    }
}

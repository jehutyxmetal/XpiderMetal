package com.jehutyx.apps.xpidermetal.data.youtube

import com.jehutyx.apps.xpidermetal.core.util.MetalQueryNormalizer
import com.jehutyx.apps.xpidermetal.data.band.lenientJson
import com.jehutyx.apps.xpidermetal.data.band.textOrNull
import com.jehutyx.apps.xpidermetal.data.tasks.TaskIds
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonObject

data class YouTubeVideo(
    val id: String,
    val title: String,
    val channel: String,
    /** Null for a live one. */
    val durationSec: Long?,
    val views: Long?
) {
    val watchUrl: String get() = "https://www.youtube.com/watch?v=$id"
    val thumbnailUrl: String get() = "https://i.ytimg.com/vi/$id/hqdefault.jpg"

    /** The artist and the title of the song, which YouTube writes together: "Artist - Title (Official Video)". */
    fun song(): Pair<String, String> {
        val clean = MetalQueryNormalizer.cleanTrackTitle(PROMOTION.replace(title, " "))
        val parts = clean.split(SEPARATOR, limit = 2).map { it.trim() }
        return if (parts.size == 2 && parts.all { it.isNotEmpty() }) {
            parts[0] to parts[1]
        } else {
            channel.removeSuffix(" - Topic").trim() to clean
        }
    }

    companion object {
        private val ID = Regex("""[\w-]{11}""")
        private val SEPARATOR = Regex("""\s+[-–—|]\s+""")
        private val PROMOTION = Regex(
            """[(\[][^)\]]*\b(official|oficial|lyrics?|letra|video|audio|visuali[sz]er|premiere|hd|hq|4k)\b[^)\]]*[)\]]""",
            RegexOption.IGNORE_CASE
        )

        private val PAGE = Regex(
            """(?<![\w-])(?:youtube(?:-nocookie)?\.com/(?:watch\?(?:[^\s#]*&)?v=|(?:shorts|embed|live|v)/)|youtu\.be/)([\w-]{11})(?![\w-])""",
            RegexOption.IGNORE_CASE
        )

        /** Null if [url] is not the page of a video, in any of the forms that YouTube shares. */
        fun idOf(url: String): String? = PAGE.find(url)?.groupValues?.get(1)

        /** What yt-dlp answers about one video. */
        internal fun parseOne(body: String): YouTubeVideo? = of(lenientJson.parseToJsonElement(body).jsonObject)

        /** What yt-dlp answers to a search. Channels and playlists are left out. */
        internal fun parseSearch(body: String): List<YouTubeVideo> =
            (lenientJson.parseToJsonElement(body).jsonObject["entries"] as? JsonArray).orEmpty()
                .mapNotNull { (it as? JsonObject)?.let(::of) }.distinctBy { it.id }

        private fun of(entry: JsonObject): YouTubeVideo? {
            return YouTubeVideo(
                id = entry.textOrNull("id")?.takeIf(ID::matches) ?: return null,
                title = entry.textOrNull("title") ?: return null,
                channel = entry.textOrNull("channel") ?: entry.textOrNull("uploader").orEmpty(),
                durationSec = (entry["duration"] as? JsonPrimitive)?.doubleOrNull?.toLong(),
                views = (entry["view_count"] as? JsonPrimitive)?.doubleOrNull?.toLong()
            )
        }
    }
}

enum class YouTubeKind(val extension: String, val mimeType: String) {
    AUDIO("m4a", "audio/mp4"),
    VIDEO("mp4", "video/mp4")
}

enum class YouTubeOutcome { WAITING, DOWNLOADING, SAVED, ALREADY_THERE, ERROR }

data class YouTubeDownload(
    val video: YouTubeVideo,
    val kind: YouTubeKind,
    val quality: YouTubeQuality = YouTubeQuality(),
    val outcome: YouTubeOutcome = YouTubeOutcome.WAITING,
    /** From 0 to 1. */
    val progress: Float = 0f,
    val error: String = "",
    val id: Long = TaskIds.next()
) {
    val isPending: Boolean get() = outcome == YouTubeOutcome.WAITING || outcome == YouTubeOutcome.DOWNLOADING

    fun isOf(other: YouTubeDownload) = video.id == other.video.id && kind == other.kind
}

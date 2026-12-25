package com.jehutyx.apps.xpidermetal.core.util

import com.jehutyx.apps.xpidermetal.core.model.AudioFormat
import java.net.URI

/**
 * How songs and covers of the server are named inside the app. The real address changes between home
 * and away, so it is only put in place of [HOST] when the request is made. No request can leave the
 * phone by accident: `.invalid` never resolves.
 */
object JellyfinMedia {
    const val HOST = "jellyfin.invalid"
    private const val BASE = "https://$HOST/"

    /** Where the app saves the songs that it downloads from the server. */
    const val DOWNLOAD_FOLDER = "Music/Jellyfin"

    fun isDownload(folderPath: String): Boolean = "${folderPath.trim('/')}/".startsWith("$DOWNLOAD_FOLDER/", ignoreCase = true)

    /** Containers that Android plays as they are; any other is converted by the server. */
    private val PLAYABLE = setOf("mp3", "flac", "ogg", "oga", "opus", "m4a", "mp4", "m4b", "aac", "wav", "webm", "webma", "mka")

    data class Song(val itemId: String, val container: String, val bitrateKbps: Int) {
        val isPlayable: Boolean get() = container.split(',').any { it in PLAYABLE }
    }

    fun isRemote(uri: String?): Boolean = uri?.startsWith(BASE) == true

    /** Always the same negative number for an item: the ids of the songs on the phone are positive. */
    fun trackId(itemId: String): Long =
        itemId.replace("-", "").take(16).toULong(16).toLong() or Long.MIN_VALUE

    /** What is after the # stays in the phone; it helps to choose how to play the song. */
    fun songUri(itemId: String, container: String?, bitrateKbps: Int): String =
        "${BASE}Audio/$itemId/stream?static=true&mediaSourceId=$itemId#${container.orEmpty().lowercase()};$bitrateKbps"

    fun parseSong(uri: String): Song? {
        if (!isRemote(uri)) return null
        val parsed = runCatching { URI(uri) }.getOrNull() ?: return null
        val path = parsed.path.trim('/').split('/')
        if (path.size != 3 || path[0] != "Audio") return null
        val hints = parsed.fragment.orEmpty().split(';')
        return Song(path[1], hints.first(), hints.getOrNull(1)?.toIntOrNull() ?: 0)
    }

    /** Converted by the server while it plays, in pieces so that seeking works. */
    fun convertedUri(itemId: String, maxKbps: Int, playSessionId: String): String =
        "${BASE}Audio/$itemId/main.m3u8?mediaSourceId=$itemId&playSessionId=$playSessionId" +
            "&audioCodec=aac&segmentContainer=ts&audioBitRate=${maxKbps * 1000}&maxAudioChannels=2"

    fun imageUri(itemId: String, tag: String): String =
        "${BASE}Items/$itemId/Images/Primary?maxWidth=800&quality=90&tag=$tag"

    fun formatOf(container: String?): AudioFormat = when (container.orEmpty().lowercase().substringBefore(',')) {
        "mp3" -> AudioFormat.MP3
        "flac" -> AudioFormat.FLAC
        "m4a", "mp4", "m4b", "mov", "aac" -> AudioFormat.M4A
        "ogg", "oga" -> AudioFormat.OGG
        "opus" -> AudioFormat.OPUS
        else -> AudioFormat.UNKNOWN
    }
}

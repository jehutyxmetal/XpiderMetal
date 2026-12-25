package com.jehutyx.apps.xpidermetal.data.lyrics

import com.jehutyx.apps.xpidermetal.core.model.LyricsCandidate
import com.jehutyx.apps.xpidermetal.core.model.LyricsSettings
import com.jehutyx.apps.xpidermetal.core.model.LyricsSourceType
import com.jehutyx.apps.xpidermetal.core.util.LrcParser
import com.jehutyx.apps.xpidermetal.core.util.MetalQueryNormalizer
import com.jehutyx.apps.xpidermetal.core.util.NormalizedSearchQuery
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import java.util.Base64
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class NetEaseProvider @Inject constructor(
    private val client: OkHttpClient
) : LyricsProvider {

    override val name: String = "NetEase"
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    override suspend fun search(
        query: NormalizedSearchQuery,
        settings: LyricsSettings
    ): List<LyricsCandidate> {
        val searchUrl = "https://music.163.com/api/search/get/web".toHttpUrl().newBuilder()
            .addQueryParameter("s", "${query.asciiArtist} ${query.asciiTitle}")
            .addQueryParameter("type", "1")
            .addQueryParameter("offset", "0")
            .addQueryParameter("limit", "5")
            .build()
            .toString()

        val searchBody = client.getString(
            searchUrl,
            mapOf("Referer" to "https://music.163.com/")
        ) ?: return emptyList()

        val songs = runCatching {
            json.parseToJsonElement(searchBody).jsonObject["result"]
                ?.jsonObject?.get("songs")?.jsonArray
        }.getOrNull() ?: return emptyList()

        val candidates = mutableListOf<LyricsCandidate>()
        for (songEl in songs.take(3)) {
            val song = songEl.jsonObject
            val id = song["id"]?.jsonPrimitive?.longOrNull ?: continue
            val title = song["name"]?.jsonPrimitive?.content.orEmpty()
            val durationSec = song["duration"]?.jsonPrimitive?.longOrNull?.div(1000L)?.toInt()
            val artist = song["artists"]?.jsonArray?.firstOrNull()
                ?.jsonObject?.get("name")?.jsonPrimitive?.content.orEmpty()
            val album = song["album"]?.jsonObject?.get("name")?.jsonPrimitive?.content.orEmpty()

            val lyricUrl = "https://music.163.com/api/song/lyric?id=$id&lv=1&kv=1&tv=-1"
            val lyricBody = client.getString(
                lyricUrl,
                mapOf("Referer" to "https://music.163.com/")
            ) ?: continue

            val rawLrc = runCatching {
                json.parseToJsonElement(lyricBody).jsonObject["lrc"]
                    ?.jsonObject?.get("lyric")?.jsonPrimitive?.content?.trim()
            }.getOrNull()?.takeIf { it.isNotBlank() } ?: continue

            val synced = LrcParser.isSynced(rawLrc)
            val score = MetalQueryNormalizer.scoreCandidate(
                query = query,
                candidateTitle = title,
                candidateArtist = artist,
                candidateDurationSec = durationSec,
                isSynced = synced
            )

            candidates.add(
                LyricsCandidate(
                    id = "netease:$id",
                    source = LyricsSourceType.NETEASE,
                    title = title,
                    artist = artist,
                    album = album,
                    durationSec = durationSec,
                    syncedLyrics = if (synced) rawLrc else null,
                    plainLyrics = if (!synced) rawLrc else null,
                    sourceUrl = "https://music.163.com/#/song?id=$id",
                    matchScore = score
                )
            )
        }
        return candidates.sortedByDescending { it.matchScore }
    }
}

@Singleton
class KugouProvider @Inject constructor(
    private val client: OkHttpClient
) : LyricsProvider {

    override val name: String = "Kugou"
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    override suspend fun search(
        query: NormalizedSearchQuery,
        settings: LyricsSettings
    ): List<LyricsCandidate> {
        val searchUrl = "https://krcs.kugou.com/search".toHttpUrl().newBuilder()
            .addQueryParameter("ver", "1")
            .addQueryParameter("man", "yes")
            .addQueryParameter("client", "mobi")
            .addQueryParameter("keyword", "${query.asciiArtist} - ${query.asciiTitle}")
            .apply {
                if (query.durationSec > 0) {
                    addQueryParameter("duration", (query.durationSec * 1000).toString())
                }
            }
            .build()
            .toString()

        val searchBody = client.getString(searchUrl) ?: return emptyList()
        val list = runCatching {
            json.parseToJsonElement(searchBody).jsonObject["candidates"]?.jsonArray
        }.getOrNull() ?: return emptyList()

        val results = mutableListOf<LyricsCandidate>()
        for (itemEl in list.take(2)) {
            val item = itemEl.jsonObject
            val id = item["id"]?.jsonPrimitive?.content ?: continue
            val accessKey = item["accesskey"]?.jsonPrimitive?.content ?: continue
            val songName = item["song"]?.jsonPrimitive?.content ?: query.cleanTitle
            val singer = item["singer"]?.jsonPrimitive?.content ?: query.cleanArtist
            val durSec = item["duration"]?.jsonPrimitive?.intOrNull?.div(1000)

            val downloadUrl = "https://lyrics.kugou.com/download".toHttpUrl().newBuilder()
                .addQueryParameter("ver", "1")
                .addQueryParameter("client", "pc")
                .addQueryParameter("id", id)
                .addQueryParameter("accesskey", accessKey)
                .addQueryParameter("fmt", "lrc")
                .addQueryParameter("charset", "utf8")
                .build()
                .toString()

            val dlBody = client.getString(downloadUrl) ?: continue
            val encoded = runCatching {
                json.parseToJsonElement(dlBody).jsonObject["content"]?.jsonPrimitive?.content
            }.getOrNull() ?: continue

            val decoded = runCatching {
                String(Base64.getDecoder().decode(encoded), Charsets.UTF_8).trim()
            }.getOrNull()?.takeIf { it.isNotBlank() } ?: continue

            val synced = LrcParser.isSynced(decoded)
            val score = MetalQueryNormalizer.scoreCandidate(
                query = query,
                candidateTitle = songName,
                candidateArtist = singer,
                candidateDurationSec = durSec,
                isSynced = synced
            )

            results.add(
                LyricsCandidate(
                    id = "kugou:$id",
                    source = LyricsSourceType.KUGOU,
                    title = songName,
                    artist = singer,
                    durationSec = durSec,
                    syncedLyrics = if (synced) decoded else null,
                    plainLyrics = if (!synced) decoded else null,
                    sourceUrl = "https://kugou.com",
                    matchScore = score
                )
            )
        }
        return results.sortedByDescending { it.matchScore }
    }
}

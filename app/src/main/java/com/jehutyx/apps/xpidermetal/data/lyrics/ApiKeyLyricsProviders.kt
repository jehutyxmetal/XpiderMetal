package com.jehutyx.apps.xpidermetal.data.lyrics

import com.jehutyx.apps.xpidermetal.core.model.LyricsCandidate
import com.jehutyx.apps.xpidermetal.core.model.LyricsSettings
import com.jehutyx.apps.xpidermetal.core.model.LyricsSourceType
import com.jehutyx.apps.xpidermetal.core.util.LrcParser
import com.jehutyx.apps.xpidermetal.core.util.MetalQueryNormalizer
import com.jehutyx.apps.xpidermetal.core.util.NormalizedSearchQuery
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Musixmatch provider using the user's own API key (Settings).
 */
@Singleton
class MusixmatchProvider @Inject constructor(
    private val client: OkHttpClient
) : LyricsProvider {

    override val name: String = "Musixmatch"
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    override suspend fun search(
        query: NormalizedSearchQuery,
        settings: LyricsSettings
    ): List<LyricsCandidate> {
        val apiKey = settings.musixmatchApiKey.trim()
        if (apiKey.isEmpty()) return emptyList()

        // Try synced subtitle matcher first
        val subUrl = "https://api.musixmatch.com/ws/1.1/matcher.subtitle.get".toHttpUrl().newBuilder()
            .addQueryParameter("apikey", apiKey)
            .addQueryParameter("q_track", query.cleanTitle)
            .addQueryParameter("q_artist", query.cleanArtist)
            .addQueryParameter("subtitle_format", "lrc")
            .build()
            .toString()

        client.getString(subUrl)?.let { body ->
            val subText = runCatching {
                json.parseToJsonElement(body).jsonObject["message"]
                    ?.jsonObject?.get("body")
                    ?.jsonObject?.get("subtitle")
                    ?.jsonObject?.get("subtitle_body")?.jsonPrimitive?.content?.trim()
            }.getOrNull()

            if (!subText.isNullOrBlank()) {
                val synced = LrcParser.isSynced(subText)
                val score = MetalQueryNormalizer.scoreCandidate(
                    query = query,
                    candidateTitle = query.cleanTitle,
                    candidateArtist = query.cleanArtist,
                    candidateDurationSec = query.durationSec.takeIf { it > 0 },
                    isSynced = synced
                )
                return listOf(
                    LyricsCandidate(
                        id = "mxm:sub:${query.cleanArtist}:${query.cleanTitle}",
                        source = LyricsSourceType.MUSIXMATCH,
                        title = query.cleanTitle,
                        artist = query.cleanArtist,
                        syncedLyrics = if (synced) subText else null,
                        plainLyrics = if (!synced) subText else null,
                        sourceUrl = "https://www.musixmatch.com",
                        matchScore = score
                    )
                )
            }
        }

        // Fallback to plain lyrics matcher
        val lyricsUrl = "https://api.musixmatch.com/ws/1.1/matcher.lyrics.get".toHttpUrl().newBuilder()
            .addQueryParameter("apikey", apiKey)
            .addQueryParameter("q_track", query.cleanTitle)
            .addQueryParameter("q_artist", query.cleanArtist)
            .build()
            .toString()

        val lyrBody = client.getString(lyricsUrl) ?: return emptyList()
        val lyrText = runCatching {
            json.parseToJsonElement(lyrBody).jsonObject["message"]
                ?.jsonObject?.get("body")
                ?.jsonObject?.get("lyrics")
                ?.jsonObject?.get("lyrics_body")?.jsonPrimitive?.content?.trim()
        }.getOrNull()?.takeIf { it.isNotBlank() } ?: return emptyList()

        val score = MetalQueryNormalizer.scoreCandidate(
            query = query,
            candidateTitle = query.cleanTitle,
            candidateArtist = query.cleanArtist,
            candidateDurationSec = query.durationSec.takeIf { it > 0 },
            isSynced = false
        )

        return listOf(
            LyricsCandidate(
                id = "mxm:plain:${query.cleanArtist}:${query.cleanTitle}",
                source = LyricsSourceType.MUSIXMATCH,
                title = query.cleanTitle,
                artist = query.cleanArtist,
                plainLyrics = lyrText,
                sourceUrl = "https://www.musixmatch.com",
                matchScore = score
            )
        )
    }
}

/**
 * Genius API provider using the user's own Genius Access Token (Settings),
 * resolving exact song page URLs and extracting clean lyrics via Jsoup.
 */
@Singleton
class GeniusApiProvider @Inject constructor(
    private val client: OkHttpClient
) : LyricsProvider {

    override val name: String = "Genius API"
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    override suspend fun search(
        query: NormalizedSearchQuery,
        settings: LyricsSettings
    ): List<LyricsCandidate> {
        val token = settings.geniusAccessToken.trim()
        if (token.isEmpty()) return emptyList()

        val searchUrl = "https://api.genius.com/search".toHttpUrl().newBuilder()
            .addQueryParameter("q", "${query.cleanArtist} ${query.cleanTitle}")
            .build()
            .toString()

        val body = client.getString(
            searchUrl,
            mapOf("Authorization" to "Bearer $token")
        ) ?: return emptyList()

        val hits = runCatching {
            json.parseToJsonElement(body).jsonObject["response"]
                ?.jsonObject?.get("hits")?.jsonArray
        }.getOrNull() ?: return emptyList()

        val results = mutableListOf<LyricsCandidate>()
        for (hit in hits.take(2)) {
            val song = hit.jsonObject["result"]?.jsonObject ?: continue
            val url = song["url"]?.jsonPrimitive?.content ?: continue
            val title = song["title"]?.jsonPrimitive?.content ?: query.cleanTitle
            val artist = song["primary_artist"]?.jsonObject?.get("name")?.jsonPrimitive?.content
                ?: query.cleanArtist

            val pageHtml = client.getString(url) ?: continue
            val extracted = HeadlessWebScraperProvider.extractGeniusLyrics(pageHtml)
                ?.takeIf { it.isNotBlank() } ?: continue

            val score = MetalQueryNormalizer.scoreCandidate(
                query = query,
                candidateTitle = title,
                candidateArtist = artist,
                candidateDurationSec = null,
                isSynced = false
            )
            results.add(
                LyricsCandidate(
                    id = "genius_api:$url",
                    source = LyricsSourceType.GENIUS_API,
                    title = title,
                    artist = artist,
                    plainLyrics = extracted,
                    sourceUrl = url,
                    matchScore = score
                )
            )
        }
        return results
    }
}

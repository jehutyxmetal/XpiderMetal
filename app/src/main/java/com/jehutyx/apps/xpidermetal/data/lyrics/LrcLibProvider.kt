package com.jehutyx.apps.xpidermetal.data.lyrics

import com.jehutyx.apps.xpidermetal.core.model.LyricsCandidate
import com.jehutyx.apps.xpidermetal.core.model.LyricsSettings
import com.jehutyx.apps.xpidermetal.core.model.LyricsSourceType
import com.jehutyx.apps.xpidermetal.core.util.MetalQueryNormalizer
import com.jehutyx.apps.xpidermetal.core.util.NormalizedSearchQuery
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class LrcLibProvider @Inject constructor(
    private val client: OkHttpClient
) : LyricsProvider {

    override val name: String = "LRCLIB"
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    @Serializable
    private data class LrcLibRecord(
        val id: Long = 0L,
        val trackName: String = "",
        val artistName: String = "",
        val albumName: String = "",
        val duration: Double? = null,
        val instrumental: Boolean = false,
        val plainLyrics: String? = null,
        val syncedLyrics: String? = null
    )

    override suspend fun search(
        query: NormalizedSearchQuery,
        settings: LyricsSettings
    ): List<LyricsCandidate> {
        val results = LinkedHashMap<String, LyricsCandidate>()

        // 1. Try exact match /api/get first (fastest and respects duration)
        val exactUrl = "https://lrclib.net/api/get".toHttpUrl().newBuilder()
            .addQueryParameter("artist_name", query.cleanArtist)
            .addQueryParameter("track_name", query.cleanTitle)
            .apply {
                if (query.cleanAlbum.isNotBlank()) addQueryParameter("album_name", query.cleanAlbum)
                if (query.durationSec > 0) addQueryParameter("duration", query.durationSec.toString())
            }
            .build()
            .toString()

        client.getString(exactUrl, mapOf("User-Agent" to HttpHeaders.APP_USER_AGENT))?.let { body ->
            runCatching { json.decodeFromString<LrcLibRecord>(body) }.getOrNull()?.let { rec ->
                rec.toCandidate(query)?.let { results[it.id] = it }
            }
        }

        // 2. Try /api/search with cleaned title + artist
        fetchSearch(
            query = query,
            artist = query.cleanArtist,
            track = query.cleanTitle,
            into = results
        )

        // 3. If diacritics differed (e.g. Motörhead -> Motorhead) and results are sparse, retry ASCII
        if (results.isEmpty() &&
            (query.asciiArtist != query.cleanArtist || query.asciiTitle != query.cleanTitle)
        ) {
            fetchSearch(
                query = query,
                artist = query.asciiArtist,
                track = query.asciiTitle,
                into = results
            )
        }

        return results.values.sortedByDescending { it.matchScore }
    }

    private suspend fun fetchSearch(
        query: NormalizedSearchQuery,
        artist: String,
        track: String,
        into: MutableMap<String, LyricsCandidate>
    ) {
        val searchUrl = "https://lrclib.net/api/search".toHttpUrl().newBuilder()
            .addQueryParameter("track_name", track)
            .addQueryParameter("artist_name", artist)
            .build()
            .toString()

        val body = client.getString(searchUrl, mapOf("User-Agent" to HttpHeaders.APP_USER_AGENT))
            ?: return

        val records = runCatching { json.decodeFromString<List<LrcLibRecord>>(body) }
            .getOrDefault(emptyList())

        for (rec in records) {
            rec.toCandidate(query)?.let { cand ->
                into.putIfAbsent(cand.id, cand)
            }
        }
    }

    private fun LrcLibRecord.toCandidate(query: NormalizedSearchQuery): LyricsCandidate? {
        if (instrumental) return null
        val synced = syncedLyrics?.trim()?.takeIf { it.isNotBlank() }
        val plain = plainLyrics?.trim()?.takeIf { it.isNotBlank() }
        if (synced == null && plain == null) return null

        val durSec = duration?.toInt()
        val score = MetalQueryNormalizer.scoreCandidate(
            query = query,
            candidateTitle = trackName,
            candidateArtist = artistName,
            candidateDurationSec = durSec,
            isSynced = synced != null
        )

        return LyricsCandidate(
            id = "lrclib:$id",
            source = LyricsSourceType.LRCLIB,
            title = trackName,
            artist = artistName,
            album = albumName,
            durationSec = durSec,
            syncedLyrics = synced,
            plainLyrics = plain,
            sourceUrl = "https://lrclib.net",
            matchScore = score
        )
    }
}

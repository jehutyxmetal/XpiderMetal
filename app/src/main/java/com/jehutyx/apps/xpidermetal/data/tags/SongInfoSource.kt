package com.jehutyx.apps.xpidermetal.data.tags

import com.jehutyx.apps.xpidermetal.core.util.MetalQueryNormalizer
import com.jehutyx.apps.xpidermetal.core.util.SongClue
import com.jehutyx.apps.xpidermetal.core.util.SongMatch
import com.jehutyx.apps.xpidermetal.data.band.lenientJson
import com.jehutyx.apps.xpidermetal.data.band.textOrNull
import com.jehutyx.apps.xpidermetal.data.lyrics.HttpHeaders
import com.jehutyx.apps.xpidermetal.data.lyrics.getString
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import javax.inject.Inject
import javax.inject.Singleton

/** What Deezer and iTunes know about a song. None of them needs a key. */
@Singleton
class SongInfoSource @Inject constructor(private val client: OkHttpClient) {

    /** @property match null if no song is like this one */
    data class Answer(val match: SongMatch?, val certainty: SongMatch.Certainty, val hasFailed: Boolean)

    suspend fun find(clue: SongClue): Answer {
        var hasAnswered = false
        var best: Pair<SongMatch, SongMatch.Certainty>? = null
        // iTunes only allows a few questions a minute, so it is asked last
        for (ask in listOf(::deezer, ::iTunes)) {
            for (artist in clue.artists.take(MAX_ARTISTS).ifEmpty { listOf("") }) {
                val words = "${MetalQueryNormalizer.cleanArtistName(artist)} ${MetalQueryNormalizer.cleanTrackTitle(clue.title)}".trim()
                val matches = ask(words) ?: continue
                hasAnswered = true
                val found = SongMatch.best(matches, clue) ?: continue
                if (best == null || found.second > best.second || !best.first.isOfAlbum(clue) && found.second == best.second && found.first.isOfAlbum(clue)) {
                    best = found
                }
                if (best.second == SongMatch.Certainty.SURE && best.first.isOfAlbum(clue)) return answer(best, clue)
            }
        }
        return best?.let { answer(it, clue) } ?: Answer(null, SongMatch.Certainty.NONE, hasFailed = !hasAnswered)
    }

    /** The songs with that name, for the user to choose. Null if nobody answered. */
    suspend fun search(artist: String, title: String, durationSec: Int): List<SongMatch>? = coroutineScope {
        val words = "${MetalQueryNormalizer.cleanArtistName(artist)} ${MetalQueryNormalizer.cleanTrackTitle(title)}".trim()
        val answers = listOf(async { deezer(words) }, async { iTunes(words) }).awaitAll()
        if (answers.all { it == null }) null
        else SongMatch.ranked(answers.filterNotNull().flatten(), artist, title, durationSec).take(MAX_RESULTS)
    }

    /** One of those of [search], with all that is known of it. */
    suspend fun details(match: SongMatch): SongMatch {
        val clue = SongClue(match.title, listOf(match.artist), match.album, match.durationSec, isArtistKnown = true)
        return answer(match to SongMatch.Certainty.SURE, clue).match ?: match
    }

    private suspend fun answer(found: Pair<SongMatch, SongMatch.Certainty>, clue: SongClue): Answer {
        val match = complete(found.first)
        return Answer((if (match.isRemaster) match.copy(year = firstYear(match, clue)) else match).withoutRemaster(), found.second, hasFailed = false)
    }

    /** iTunes usually tells when the music came out for the first time. Blank if it doesn't: the year of a remaster misleads. */
    private suspend fun firstYear(match: SongMatch, clue: SongClue): String {
        val sameSong = clue.copy(artists = listOf(match.artist), isArtistKnown = true)
        val years = iTunes("${match.artist} ${MetalQueryNormalizer.cleanTrackTitle(match.title)}").orEmpty()
            .filter { it.certainty(sameSong) == SongMatch.Certainty.SURE && MetalQueryNormalizer.isSameAlbum(it.album, match.album) }
            .mapNotNull { it.year.toIntOrNull() }
        return years.minOrNull()?.takeIf { it.toString() != match.year || match.songId.isEmpty() }?.toString().orEmpty()
    }

    private suspend fun deezer(words: String): List<SongMatch>? =
        get("https://api.deezer.com/search/track".toHttpUrl().newBuilder().addQueryParameter("q", words).addQueryParameter("limit", "25"), ::parseDeezer)

    private suspend fun iTunes(words: String): List<SongMatch>? =
        get(
            "https://itunes.apple.com/search".toHttpUrl().newBuilder().addQueryParameter("term", words)
                .addQueryParameter("entity", "song").addQueryParameter("limit", "25"),
            ::parseITunes
        )

    /** The search of Deezer doesn't tell the year, the number nor the genre. */
    private suspend fun complete(match: SongMatch): SongMatch {
        if (match.songId.isEmpty()) return match
        val song = get("https://api.deezer.com/track/${match.songId}".toHttpUrl().newBuilder()) { lenientJson.parseToJsonElement(it).jsonObject }
        val album = get("https://api.deezer.com/album/${match.albumId}".toHttpUrl().newBuilder()) { it }
        return match.copy(
            year = song?.textOrNull("release_date")?.take(4)?.takeIf { it != "0000" }.orEmpty(),
            track = song?.textOrNull("track_position").orEmpty(),
            genre = album?.let { runCatching { parseGenre(it) }.getOrNull() }.orEmpty(),
            disc = song?.textOrNull("disk_number").orEmpty(),
            // It says 0 when it doesn't know
            bpm = song?.textOrNull("bpm")?.toFloatOrNull()?.takeIf { it > 0f }?.toInt()?.toString().orEmpty(),
            albumArtist = album?.let { runCatching { parseAlbumArtist(it) }.getOrNull() }.orEmpty(),
            label = album?.let { runCatching { lenientJson.parseToJsonElement(it).jsonObject.textOrNull("label") }.getOrNull() }.orEmpty()
        )
    }

    private suspend fun <T> get(url: HttpUrl.Builder, parse: (String) -> T): T? =
        client.getString(url.build().toString(), mapOf("User-Agent" to HttpHeaders.APP_USER_AGENT))
            ?.let { runCatching { parse(it) }.getOrNull() }

    internal companion object {
        /** The rest are names of folders, which seldom are of the artist. */
        private const val MAX_ARTISTS = 3
        private const val MAX_RESULTS = 25

        /** Fails if it answered with an error, such as too many questions. */
        fun parseDeezer(body: String): List<SongMatch> =
            (lenientJson.parseToJsonElement(body).jsonObject.getValue("data") as JsonArray).map { it.jsonObject }.mapNotNull { item ->
                val album = item["album"] as? JsonObject ?: return@mapNotNull null
                SongMatch(
                    title = item.textOrNull("title") ?: return@mapNotNull null,
                    artist = (item["artist"] as? JsonObject)?.textOrNull("name") ?: return@mapNotNull null,
                    album = album.textOrNull("title").orEmpty(),
                    durationSec = item.textOrNull("duration")?.toIntOrNull() ?: 0,
                    coverUrl = album.textOrNull("cover_xl").orEmpty(),
                    thumbnailUrl = album.textOrNull("cover_medium").orEmpty(),
                    songId = item.textOrNull("id").orEmpty(),
                    albumId = album.textOrNull("id").orEmpty()
                )
            }

        fun parseITunes(body: String): List<SongMatch> =
            (lenientJson.parseToJsonElement(body).jsonObject.getValue("results") as JsonArray).map { it.jsonObject }.mapNotNull { item ->
                val cover = item.textOrNull("artworkUrl100").orEmpty()
                SongMatch(
                    title = item.textOrNull("trackName") ?: return@mapNotNull null,
                    artist = item.textOrNull("artistName") ?: return@mapNotNull null,
                    album = item.textOrNull("collectionName").orEmpty(),
                    durationSec = ((item.textOrNull("trackTimeMillis")?.toLongOrNull() ?: 0L) / 1000).toInt(),
                    coverUrl = cover.replace("100x100bb", "1200x1200bb"),
                    thumbnailUrl = cover.replace("100x100bb", "300x300bb"),
                    year = item.textOrNull("releaseDate")?.take(4).orEmpty(),
                    track = item.textOrNull("trackNumber").orEmpty(),
                    genre = item.textOrNull("primaryGenreName").orEmpty(),
                    disc = item.textOrNull("discNumber").orEmpty(),
                    // It only says it when it is another one
                    albumArtist = item.textOrNull("collectionArtistName") ?: item.textOrNull("artistName").orEmpty()
                )
            }

        fun parseAlbumArtist(body: String): String? =
            (lenientJson.parseToJsonElement(body).jsonObject["artist"] as? JsonObject)?.textOrNull("name")

        /** An album of Deezer can be "Rock" and "Metal", and the first one says little here. */
        fun parseGenre(body: String): String? {
            val names = ((lenientJson.parseToJsonElement(body).jsonObject["genres"] as? JsonObject)?.get("data") as? JsonArray).orEmpty()
                .mapNotNull { it.jsonObject.textOrNull("name") }
            return names.find { it.contains("metal", ignoreCase = true) } ?: names.firstOrNull()
        }
    }
}

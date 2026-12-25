package com.jehutyx.apps.xpidermetal.data.band

import com.jehutyx.apps.xpidermetal.core.util.EncodingRepair
import com.jehutyx.apps.xpidermetal.core.util.MetalQueryNormalizer
import com.jehutyx.apps.xpidermetal.data.lyrics.HttpHeaders
import com.jehutyx.apps.xpidermetal.data.lyrics.getString
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import javax.inject.Inject
import javax.inject.Singleton

/** TheAudioDB: biographies and photos of artists, free with its public key. */
@Singleton
class AudioDbBandSource @Inject constructor(private val client: OkHttpClient) {

    /** [language] is the one preferred for the biography. */
    suspend fun find(artist: String, language: String, chosen: String?): BandMatch<AudioDbArtist> {
        val url = "$API_URL/search.php".toHttpUrl().newBuilder()
            .addQueryParameter("s", MetalQueryNormalizer.cleanArtistName(artist))
            .build().toString()
        val body = get(url) ?: return BandMatch(BandLookup.Failed)
        val artists = runCatching { parseArtists(body, artist, language) }.getOrNull() ?: return BandMatch(BandLookup.Failed)
        return matchOf(artists, chosen, { it.id }) {
            BandOption(it.id, it.name, listOfNotNull(it.genre, it.formedYear).joinToString(" · "), it.photos.firstOrNull()?.imageUrl)
        }
    }

    /** Those with a link to watch them. */
    suspend fun videos(artistId: String): List<BandVideo> =
        get("$API_URL/mvid.php?i=$artistId")?.let { runCatching { parseVideos(it) }.getOrNull() }.orEmpty()

    private suspend fun get(url: String): String? =
        client.getString(url, mapOf("User-Agent" to HttpHeaders.APP_USER_AGENT))

    companion object {
        private const val API_URL = "https://www.theaudiodb.com/api/v1/json/123"
        private val PHOTO_FIELDS =
            listOf("strArtistThumb", "strArtistFanart", "strArtistFanart2", "strArtistFanart3", "strArtistFanart4", "strArtistWideThumb")
        private val YOUTUBE_ID = Regex("""(?:v=|youtu\.be/|embed/)([\w-]{11})""")

        internal fun parseArtists(body: String, artist: String, language: String): List<AudioDbArtist> =
            (lenientJson.parseToJsonElement(body).jsonObject["artists"] as? JsonArray).orEmpty()
                .map { it.jsonObject }
                .filter { MetalQueryNormalizer.isSameArtistName(it.textOrNull("strArtist").orEmpty(), artist) }
                .mapNotNull { parseArtist(it, language) }

        private fun parseArtist(found: JsonObject, language: String): AudioDbArtist? {
            val id = found.textOrNull("idArtist") ?: return null
            val pageUrl = "https://www.theaudiodb.com/artist/$id"

            val inSpanish = found.textOrNull("strBiographyES")
            val inEnglish = found.textOrNull("strBiographyEN") ?: found.textOrNull("strBiography")
            val isSpanish = inSpanish != null && (language == "es" || inEnglish == null)
            return AudioDbArtist(
                id = id,
                name = found.textOrNull("strArtist").orEmpty(),
                biography = (if (isSpanish) inSpanish else inEnglish)?.let(EncodingRepair::repair),
                language = if (isSpanish) "es" else "en",
                genre = found.textOrNull("strGenre"),
                formedYear = found.textOrNull("intFormedYear")?.takeIf { it != "0" },
                website = found.textOrNull("strWebsite")?.takeIf { '.' in it }
                    ?.let { if (it.startsWith("http")) it else "https://$it" },
                photos = PHOTO_FIELDS.mapNotNull { found.textOrNull(it) }.filter { it.startsWith("https://") }
                    .map { BandPhoto(it, "TheAudioDB", pageUrl) },
                pageUrl = pageUrl
            )
        }

        internal fun parseVideos(body: String): List<BandVideo> =
            (lenientJson.parseToJsonElement(body).jsonObject["mvids"] as? JsonArray).orEmpty().mapNotNull { item ->
                val video = item.jsonObject
                val youTubeId = video.textOrNull("strMusicVid")?.let { YOUTUBE_ID.find(it)?.groupValues?.get(1) }
                    ?: return@mapNotNull null
                BandVideo(
                    title = video.textOrNull("strTrack") ?: return@mapNotNull null,
                    thumbnailUrl = "https://i.ytimg.com/vi/$youTubeId/hqdefault.jpg",
                    watchUrl = "https://www.youtube.com/watch?v=$youTubeId"
                )
            }
    }
}

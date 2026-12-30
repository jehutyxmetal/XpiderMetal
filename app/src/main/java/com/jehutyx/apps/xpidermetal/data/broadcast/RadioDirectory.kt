package com.jehutyx.apps.xpidermetal.data.broadcast

import com.jehutyx.apps.xpidermetal.data.band.lenientJson
import com.jehutyx.apps.xpidermetal.data.band.textOrNull
import com.jehutyx.apps.xpidermetal.data.db.RadioStationEntity
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull
import okhttp3.HttpUrl
import java.io.IOException
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

/** What to look for. Whatever is empty or 0 is not asked for. */
data class StationQuery(
    val name: String = "",
    val tag: String = "",
    /** Two letters. */
    val countryCode: String = "",
    /** In English and in lower case, as the directory has it. */
    val language: String = "",
    val minKbps: Int = 0
)

/** A genre, a country or a language of the directory. */
data class StationGroup(val name: String, val stationCount: Int, val code: String = "")

/** What the directory tells about a station besides what is needed to play it. */
data class StationDetails(
    val homepage: String?,
    /** The region of its country. */
    val state: String?,
    val languages: String?,
    /** How many times it was played in the last day, with any app. */
    val clicks: Int,
    val votes: Int
)

/** The stations of radio-browser.info, a directory that its community keeps. It needs no key, and its data is of the public domain. */
@Singleton
class RadioDirectory @Inject constructor(private val http: BroadcastHttp) {
    private val turn = Mutex()

    /** The one that answered the last time goes first. */
    private var servers: List<String> = emptyList()

    /** The most played ones first. */
    @Throws(IOException::class)
    suspend fun search(query: StationQuery, limit: Int, offset: Int = 0): List<RadioStationEntity> =
        parseStations(ask { searchUrl(it, query, limit, offset) })

    /** Null if it is not there anymore. */
    @Throws(IOException::class)
    suspend fun details(stationId: String): StationDetails? =
        parseDetails(ask { url(it).addPathSegments("json/stations/byuuid").addPathSegment(stationId).build() })

    @Throws(IOException::class)
    suspend fun genres(): List<StationGroup> = groups("tags", 400).filter { it.name.length > 1 }

    @Throws(IOException::class)
    suspend fun countries(): List<StationGroup> = groups("countries", 300).filter { it.code.length == 2 }

    @Throws(IOException::class)
    suspend fun languages(): List<StationGroup> = groups("languages", 80)

    /** Tells the directory that a station was played, which is how it knows the popular ones. Nothing about the user goes with it. */
    suspend fun countPlay(stationId: String) {
        try {
            ask { url(it).addPathSegments("json/url").addPathSegment(stationId).build() }
        } catch (_: IOException) {
            // It is only a number
        }
    }

    private suspend fun groups(kind: String, limit: Int): List<StationGroup> = parseGroups(
        ask {
            url(it).addPathSegments("json/$kind").addQueryParameter("order", "stationcount").addQueryParameter("reverse", "true")
                .addQueryParameter("hidebroken", "true").addQueryParameter("limit", "$limit").build()
        }
    )

    /** Its servers come and go, so another one is asked if one doesn't answer. */
    private suspend fun ask(address: (server: String) -> HttpUrl): String {
        var failure: IOException? = null
        for (server in knownServers().take(MAX_TRIES)) {
            try {
                val answer = String(http.get(address(server).toString()))
                turn.withLock { servers = listOf(server) + (servers - server) }
                return answer
            } catch (e: IOException) {
                failure = e
            }
        }
        throw failure ?: IOException("No servers")
    }

    private suspend fun knownServers(): List<String> = turn.withLock {
        if (servers.isEmpty()) {
            val found = try {
                parseServers(String(http.get("https://$ANY_SERVER/json/servers")))
            } catch (_: IOException) {
                emptyList()
            }
            servers = found.shuffled() + (FALLBACK - found.toSet())
        }
        servers
    }

    companion object {
        /** As the directory names it. */
        const val SPANISH = "spanish"
        private const val ANY_SERVER = "all.api.radio-browser.info"
        private const val MAX_TRIES = 3
        private val FALLBACK = listOf("de1.api.radio-browser.info", "fi1.api.radio-browser.info", ANY_SERVER)

        private fun url(server: String) = HttpUrl.Builder().scheme("https").host(server)

        internal fun searchUrl(server: String, query: StationQuery, limit: Int, offset: Int): HttpUrl =
            url(server).addPathSegments("json/stations/search").apply {
                if (query.name.isNotBlank()) addQueryParameter("name", query.name.trim())
                if (query.tag.isNotBlank()) addQueryParameter("tag", query.tag.trim().lowercase())
                if (query.countryCode.isNotBlank()) addQueryParameter("countrycode", query.countryCode)
                if (query.language.isNotBlank()) addQueryParameter("language", query.language)
                if (query.minKbps > 0) addQueryParameter("bitrateMin", "${query.minKbps}")
                addQueryParameter("hidebroken", "true")
                addQueryParameter("order", "clickcount")
                addQueryParameter("reverse", "true")
                addQueryParameter("limit", "$limit")
                addQueryParameter("offset", "$offset")
            }.build()

        /** Only those of the directory: the answer must not lead anywhere else. */
        internal fun parseServers(body: String): List<String> = objects(body).mapNotNull { it.textOrNull("name") }
            .filter { it.endsWith(".api.radio-browser.info") }.distinct()

        internal fun parseStations(body: String): List<RadioStationEntity> = objects(body).mapNotNull { row ->
            val stream = (row.textOrNull("url_resolved") ?: row.textOrNull("url"))?.takeIf(::isWebAddress)
            RadioStationEntity(
                id = row.textOrNull("stationuuid") ?: return@mapNotNull null,
                name = row.textOrNull("name")?.replace(SPACES, " ")?.trim() ?: return@mapNotNull null,
                streamUrl = stream ?: return@mapNotNull null,
                coverUrl = row.textOrNull("favicon")?.takeIf(::isWebAddress),
                tags = row.textOrNull("tags").orEmpty().split(',').map { it.trim() }.filter { it.isNotEmpty() }.distinct().take(MAX_TAGS)
                    .joinToString(", "),
                country = row.textOrNull("country").orEmpty(),
                countryCode = row.textOrNull("countrycode").orEmpty().uppercase(),
                codec = row.textOrNull("codec").orEmpty().takeIf { it != "UNKNOWN" }.orEmpty(),
                bitrateKbps = row.number("bitrate"),
                isHls = row.number("hls") == 1
            )
            // The same one is often there several times
        }.distinctBy { it.id }.distinctBy { it.streamUrl }

        internal fun parseDetails(body: String): StationDetails? = objects(body).firstOrNull()?.let { row ->
            StationDetails(
                homepage = row.textOrNull("homepage")?.takeIf(::isWebAddress),
                state = row.textOrNull("state"),
                languages = languagesOf(row.textOrNull("languagecodes"), row.textOrNull("language")),
                clicks = row.number("clickcount"),
                votes = row.number("votes")
            )
        }

        /** In the language of the phone if their codes are known, or else as the directory names them. */
        private fun languagesOf(codes: String?, names: String?): String? {
            val known = codes?.split(',')?.map { it.trim() }?.filter { it.isNotEmpty() }?.map { Locale.forLanguageTag(it).displayLanguage }
            return (known?.takeIf { all -> all.isNotEmpty() && all.none(String::isEmpty) } ?: names?.split(',')?.map { it.trim() })
                ?.joinToString(", ") { it.replaceFirstChar(Char::titlecase) }
        }

        internal fun parseGroups(body: String): List<StationGroup> = objects(body).mapNotNull { row ->
            StationGroup(row.textOrNull("name") ?: return@mapNotNull null, row.number("stationcount"), row.textOrNull("iso_3166_1").orEmpty().uppercase())
        }

        private fun objects(body: String): List<JsonObject> = try {
            (lenientJson.parseToJsonElement(body) as? JsonArray)?.filterIsInstance<JsonObject>() ?: throw IOException("Not a list")
        } catch (e: IllegalArgumentException) {
            throw IOException(e)
        }

        private fun JsonObject.number(key: String): Int = (get(key) as? JsonPrimitive)?.intOrNull ?: 0

        private val SPACES = Regex("""\s+""")
        private const val MAX_TAGS = 12
    }
}

/** The name of a country in the language of the phone. */
internal fun countryName(code: String): String = Locale("", code).displayCountry.ifEmpty { code }

/** The directory has it in English. */
internal val RadioStationEntity.countryText: String get() = if (countryCode.length == 2) countryName(countryCode) else country

internal fun isWebAddress(text: String): Boolean = text.startsWith("https://", ignoreCase = true) || text.startsWith("http://", ignoreCase = true)

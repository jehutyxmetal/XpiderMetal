package com.jehutyx.apps.xpidermetal.data.jellyfin

import com.jehutyx.apps.xpidermetal.core.model.JellyfinPermissions
import com.jehutyx.apps.xpidermetal.core.model.ParsedLyrics
import com.jehutyx.apps.xpidermetal.core.util.JellyfinLyrics
import com.jehutyx.apps.xpidermetal.core.util.JellyfinUrl
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.net.URLEncoder
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import javax.net.ssl.SSLException

enum class JellyfinFailure {
    /** Another Jellyfin answers at that address. */
    OTHER_SERVER,
    INVALID_URL,
    INSECURE_URL,
    UNREACHABLE,
    CERTIFICATE,
    NOT_JELLYFIN,
    REDIRECTED,
    WRONG_CREDENTIALS,

    /** The token is no longer valid. */
    SIGNED_OUT,

    /** The user exists but may not enter: disabled, no remote access, too many sessions... */
    NOT_ALLOWED,
    SERVER_ERROR
}

/** [detail] is the address of a redirect or the HTTP code. */
class JellyfinException(val failure: JellyfinFailure, val detail: String = "", cause: Throwable? = null) :
    IOException("$failure $detail", cause)

/** How this app introduces itself. The server keeps one session per device and user. */
data class JellyfinDevice(val id: String, val name: String, val appVersion: String)

@Serializable
data class JellyfinServerInfo(
    @SerialName("Id") val id: String? = null,
    @SerialName("ServerName") val name: String? = null,
    @SerialName("Version") val version: String? = null,
    @SerialName("ProductName") val product: String? = null
)

@Serializable
data class JellyfinUser(
    @SerialName("Id") val id: String,
    @SerialName("Name") val name: String? = null,
    @SerialName("Policy") val policy: JellyfinPolicy? = null
)

@Serializable
data class JellyfinPolicy(
    @SerialName("IsAdministrator") val isAdministrator: Boolean = false,
    @SerialName("EnableMediaPlayback") val mediaPlayback: Boolean = false,
    @SerialName("EnableContentDownloading") val contentDownloading: Boolean = false,
    @SerialName("EnableLyricManagement") val lyricManagement: Boolean = false,
    @SerialName("EnableAudioPlaybackTranscoding") val audioConversion: Boolean = true
) {
    fun toPermissions() = JellyfinPermissions(
        isAdministrator = isAdministrator,
        canPlay = mediaPlayback,
        canDownload = contentDownloading,
        canManageLyrics = lyricManagement,
        canConvert = audioConversion
    )
}

@Serializable
data class JellyfinLogin(
    @SerialName("User") val user: JellyfinUser,
    @SerialName("AccessToken") val accessToken: String
)

@Serializable
data class JellyfinSong(
    @SerialName("Id") val id: String,
    @SerialName("Name") val name: String? = null,
    @SerialName("Artists") val artists: List<String>? = null,
    @SerialName("AlbumArtist") val albumArtist: String? = null,
    @SerialName("Album") val album: String? = null,
    @SerialName("AlbumId") val albumId: String? = null,
    @SerialName("IndexNumber") val trackNumber: Int? = null,
    /** In units of 100 nanoseconds. */
    @SerialName("RunTimeTicks") val durationTicks: Long? = null,
    @SerialName("ParentIndexNumber") val disc: Int? = null,
    @SerialName("ProductionYear") val year: Int? = null,
    @SerialName("Genres") val genres: List<String>? = null,
    /** ISO 8601. */
    @SerialName("DateCreated") val dateCreated: String? = null,
    @SerialName("Container") val container: String? = null,
    @SerialName("MediaSources") val files: List<JellyfinFile>? = null,
    @SerialName("AlbumPrimaryImageTag") val albumImageTag: String? = null,
    /** In decibels, with the same reference as ReplayGain. */
    @SerialName("NormalizationGain") val gainDb: Float? = null,
    @SerialName("AlbumNormalizationGain") val albumGainDb: Float? = null
)

@Serializable
data class JellyfinFile(
    @SerialName("Container") val container: String? = null,
    @SerialName("Bitrate") val bitrate: Int? = null,
    @SerialName("Size") val sizeBytes: Long? = null
)

@Serializable
data class JellyfinSongPage(
    @SerialName("Items") val items: List<JellyfinSong>? = null,
    @SerialName("TotalRecordCount") val total: Int = 0
)

@Serializable
data class JellyfinLibrary(
    @SerialName("Name") val name: String? = null,
    @SerialName("CollectionType") val type: String? = null,
    /** As the server sees them, which inside Docker are not those of the machine. */
    @SerialName("Locations") val folders: List<String>? = null
)

@Serializable
private data class ChangedFiles(@SerialName("Updates") val updates: List<ChangedFile>)

@Serializable
private data class ChangedFile(
    @SerialName("Path") val path: String,
    @SerialName("UpdateType") val type: String = "Created"
)

private const val TICKS_PER_MS = 10_000L

@Serializable
private data class JellyfinLyricsAnswer(
    @SerialName("Lyrics") val lines: List<Line>? = null
) {
    @Serializable
    data class Line(
        @SerialName("Text") val text: String? = null,
        /** In units of 100 nanoseconds. Null for text without times. */
        @SerialName("Start") val start: Long? = null,
        @SerialName("Cues") val cues: List<Cue>? = null
    )

    @Serializable
    data class Cue(
        @SerialName("Position") val position: Int = 0,
        @SerialName("EndPosition") val endPosition: Int = 0,
        @SerialName("Start") val start: Long = 0L
    )

    fun toLyrics(): ParsedLyrics? = JellyfinLyrics.parse(
        lines.orEmpty().map { line ->
            JellyfinLyrics.Line(
                text = line.text.orEmpty(),
                startMs = line.start?.let { it / TICKS_PER_MS },
                cues = line.cues.orEmpty().map { JellyfinLyrics.Cue(it.position, it.endPosition, it.start / TICKS_PER_MS) }
            )
        }
    )
}

/** What a call on behalf of the user needs. */
class JellyfinSession(
    val server: HttpUrl,
    val device: JellyfinDevice,
    val userId: String,
    val token: String,
    /** Connected through the second address. */
    val isAway: Boolean = false
)

@Serializable
private data class LoginRequest(
    @SerialName("Username") val userName: String,
    @SerialName("Pw") val password: String
)

/** The Jellyfin HTTP API. Every call throws [JellyfinException] when it fails. */
@Singleton
class JellyfinClient @Inject constructor(client: OkHttpClient) {

    // A redirect could resend the password to another host, or without encryption
    private val http = client.newBuilder()
        .followRedirects(false)
        .followSslRedirects(false)
        .build()

    /** A page of songs can take a small server a while. */
    private val slowHttp = http.newBuilder().readTimeout(60, TimeUnit.SECONDS).build()

    /** To find out which address answers without keeping the user waiting. */
    private val quickHttp = http.newBuilder()
        .connectTimeout(4, TimeUnit.SECONDS)
        .callTimeout(6, TimeUnit.SECONDS)
        .build()

    private val json = Json { ignoreUnknownKeys = true }

    /** Also confirms that there is a Jellyfin server at that address, before sending it a password. */
    suspend fun serverInfo(server: HttpUrl, isQuick: Boolean = false): JellyfinServerInfo {
        val body = send(request(server, "System/Info/Public"), if (isQuick) quickHttp else http) { code ->
            if (code in 400..499) JellyfinFailure.NOT_JELLYFIN else null
        }
        val info = decode<JellyfinServerInfo>(body)
        if (info.id.isNullOrBlank() || info.product?.contains("jellyfin", ignoreCase = true) != true) {
            throw JellyfinException(JellyfinFailure.NOT_JELLYFIN)
        }
        return info
    }

    suspend fun login(server: HttpUrl, device: JellyfinDevice, userName: String, password: String): JellyfinLogin {
        val body = json.encodeToString(LoginRequest(userName, password)).toRequestBody(JSON)
        return decode(
            send(request(server, "Users/AuthenticateByName", device, body = body)) { code ->
                if (code == 401) JellyfinFailure.WRONG_CREDENTIALS else null
            }
        )
    }

    suspend fun currentUser(server: HttpUrl, device: JellyfinDevice, token: String): JellyfinUser =
        decode(send(request(server, "Users/Me", device, token)))

    suspend fun logout(server: HttpUrl, device: JellyfinDevice, token: String) {
        send(request(server, "Sessions/Logout", device, token, ByteArray(0).toRequestBody()))
    }

    /** The songs of every library the user can see. */
    suspend fun songs(session: JellyfinSession, startIndex: Int, limit: Int): JellyfinSongPage {
        val query = mapOf(
            "userId" to session.userId,
            "recursive" to "true",
            "includeItemTypes" to "Audio",
            "sortBy" to "DateCreated,SortName",
            "startIndex" to startIndex.toString(),
            "limit" to limit.toString(),
            "fields" to "Genres,DateCreated,MediaSources",
            "enableImages" to "false",
            "enableUserData" to "false"
        )
        return decode(send(request(session.server, "Items", session.device, session.token, query = query), slowHttp))
    }

    /** Those with these [ids], without the ones that are no longer there. */
    suspend fun songs(session: JellyfinSession, ids: List<String>): List<JellyfinSong> {
        val query = mapOf("userId" to session.userId, "ids" to ids.joinToString(","), "fields" to "MediaSources")
        return decode<JellyfinSongPage>(
            send(request(session.server, "Items", session.device, session.token, query = query), slowHttp)
        ).items.orEmpty()
    }

    /** Only for administrators. */
    suspend fun libraries(session: JellyfinSession): List<JellyfinLibrary> =
        decode(send(request(session.server, "Library/VirtualFolders", session.device, session.token)))

    /** Makes the server look at those folders, about a minute later. */
    suspend fun reportChanges(session: JellyfinSession, folders: List<String>) {
        val body = json.encodeToString(ChangedFiles(folders.map { ChangedFile(it) })).toRequestBody(JSON)
        send(request(session.server, "Library/Media/Updated", session.device, session.token, body))
    }

    /** Null if the song has none, or is no longer there: the server answers the same to both. */
    suspend fun lyrics(session: JellyfinSession, itemId: String): ParsedLyrics? {
        val request = request(session.server, "Audio/$itemId/Lyrics", session.device, session.token)
        val body = sendOrNull(request, isMissing = { it == 404 }) ?: return null
        return decode<JellyfinLyricsAnswer>(body).toLyrics()
    }

    /** [format] is the extension of the file that the server will write. */
    suspend fun uploadLyrics(session: JellyfinSession, itemId: String, content: String, format: String) {
        val request = request(
            session.server, "Audio/$itemId/Lyrics", session.device, session.token,
            body = content.toByteArray().toRequestBody(TEXT),
            query = mapOf("fileName" to "lyrics.$format")
        )
        send(request, slowHttp)
    }

    suspend fun deleteLyrics(session: JellyfinSession, itemId: String) {
        val request = request(session.server, "Audio/$itemId/Lyrics", session.device, session.token)
        send(request.newBuilder().delete().build(), slowHttp)
    }

    private fun request(
        server: HttpUrl,
        path: String,
        device: JellyfinDevice? = null,
        token: String? = null,
        body: RequestBody? = null,
        query: Map<String, String> = emptyMap()
    ): Request {
        if (!JellyfinUrl.isAllowed(server)) throw JellyfinException(JellyfinFailure.INSECURE_URL)
        return Request.Builder()
            .url(
                server.newBuilder().addPathSegments(path)
                    .apply { query.forEach { (name, value) -> addQueryParameter(name, value) } }
                    .build()
            )
            .header("Accept", "application/json")
            .apply {
                if (device != null) header("Authorization", authorization(device, token))
                if (body != null) post(body)
            }
            .build()
    }

    /** [failureOf] gives an HTTP code another meaning than the usual one. */
    private suspend fun send(
        request: Request,
        client: OkHttpClient = http,
        failureOf: (Int) -> JellyfinFailure? = { null }
    ): String = checkNotNull(sendOrNull(request, client, failureOf, isMissing = { false }))

    /** Null when [isMissing] says that the HTTP code means that there is nothing. */
    private suspend fun sendOrNull(
        request: Request,
        client: OkHttpClient = http,
        failureOf: (Int) -> JellyfinFailure? = { null },
        isMissing: (Int) -> Boolean
    ): String? =
        try {
            runInterruptible(Dispatchers.IO) {
                client.newCall(request).execute().use { response ->
                    if (response.isRedirect) {
                        val target = response.header("Location")?.let(request.url::resolve)
                        throw JellyfinException(
                            JellyfinFailure.REDIRECTED,
                            target?.newBuilder()?.query(null)?.build()?.toString()
                                ?.removeSuffix("/System/Info/Public").orEmpty()
                        )
                    }
                    if (isMissing(response.code)) return@use null
                    if (!response.isSuccessful) {
                        val failure = failureOf(response.code) ?: when (response.code) {
                            401 -> JellyfinFailure.SIGNED_OUT
                            403 -> JellyfinFailure.NOT_ALLOWED
                            else -> JellyfinFailure.SERVER_ERROR
                        }
                        throw JellyfinException(failure, response.code.toString())
                    }
                    response.body?.string().orEmpty()
                }
            }
        } catch (e: JellyfinException) {
            throw e
        } catch (e: SSLException) {
            throw JellyfinException(JellyfinFailure.CERTIFICATE, cause = e)
        } catch (e: IOException) {
            throw JellyfinException(JellyfinFailure.UNREACHABLE, cause = e)
        }

    private inline fun <reified T> decode(body: String): T = try {
        json.decodeFromString<T>(body)
    } catch (e: SerializationException) {
        // The cause is left out: its message quotes the response, which can have the token
        throw JellyfinException(JellyfinFailure.NOT_JELLYFIN)
    }

    companion object {
        private val JSON = "application/json".toMediaType()
        private val TEXT = "text/plain; charset=utf-8".toMediaType()

        /** The server decodes each value, which also allows device names that are not ASCII. */
        internal fun authorization(device: JellyfinDevice, token: String?): String = buildList {
            add("Client" to "XpiderMetal")
            add("Device" to device.name)
            add("DeviceId" to device.id)
            add("Version" to device.appVersion)
            if (!token.isNullOrEmpty()) add("Token" to token)
        }.joinToString(", ", prefix = "MediaBrowser ") { (key, value) ->
            "$key=\"${URLEncoder.encode(value, "UTF-8")}\""
        }
    }
}

package com.xpidermetal.app.data.jellyfin

import com.xpidermetal.app.core.model.JellyfinPermissions
import com.xpidermetal.app.core.util.JellyfinUrl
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
import javax.inject.Inject
import javax.inject.Singleton
import javax.net.ssl.SSLException

enum class JellyfinFailure {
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
    @SerialName("EnableLyricManagement") val lyricManagement: Boolean = false
) {
    fun toPermissions() = JellyfinPermissions(
        isAdministrator = isAdministrator,
        canPlay = mediaPlayback,
        canDownload = contentDownloading,
        canManageLyrics = lyricManagement
    )
}

@Serializable
data class JellyfinLogin(
    @SerialName("User") val user: JellyfinUser,
    @SerialName("AccessToken") val accessToken: String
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

    private val json = Json { ignoreUnknownKeys = true }

    /** Also confirms that there is a Jellyfin server at that address, before sending it a password. */
    suspend fun serverInfo(server: HttpUrl): JellyfinServerInfo {
        val body = send(request(server, "System/Info/Public")) { code ->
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

    private fun request(
        server: HttpUrl,
        path: String,
        device: JellyfinDevice? = null,
        token: String? = null,
        body: RequestBody? = null
    ): Request {
        if (!JellyfinUrl.isAllowed(server)) throw JellyfinException(JellyfinFailure.INSECURE_URL)
        return Request.Builder()
            .url(server.newBuilder().addPathSegments(path).build())
            .header("Accept", "application/json")
            .apply {
                if (device != null) header("Authorization", authorization(device, token))
                if (body != null) post(body)
            }
            .build()
    }

    /** [failureOf] gives an HTTP code another meaning than the usual one. */
    private suspend fun send(request: Request, failureOf: (Int) -> JellyfinFailure? = { null }): String =
        try {
            runInterruptible(Dispatchers.IO) {
                http.newCall(request).execute().use { response ->
                    if (response.isRedirect) {
                        val target = response.header("Location")?.let(request.url::resolve)
                        throw JellyfinException(
                            JellyfinFailure.REDIRECTED,
                            target?.newBuilder()?.query(null)?.build()?.toString()
                                ?.removeSuffix("/System/Info/Public").orEmpty()
                        )
                    }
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

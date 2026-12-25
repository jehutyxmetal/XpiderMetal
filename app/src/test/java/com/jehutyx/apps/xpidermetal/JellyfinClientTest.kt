package com.jehutyx.apps.xpidermetal

import com.jehutyx.apps.xpidermetal.core.model.JellyfinAccount
import com.jehutyx.apps.xpidermetal.core.util.JellyfinUrl
import com.jehutyx.apps.xpidermetal.data.jellyfin.JellyfinClient
import com.jehutyx.apps.xpidermetal.data.jellyfin.JellyfinDevice
import com.jehutyx.apps.xpidermetal.data.jellyfin.JellyfinException
import com.jehutyx.apps.xpidermetal.data.jellyfin.JellyfinFailure
import com.jehutyx.apps.xpidermetal.data.jellyfin.JellyfinSession
import kotlinx.coroutines.runBlocking
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.ConnectException
import javax.net.ssl.SSLHandshakeException

class JellyfinClientTest {
    private val server = "http://192.168.1.10:8096/music".toHttpUrl()
    private val device = JellyfinDevice(id = "device-1", name = "Teléfono \"A\", 1", appVersion = "0.4.0")
    private val requests = mutableListOf<Request>()

    private fun client(code: Int = 200, body: String = "", location: String? = null) = clientOf { request ->
        Response.Builder()
            .request(request).protocol(Protocol.HTTP_1_1).code(code).message("")
            .body(body.toResponseBody())
            .apply { location?.let { header("Location", it) } }
            .build()
    }

    private fun clientOf(respond: (Request) -> Response) = JellyfinClient(
        OkHttpClient.Builder().addInterceptor { chain ->
            requests += chain.request()
            respond(chain.request())
        }.build()
    )

    private fun failureOf(block: suspend () -> Unit): JellyfinException = try {
        runBlocking { block() }
        throw AssertionError("Expected a failure")
    } catch (e: JellyfinException) {
        e
    }

    private fun parsed(input: String) = (JellyfinUrl.parse(input) as? JellyfinUrl.Result.Valid)?.url?.toString()

    @Test
    fun addressesAreCompleted() {
        assertEquals("http://192.168.1.10:8096/", parsed(" 192.168.1.10 "))
        assertEquals("http://192.168.1.10:9000/", parsed("192.168.1.10:9000"))
        assertEquals("http://nas:8096/", parsed("nas"))
        assertEquals("http://192.168.1.10/", parsed("http://192.168.1.10"))
        assertEquals("https://music.example.com/", parsed("music.example.com"))
        assertEquals("https://example.com/jellyfin", parsed("https://example.com/jellyfin/web/index.html#/home"))
        assertEquals("http://100.80.1.2:8096/", parsed("100.80.1.2"))
        assertEquals("http://server.tail1234.ts.net:8096/", parsed("server.tail1234.ts.net"))
    }

    @Test
    fun plainHttpIsOnlyForPrivateNetworks() {
        assertEquals(JellyfinUrl.Result.Insecure, JellyfinUrl.parse("http://music.example.com"))
        assertEquals(JellyfinUrl.Result.Insecure, JellyfinUrl.parse("http://8.8.8.8:8096"))
        assertEquals(JellyfinUrl.Result.Insecure, JellyfinUrl.parse("http://ts.net.example.com"))
        assertEquals(JellyfinUrl.Result.Invalid, JellyfinUrl.parse(""))
        assertEquals(JellyfinUrl.Result.Invalid, JellyfinUrl.parse("ftp://192.168.1.10"))

        val public = "http://music.example.com".toHttpUrl()
        assertEquals(JellyfinFailure.INSECURE_URL, failureOf { client().login(public, device, "ana", "x") }.failure)
        assertTrue(requests.isEmpty())
    }

    @Test
    fun loginSendsTheCredentialsAndReadsThePermissions() = runBlocking {
        val login = client(
            body = """{"User":{"Id":"u1","Name":"Ana","Other":1,"Policy":{"IsAdministrator":false,
                "EnableMediaPlayback":true,"EnableContentDownloading":false,"EnableLyricManagement":true}},
                "SessionInfo":{},"AccessToken":"tok","ServerId":"s1"}"""
        ).login(server, device, "Ana", "se\"cret")

        val request = requests.single()
        assertEquals("http://192.168.1.10:8096/music/Users/AuthenticateByName", request.url.toString())
        assertEquals("POST", request.method)
        assertEquals(
            """{"Username":"Ana","Pw":"se\"cret"}""",
            Buffer().also { request.body!!.writeTo(it) }.readUtf8()
        )
        assertEquals("tok", login.accessToken)
        val permissions = login.user.policy!!.toPermissions()
        assertTrue(permissions.canPlay && permissions.canManageLyrics)
        assertFalse(permissions.canDownload || permissions.isAdministrator)
    }

    @Test
    fun authorizationIsEncoded() {
        assertEquals(
            "MediaBrowser Client=\"XpiderMetal\", Device=\"Tel%C3%A9fono+%22A%22%2C+1\", " +
                "DeviceId=\"device-1\", Version=\"0.4.0\", Token=\"tok\"",
            JellyfinClient.authorization(device, "tok")
        )
        assertFalse("Token" in JellyfinClient.authorization(device, null))
    }

    @Test
    fun errorsAreTold() {
        fun login(client: JellyfinClient) = failureOf { client.login(server, device, "ana", "x") }.failure
        assertEquals(JellyfinFailure.WRONG_CREDENTIALS, login(client(401)))
        assertEquals(JellyfinFailure.NOT_ALLOWED, login(client(403)))
        assertEquals(JellyfinFailure.SERVER_ERROR, login(client(500)))
        assertEquals(JellyfinFailure.UNREACHABLE, login(clientOf { throw ConnectException() }))
        assertEquals(JellyfinFailure.CERTIFICATE, login(clientOf { throw SSLHandshakeException("x") }))
        assertEquals(
            JellyfinFailure.SIGNED_OUT,
            failureOf { client(401).currentUser(server, device, "old") }.failure
        )
    }

    @Test
    fun otherServersAreRecognized() = runBlocking {
        val info = client(body = """{"Id":"1","ServerName":"Casa","Version":"12.4.0","ProductName":"Jellyfin Server"}""")
            .serverInfo(server)
        assertEquals("Casa", info.name)
        for (body in listOf("<html></html>", "[]", "{}", """{"Id":"1","ProductName":"Emby Server"}""")) {
            assertEquals(JellyfinFailure.NOT_JELLYFIN, failureOf { client(body = body).serverInfo(server) }.failure)
        }
        assertEquals(JellyfinFailure.NOT_JELLYFIN, failureOf { client(404).serverInfo(server) }.failure)
    }

    @Test
    fun songsAreRead() = runBlocking {
        val session = JellyfinSession(server, device, "u1", "tok")
        val page = client(
            body = """{"Items":[{"Id":"a","Name":"Zero","Artists":["Death"],"AlbumArtist":null,"Album":"Human",
                "IndexNumber":3,"RunTimeTicks":2000000000,"Type":"Audio",
                "MediaSources":[{"Container":"flac","Bitrate":901000,"Path":"/x"}],"NormalizationGain":-7.5},{"Id":"b","Name":null}],
                "TotalRecordCount":7,"StartIndex":5}"""
        ).songs(session, startIndex = 5, limit = 2)
        assertEquals(7, page.total)
        assertEquals(listOf("a", "b"), page.items!!.map { it.id })
        assertEquals(2_000_000_000L, page.items!!.first().durationTicks)

        assertEquals("flac", page.items!!.first().files!!.single().container)
        assertEquals(-7.5f, page.items!!.first().gainDb)

        val url = requests.single().url
        assertEquals("/music/Items", url.encodedPath)
        assertEquals("Audio", url.queryParameter("includeItemTypes"))
        assertEquals("5", url.queryParameter("startIndex"))
        assertEquals("u1", url.queryParameter("userId"))
        assertFalse("tok" in url.toString())
        assertTrue("Token=\"tok\"" in requests.single().header("Authorization")!!)
    }

    @Test
    fun redirectsAreNotFollowed() {
        val error = failureOf {
            client(301, location = "https://music.example.com/System/Info/Public").serverInfo(server)
        }
        assertEquals(JellyfinFailure.REDIRECTED, error.failure)
        assertEquals("https://music.example.com", error.detail)
        assertEquals(1, requests.size)
    }

    @Test
    fun tokensAreNotPrinted() {
        val account = JellyfinAccount("https://x", "Casa", "12.4.0", "u1", "Ana", "secret-token")
        assertFalse("secret-token" in account.toString())
        val error = failureOf { client(body = """{"AccessToken":"secret-token"}""").login(server, device, "a", "b") }
        assertFalse("secret-token" in error.stackTraceToString())
        assertNull(error.cause)
    }

    @Test
    fun lyricsAreReadSentAndDeleted() = runBlocking {
        val session = JellyfinSession(server, device, "u1", "tok")
        val answer = """{"Metadata":{},"Lyrics":[{"Text":"One","Start":15000000,"Cues":[]},{"Text":"Two","Start":42500000}]}"""
        assertEquals("[00:01.50]One\n[00:04.25]Two", client(body = answer).lyrics(session, "i1")!!.rawText)
        assertNull(client(code = 404).lyrics(session, "i1"))
        assertEquals(JellyfinFailure.SERVER_ERROR, failureOf { client(code = 500).lyrics(session, "i1") }.failure)

        requests.clear()
        client(body = answer).uploadLyrics(session, "i1", "[00:01.50]Oído\n", "lrc")
        client(code = 204).deleteLyrics(session, "i1")
        val (upload, delete) = requests
        assertEquals("POST http://192.168.1.10:8096/music/Audio/i1/Lyrics?fileName=lyrics.lrc", "${upload.method} ${upload.url}")
        assertEquals("[00:01.50]Oído\n", Buffer().also { upload.body!!.writeTo(it) }.readUtf8())
        assertEquals("DELETE http://192.168.1.10:8096/music/Audio/i1/Lyrics", "${delete.method} ${delete.url}")
        assertTrue(requests.all { it.header("Authorization")!!.contains("Token=\"tok\"") })
        assertEquals(JellyfinFailure.NOT_ALLOWED, failureOf { client(code = 403).deleteLyrics(session, "i1") }.failure)
    }
}

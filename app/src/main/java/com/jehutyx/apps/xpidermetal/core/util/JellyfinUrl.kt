package com.jehutyx.apps.xpidermetal.core.util

import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/** Turns what the user typed, or copied from the browser, into the base address of a server. */
object JellyfinUrl {
    const val DEFAULT_PORT = 8096

    sealed interface Result {
        data class Valid(val url: HttpUrl) : Result
        data object Invalid : Result

        /** Plain HTTP over the internet would send the password unencrypted. */
        data object Insecure : Result
    }

    fun parse(input: String): Result {
        val text = input.trim()
        if (text.isEmpty()) return Result.Invalid
        val url = (if ("://" in text) text.toHttpUrlOrNull() else withoutScheme(text)) ?: return Result.Invalid
        if (!isAllowed(url)) return Result.Insecure
        return Result.Valid(baseOf(url))
    }

    fun isAllowed(url: HttpUrl): Boolean = url.isHttps || LocalNetwork.isLocalHost(url.host)

    private fun withoutScheme(text: String): HttpUrl? {
        val http = "http://$text".toHttpUrlOrNull() ?: return null
        if (!LocalNetwork.isLocalHost(http.host)) return "https://$text".toHttpUrlOrNull()
        val hasPort = Regex(""":\d+$""").containsMatchIn(text.substringBefore('/'))
        return if (hasPort) http else http.newBuilder().port(DEFAULT_PORT).build()
    }

    /** Without the web client's page, and without the slash at the end. */
    private fun baseOf(url: HttpUrl): HttpUrl {
        val path = url.pathSegments.takeWhile { it != "web" }.filter { it.isNotEmpty() }
        return HttpUrl.Builder()
            .scheme(url.scheme)
            .host(url.host)
            .port(url.port)
            .apply { path.forEach(::addPathSegment) }
            .build()
    }
}

package com.jehutyx.apps.xpidermetal.data.broadcast

import com.jehutyx.apps.xpidermetal.data.broadcast.BroadcastHttp.Companion.readUpTo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import java.io.IOException
import javax.inject.Inject

/** The address that really sounds. */
data class StationStream(val url: String, val isHls: Boolean)

/** Many stations only publish a small list (.m3u or .pls) that says where their sound is. */
class StationLink @Inject constructor(private val http: BroadcastHttp) {

    @Throws(IOException::class)
    suspend fun resolve(address: String): StationStream {
        var url = address.trim()
        repeat(MAX_LISTS) {
            val next = runInterruptible(Dispatchers.IO) {
                http.open(url).use { response ->
                    val type = response.header("Content-Type").orEmpty().substringBefore(';').trim().lowercase()
                    val path = response.request.url.encodedPath.lowercase()
                    val mayBeList = LIST_TYPES.any { it in type } || (LIST_ENDINGS.any(path::endsWith) && !isSound(type))
                    when {
                        // Without reading a sound that never ends
                        !mayBeList && type.startsWith("text/html") -> throw IOException("A page")
                        !mayBeList -> return@runInterruptible null
                        else -> {
                            val text = response.readUpTo(MAX_LIST)?.let { String(it) } ?: return@runInterruptible null
                            if (isHls(text)) return@runInterruptible HLS
                            firstOf(text, response.request.url.toString()) ?: throw IOException("Nothing in the list")
                        }
                    }
                }
            }
            when (next) {
                null -> return StationStream(url, isHls = false)
                HLS -> return StationStream(url, isHls = true)
                else -> url = next
            }
        }
        throw IOException("Too many lists")
    }

    companion object {
        private const val HLS = "hls"
        private const val MAX_LISTS = 4
        private const val MAX_LIST = 256 * 1024
        private val LIST_TYPES = listOf("mpegurl", "scpls", "pls+xml")
        private val LIST_ENDINGS = listOf(".m3u", ".m3u8", ".pls")
        private val PLS_FILE = Regex("""^File\d*\s*=\s*(\S+)""", RegexOption.IGNORE_CASE)

        private fun isSound(type: String) = (type.startsWith("audio/") || type == "application/ogg") && LIST_TYPES.none { it in type }

        /** The pieces of a stream, which the player reads by itself. */
        internal fun isHls(text: String): Boolean = "#EXT-X-" in text

        /** The first address of an .m3u or a .pls. */
        internal fun firstOf(text: String, base: String): String? {
            val lines = text.lineSequence().map { it.trim().removePrefix("\uFEFF") }.filter { it.isNotEmpty() }
            val isPls = lines.any { it.equals("[playlist]", ignoreCase = true) }
            val found = if (isPls) lines.firstNotNullOfOrNull { PLS_FILE.find(it)?.groupValues?.get(1) } else lines.find { !it.startsWith("#") }
            return found?.let { base.toHttpUrlOrNull()?.resolve(it)?.toString() }
        }
    }
}

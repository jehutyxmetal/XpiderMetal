package com.jehutyx.apps.xpidermetal.data.update

import com.jehutyx.apps.xpidermetal.data.band.lenientJson
import com.jehutyx.apps.xpidermetal.data.band.textOrNull
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.longOrNull

/** A version of the app in GitHub. */
@Serializable
data class AppRelease(
    /** Without the "v" of its tag. */
    val version: String,
    val notes: String,
    val pageUrl: String,
    val apkUrl: String,
    val sizeBytes: Long,
    /** In lower case, as GitHub worked it out. Null in the old ones. */
    val sha256: String? = null
) {
    fun isNewerThan(installed: String): Boolean {
        val ours = numbersOf(installed)
        val theirs = numbersOf(version)
        for (index in 0 until maxOf(ours.size, theirs.size)) {
            val difference = (theirs.getOrNull(index) ?: 0).compareTo(ours.getOrNull(index) ?: 0)
            if (difference != 0) return difference > 0
        }
        return false
    }

    companion object {
        private const val DOWNLOADS = "https://github.com/"

        /** Without what follows them, such as the "-debug" of the builds for testing. */
        private fun numbersOf(version: String): List<Int> =
            version.removePrefix("v").takeWhile { it.isDigit() || it == '.' }.split('.').mapNotNull(String::toIntOrNull)

        /** Null if it has no APK, or [body] is something else. */
        fun parse(body: String): AppRelease? {
            val release = runCatching { lenientJson.parseToJsonElement(body) }.getOrNull() as? JsonObject ?: return null
            val version = release.textOrNull("tag_name")?.removePrefix("v")?.takeIf { numbersOf(it).isNotEmpty() } ?: return null
            val apk = (release["assets"] as? JsonArray).orEmpty().filterIsInstance<JsonObject>()
                .find { it.textOrNull("name").orEmpty().endsWith(".apk", ignoreCase = true) } ?: return null
            return AppRelease(
                version = version,
                notes = release.textOrNull("body").orEmpty(),
                pageUrl = release.textOrNull("html_url") ?: return null,
                apkUrl = apk.textOrNull("browser_download_url")?.takeIf { it.startsWith(DOWNLOADS) } ?: return null,
                sizeBytes = (apk["size"] as? JsonPrimitive)?.longOrNull ?: 0L,
                sha256 = apk.textOrNull("digest")?.takeIf { it.startsWith("sha256:") }?.removePrefix("sha256:")?.lowercase()
            )
        }

        /** The notes are in Markdown: only its marks are taken out. */
        fun plain(notes: String): String = notes.lines().joinToString("\n") { line ->
            line.replace(Regex("^#+\\s*"), "").replace(Regex("^(\\s*)[-*]\\s+"), "$1• ")
                .replace(Regex("\\[([^]]+)]\\([^)]+\\)"), "$1").replace("**", "").replace("`", "")
        }.trim()
    }
}

package com.jehutyx.apps.xpidermetal.core.util

import java.text.Normalizer

/** Where a song goes in the server: artist/album/file, using the folders that are already there. */
object UploadPaths {
    private const val MAX_NAME_BYTES = 200
    private val FORBIDDEN = Regex("""[/\\:*?"<>|\p{Cntrl}]""")
    private val YEAR = Regex("""^[(\[]?\d{4}[)\]]?[\s._-]+|[\s._-]*[(\[]\d{4}[)\]]$""")
    private val TRACK_NUMBER = Regex("""^(\d{1,2}-)?\d{1,3}[\s._-]+(?=\S)""")
    private val SEPARATORS = Regex("""[\s\p{Punct}’‘“”…–—]+""")

    /**
     * A name that is valid in any system. Tags can have anything, "../" too: what comes out is always a
     * single name.
     */
    fun cleanName(name: String): String {
        val clean = Normalizer.normalize(name, Normalizer.Form.NFC)
            .replace(FORBIDDEN, "_").trim().trimEnd('.', ' ').let { if (it.startsWith('.')) "_" + it.drop(1) else it }
        return shorten(clean, MAX_NAME_BYTES).ifEmpty { "_" }
    }

    /** Keeps the extension when it has to be shortened. */
    fun cleanFileName(fileName: String): String {
        val extension = fileName.substringAfterLast('.', "").takeIf { it.length in 1..5 }?.let(::cleanName)
            ?: return cleanName(fileName)
        return cleanName(fileName.substringBeforeLast('.')) + "." + extension
    }

    private fun shorten(name: String, maxBytes: Int): String {
        var end = name.length
        while (name.substring(0, end).toByteArray().size > maxBytes) end--
        // Not in the middle of an emoji
        if (end < name.length && end > 0 && name[end - 1].isHighSurrogate()) end--
        return name.substring(0, end).trimEnd()
    }

    /** The folder of [existing] for [name], even if it is written a bit differently, or with the year. */
    fun findFolder(existing: List<String>, name: String): String? {
        val wanted = keyOf(name)
        return existing.find { it == name }
            ?: existing.find { keyOf(it) == wanted }
            ?: existing.find { keyOf(it.replace(YEAR, "")) == wanted }
    }

    /** A file that seems the same song with another name or format, such as "01 - Song.flac" for "Song.mp3". */
    fun findSimilar(existing: List<String>, fileName: String): String? {
        val wanted = songKeyOf(fileName)
        return existing.find { JellyfinMedia.formatOf(it.substringAfterLast('.', "")).isKnown && songKeyOf(it) == wanted }
    }

    private fun songKeyOf(fileName: String) = keyOf(fileName.substringBeforeLast('.').replace(TRACK_NUMBER, ""))

    private fun keyOf(name: String): String {
        val key = Normalizer.normalize(name, Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "").lowercase()
            .replace(SEPARATORS, "")
        // Names made only of symbols, such as "!!!"
        return key.ifEmpty { name }
    }
}

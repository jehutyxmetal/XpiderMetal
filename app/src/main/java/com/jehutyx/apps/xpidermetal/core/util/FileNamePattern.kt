package com.jehutyx.apps.xpidermetal.core.util

import com.jehutyx.apps.xpidermetal.core.model.Track

enum class NameToken(val code: String) {
    TRACK("{track}"),
    TITLE("{title}"),
    ARTIST("{artist}"),
    ALBUM("{album}"),
    YEAR("{year}"),
    GENRE("{genre}")
}

/** Names of files made from the tags of the song, as in `{track}. {title}`. */
object FileNamePattern {
    val EXAMPLES = listOf("{track}. {title}", "{track} - {artist} - {title}", "{artist} - {title}", "{artist} - {album} - {track} - {title}")

    // Android, unlike Java, only takes these closing ones when escaped
    private val BRACES = Regex("""\{[^{}]*\}|[{}]""")
    private val EMPTY_BRACKETS = Regex("""\(\s*\)|\[\s*\]""")
    private val REPEATED_DASHES = Regex("""\s*-(\s*-)+\s*""")
    private val SPACES = Regex("""\s+""")
    private val EDGES = Regex("""^[\s._\-]+|[\s_\-]+$""")

    /** Songs need something that tells them apart, and what looks like a token has to be one. */
    fun isValid(pattern: String): Boolean {
        val found = codesIn(pattern)
        return found.all { code -> NameToken.entries.any { it.code == code } } &&
            (NameToken.TITLE.code in found || NameToken.TRACK.code in found)
    }

    /** All that looks like a token, whether it is one or not. */
    internal fun codesIn(pattern: String): List<String> = BRACES.findAll(pattern).map { it.value }.toList()

    /**
     * With the extension that the file already has. Null if nothing is left of the name.
     *
     * @param unknown the names given to what a song doesn't have.
     */
    fun fileName(pattern: String, track: Track, unknown: Set<String> = emptySet()): String? {
        val name = fill(pattern) { token -> valueOf(token, track).takeIf { it !in unknown }.orEmpty() }
        if (name.isEmpty()) return null
        val extension = track.fileName.substringAfterLast('.', "")
        return UploadPaths.cleanName(name) + if (extension.isEmpty()) "" else ".$extension"
    }

    /** [pattern] with what each token is worth, blank for the ones that are not known. */
    internal fun fill(pattern: String, valueOf: (NameToken) -> String): String {
        var isIncomplete = false
        // All at once: a title can have something that looks like a token
        var name = BRACES.replace(pattern) { match ->
            val value = NameToken.entries.find { it.code == match.value }?.let(valueOf).orEmpty()
            if (value.isEmpty()) isIncomplete = true
            value
        }
        if (isIncomplete) {
            // Without the separators of what is missing
            name = name.replace(EMPTY_BRACKETS, "").replace(REPEATED_DASHES, " - ").replace(EDGES, "")
        }
        return name.replace(SPACES, " ").trim()
    }

    private fun valueOf(token: NameToken, track: Track): String = when (token) {
        // The disc is in the thousands
        NameToken.TRACK -> (track.trackNumber % 1000).takeIf { it > 0 }?.toString()?.padStart(2, '0').orEmpty()
        NameToken.TITLE -> track.title
        NameToken.ARTIST -> track.artist
        NameToken.ALBUM -> track.album
        NameToken.YEAR -> track.year.takeIf { it > 0 }?.toString().orEmpty()
        NameToken.GENRE -> track.genre
    }
}

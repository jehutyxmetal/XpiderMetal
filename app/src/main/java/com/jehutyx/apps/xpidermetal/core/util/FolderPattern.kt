package com.jehutyx.apps.xpidermetal.core.util

import com.jehutyx.apps.xpidermetal.core.model.Track

/** Names of folders made from what their songs have in common, as in `{artist}/{year} {album}`. Each "/" is another folder inside. */
object FolderPattern {
    const val SEPARATOR = "/"
    val TOKENS = listOf(NameToken.ARTIST, NameToken.YEAR, NameToken.ALBUM, NameToken.GENRE)
    val EXAMPLES = listOf("{artist}/{year} {album}", "{artist}/{year}/{album}", "{artist} - {album}", "{genre}/{artist}/{album}")

    /** It can also be a name as it is. What looks like a token has to be one of [TOKENS]. */
    fun isValid(pattern: String): Boolean =
        FileNamePattern.codesIn(pattern).all { code -> TOKENS.any { it.code == code } } && pattern.split(SEPARATOR).any { it.isNotBlank() }

    /** The [TOKENS] that [pattern] has. */
    fun tokensIn(pattern: String): List<NameToken> = FileNamePattern.codesIn(pattern).let { codes -> TOKENS.filter { it.code in codes } }

    /**
     * What more than half of the songs that say something agree on. Without the ones that have nothing in common.
     *
     * @param albumArtists the one of each song, which is that of the whole album even if each song has other guests
     */
    fun common(tracks: List<Track>, albumArtists: List<String> = emptyList()): Map<NameToken, String> {
        val artist = shared(albumArtists) ?: shared(tracks.map { it.artist })
        return listOf(
            NameToken.ARTIST to artist,
            NameToken.YEAR to shared(tracks.map { track -> track.year.takeIf { it > 0 }?.toString().orEmpty() }),
            NameToken.ALBUM to shared(tracks.map { it.album }),
            NameToken.GENRE to shared(tracks.map { it.genre })
        ).mapNotNull { (token, value) -> value?.let { token to it } }.toMap()
    }

    private fun shared(values: List<String>): String? {
        val said = values.map { it.trim() }.filter { it.isNotEmpty() }
        val same = said.groupBy { it.lowercase() }.values.maxByOrNull { it.size } ?: return null
        if (same.size * 2 <= said.size) return null
        return same.groupingBy { it }.eachCount().maxBy { it.value }.key
    }

    /** One for each folder. A "/" in a tag is not a separator. The ones that would be left without a name are skipped. */
    fun folders(pattern: String, values: Map<NameToken, String>): List<String> = pattern.split(SEPARATOR).mapNotNull { part ->
        FileNamePattern.fill(part) { values[it].orEmpty() }.takeIf { it.isNotEmpty() }?.let(UploadPaths::cleanName)
    }

    /**
     * Where a folder that is in [parent] goes. If it is already inside of the one of its artist, there is not another one
     * with the same name inside.
     */
    fun target(parent: String, folders: List<String>): String {
        val above = NewMusic.segments(parent)
        val shared = (minOf(above.size, folders.size - 1) downTo 1).firstOrNull { count ->
            above.takeLast(count).zip(folders).all { (one, other) -> one.equals(other, ignoreCase = true) }
        } ?: 0
        return (above + folders.drop(shared)).joinToString("/")
    }
}

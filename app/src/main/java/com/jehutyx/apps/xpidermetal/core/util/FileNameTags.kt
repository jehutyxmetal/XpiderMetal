package com.jehutyx.apps.xpidermetal.core.util

import com.jehutyx.apps.xpidermetal.data.tags.SongField

/** The opposite of [FileNamePattern]: what the name of a file says about its song. */
object FileNameTags {
    /** The ones that say more go first, because the others also understand them, and worse. */
    val PATTERNS = listOf(
        "{artist} - {album} - {track} - {title}", "{track} - {artist} - {title}", "{artist} - {track} - {title}",
        "{track} - {title}", "{track}. {title}", "{artist} - {title}", "{track} {title}"
    )

    private val TOKEN = Regex("""\{[a-z]+\}""")
    private val SPACES = Regex("""\s+""")

    private val NameToken.field: SongField
        get() = when (this) {
            NameToken.TRACK -> SongField.TRACK
            NameToken.TITLE -> SongField.TITLE
            NameToken.ARTIST -> SongField.ARTIST
            NameToken.ALBUM -> SongField.ALBUM
            NameToken.YEAR -> SongField.YEAR
            NameToken.GENRE -> SongField.GENRE
        }

    /** Empty if the name is not like that. */
    fun read(pattern: String, fileName: String): Map<SongField, String> {
        val tokens = TOKEN.findAll(pattern).toList().map { found -> NameToken.entries.find { it.code == found.value } ?: return emptyMap() }
        val between = TOKEN.split(pattern)
        val regex = buildString {
            append("^")
            between.forEachIndexed { index, text ->
                append(textOf(text, isAfterNumber = tokens.getOrNull(index - 1) == NameToken.TRACK))
                tokens.getOrNull(index)?.let { append(valueOf(it)) }
            }
            append("$")
        }
        val match = Regex(regex).find(clean(fileName)) ?: return emptyMap()
        return tokens.mapIndexed { index, token -> token.field to match.groupValues[index + 1].trim() }
            .filter { it.second.isNotEmpty() }
            .associate { (field, value) -> field to if (field == SongField.TRACK) value.trimStart('0').ifEmpty { "0" } else value }
    }

    fun guess(fileName: String): Map<SongField, String> = PATTERNS.firstNotNullOfOrNull { pattern -> read(pattern, fileName).takeIf { it.isNotEmpty() } }.orEmpty()

    private fun clean(fileName: String): String {
        val name = fileName.substringBeforeLast('.')
        return SPACES.replace(if (' ' in name) name else name.replace('_', ' '), " ").trim()
    }

    /** With any spaces, or none next to a sign. */
    private fun textOf(text: String, isAfterNumber: Boolean): String {
        val sign = text.trim()
        return when {
            text.isEmpty() -> ""
            sign.isEmpty() -> "\\s+"
            sign == "-" && isAfterNumber -> "\\s*[-–—]\\s*"
            // A dash without spaces can be part of a name
            sign == "-" -> "\\s+[-–—]\\s+"
            else -> "\\s*" + Regex.escape(sign) + "\\s*"
        }
    }

    private fun valueOf(token: NameToken) = when (token) {
        NameToken.TRACK -> "(\\d{1,3})"
        NameToken.YEAR -> "(\\d{4})"
        NameToken.TITLE -> "(.+)"
        else -> "(.+?)"
    }
}

package com.jehutyx.apps.xpidermetal.data.lyrics

import com.jehutyx.apps.xpidermetal.core.model.LyricsKind
import com.jehutyx.apps.xpidermetal.core.util.LrcParser

/** Null for what the file doesn't have, or has several times: Android has its own way of joining those. */
data class TagNames(
    val title: String? = null,
    val artist: String? = null,
    val album: String? = null,
    val year: Int? = null
) {
    companion object {
        private val YEAR = Regex("""\d{4}""")

        fun of(title: List<String>, artist: List<String>, album: List<String>, date: List<String>) = TagNames(
            title = only(title),
            artist = only(artist),
            album = only(album),
            year = date.firstNotNullOfOrNull { YEAR.find(it) }?.value?.toInt()?.takeIf { it > 0 }
        )

        private fun only(values: List<String>) = values.map { it.trim() }.filter { it.isNotEmpty() }.distinct().singleOrNull()
    }
}

data class EmbeddedTagInfo(
    val lyrics: LyricsKind = LyricsKind.NONE,
    val replayGainTrackDb: Float? = null,
    val replayGainAlbumDb: Float? = null,
    val names: TagNames = TagNames()
) {
    companion object {
        private val DECIMAL_REGEX = Regex("""[+-]?\d+(?:[.,]\d+)?""")

        // R128 tags target -23 LUFS and ReplayGain -18 LUFS (RFC 7845, section 5.2.1)
        private const val R128_TO_REPLAY_GAIN_DB = 5f

        fun of(
            lyrics: String?,
            fields: List<Pair<String, String>>,
            names: TagNames = TagNames()
        ): EmbeddedTagInfo = EmbeddedTagInfo(
            lyrics = when {
                lyrics.isNullOrBlank() -> LyricsKind.NONE
                LrcParser.isSynced(lyrics) -> LyricsKind.SYNCED
                else -> LyricsKind.PLAIN
            },
            replayGainTrackDb = gain(fields, "TRACK"),
            replayGainAlbumDb = gain(fields, "ALBUM"),
            names = names
        )

        private fun gain(fields: List<Pair<String, String>>, scope: String): Float? {
            fun value(name: String) = fields.firstOrNull { it.first.equals(name, ignoreCase = true) }?.second

            return value("REPLAYGAIN_${scope}_GAIN")
                ?.let { DECIMAL_REGEX.find(it)?.value?.replace(',', '.')?.toFloatOrNull() }
                ?: value("R128_${scope}_GAIN")?.trim()?.toIntOrNull()?.let { it / 256f + R128_TO_REPLAY_GAIN_DB }
        }
    }
}

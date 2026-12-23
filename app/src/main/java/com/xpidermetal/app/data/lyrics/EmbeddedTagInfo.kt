package com.xpidermetal.app.data.lyrics

import com.xpidermetal.app.core.model.LyricsKind
import com.xpidermetal.app.core.util.LrcParser

data class EmbeddedTagInfo(
    val lyrics: LyricsKind = LyricsKind.NONE,
    val replayGainTrackDb: Float? = null,
    val replayGainAlbumDb: Float? = null
) {
    companion object {
        private val DECIMAL_REGEX = Regex("""[+-]?\d+(?:[.,]\d+)?""")

        // R128 tags target -23 LUFS and ReplayGain -18 LUFS (RFC 7845, section 5.2.1)
        private const val R128_TO_REPLAY_GAIN_DB = 5f

        fun of(lyrics: String?, fields: List<Pair<String, String>>): EmbeddedTagInfo = EmbeddedTagInfo(
            lyrics = when {
                lyrics.isNullOrBlank() -> LyricsKind.NONE
                LrcParser.isSynced(lyrics) -> LyricsKind.SYNCED
                else -> LyricsKind.PLAIN
            },
            replayGainTrackDb = gain(fields, "TRACK"),
            replayGainAlbumDb = gain(fields, "ALBUM")
        )

        private fun gain(fields: List<Pair<String, String>>, scope: String): Float? {
            fun value(name: String) = fields.firstOrNull { it.first.equals(name, ignoreCase = true) }?.second

            return value("REPLAYGAIN_${scope}_GAIN")
                ?.let { DECIMAL_REGEX.find(it)?.value?.replace(',', '.')?.toFloatOrNull() }
                ?: value("R128_${scope}_GAIN")?.trim()?.toIntOrNull()?.let { it / 256f + R128_TO_REPLAY_GAIN_DB }
        }
    }
}

package com.jehutyx.apps.xpidermetal.core.model

import androidx.annotation.StringRes
import com.jehutyx.apps.xpidermetal.R
import kotlinx.serialization.Serializable

/** [nameRes] is only set where the name is not a brand and has to be translated. */
enum class LyricsSourceType(val displayName: String, @StringRes val nameRes: Int? = null) {
    LRCLIB("LRCLIB"),
    NETEASE("NetEase"),
    KUGOU("Kugou"),
    MUSIXMATCH("Musixmatch"),
    GENIUS_API("Genius API"),
    GENIUS_WEB("Genius"),
    METAL_ARCHIVES("Metal-Archives"),
    DARK_LYRICS("DarkLyrics"),
    AZ_LYRICS("AZLyrics"),
    CUSTOM_WEB("Web"),
    WEB_BROWSER("Web browser", R.string.source_web_browser),
    LOCAL_LRC(".lrc file", R.string.source_local_lrc),
    EMBEDDED_TAG("Embedded tag", R.string.source_embedded),
    JELLYFIN("Jellyfin")
}

enum class LyricsSaveTarget {
    LRC_FILE,
    EMBED_AUDIO,
    BOTH
}

data class LyricsCandidate(
    val id: String,
    val source: LyricsSourceType,
    val sourceLabel: String = source.displayName,
    val title: String,
    val artist: String,
    val album: String = "",
    val durationSec: Int? = null,
    val syncedLyrics: String? = null,
    val plainLyrics: String? = null,
    val sourceUrl: String? = null,
    val matchScore: Int = 0,
    /** False when [title] and [artist] just echo the search, so they prove nothing about the match. */
    val isMatchVerifiable: Boolean = true
) {
    val isSynced: Boolean
        get() = !syncedLyrics.isNullOrBlank()

    val bestContent: String
        get() = syncedLyrics?.takeIf { it.isNotBlank() } ?: plainLyrics.orEmpty()
}

data class LrcWord(
    val timestampMs: Long,
    val text: String
)

data class LrcLine(
    val timestampMs: Long,
    val text: String,
    val words: List<LrcWord> = emptyList()
) {
    val isEnhanced: Boolean
        get() = words.isNotEmpty()
}

data class ParsedLyrics(
    val lines: List<LrcLine>,
    val isSynced: Boolean,
    val rawText: String,
    val source: LyricsSourceType
) {
    val isEnhanced: Boolean
        get() = lines.any { it.isEnhanced }
}

@Serializable
data class ScraperSiteConfig(
    val id: String,
    val name: String,
    val searchUrlTemplate: String, // Supports {artist}, {title}, {query}
    val lyricsCssSelector: String = "",
    val enabled: Boolean = true,
    val isBuiltIn: Boolean = false
) {
    companion object {
        val Defaults: List<ScraperSiteConfig> = listOf(
            ScraperSiteConfig(
                id = "metal_archives",
                name = "Encyclopaedia Metallum",
                searchUrlTemplate = "https://www.metal-archives.com/search?searchString={query}&type=song_title",
                lyricsCssSelector = "body",
                enabled = true,
                isBuiltIn = true
            ),
            ScraperSiteConfig(
                id = "genius",
                name = "Genius",
                searchUrlTemplate = "https://genius.com/search?q={query}",
                lyricsCssSelector = "[data-lyrics-container='true']",
                enabled = true,
                isBuiltIn = true
            ),
            ScraperSiteConfig(
                id = "darklyrics",
                name = "DarkLyrics",
                searchUrlTemplate = "http://www.darklyrics.com/search?q={query}",
                lyricsCssSelector = ".lyrics",
                enabled = true,
                isBuiltIn = true
            ),
            ScraperSiteConfig(
                id = "azlyrics",
                name = "AZLyrics",
                searchUrlTemplate = "https://search.azlyrics.com/search.php?q={query}",
                lyricsCssSelector = "div.ringtone ~ div:not([class]):not([id])",
                enabled = true,
                isBuiltIn = true
            )
        )
    }
}

data class LyricsSettings(
    val musixmatchApiKey: String = "",
    val geniusAccessToken: String = "",
    val writeId3SyltFrame: Boolean = false,
    val saveTarget: LyricsSaveTarget = LyricsSaveTarget.BOTH,
    val enableHeadlessScraperByDefault: Boolean = true,
    val scraperSites: List<ScraperSiteConfig> = ScraperSiteConfig.Defaults,
    /** Whether the user is asked which ones to keep when several lyrics match a song. */
    val letsChoose: Boolean = true
)

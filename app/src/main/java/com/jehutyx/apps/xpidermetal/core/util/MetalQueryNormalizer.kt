package com.jehutyx.apps.xpidermetal.core.util

import java.text.Normalizer
import kotlin.math.abs

data class NormalizedSearchQuery(
    val originalTitle: String,
    val originalArtist: String,
    val originalAlbum: String,
    val cleanTitle: String,
    val cleanArtist: String,
    val cleanAlbum: String,
    val asciiTitle: String,
    val asciiArtist: String,
    val durationSec: Int
)

/**
 * Cleans and normalizes track metadata common in Metal/Rock/Pop/Rap libraries:
 * remasters, bonus tracks, demos, live tags, featuring tags, track number prefixes,
 * and diacritics/umlauts (Motörhead, Mötley Crüe, Ø, Æ, etc.).
 */
object MetalQueryNormalizer {

    private val TRACK_PREFIX_REGEX = Regex("""^\s*\d{1,3}\s*[-._)]\s+""")
    private val EDITION_BRACKETS_REGEX = Regex(
        """\s*[\[(][^)\]]*(remaster|remastered|bonus|deluxe|anniversary|edition|demo|live|reissue|explicit|clean|radio edit|version|mono|stereo|single|album|instrumental|acoustic|re-recorded|re-recording|mix|session|\d{4})[^)\]]*[\])]""",
        RegexOption.IGNORE_CASE
    )
    private val TRAILING_REMASTER_REGEX = Regex(
        """\s*[-–—]\s*(remaster(ed)?(\s+\d{4})?|live.*|demo.*|bonus track.*|radio edit|\d{4}\s+remaster.*)$""",
        RegexOption.IGNORE_CASE
    )
    // Needs a space or bracket before it, or "Left Hand Path" and "Daft Punk" lose everything after "ft "
    private val FEAT_REGEX = Regex(
        """(?:\s+|\s*[\[(]\s*)(feat\.?|ft\.?|featuring)\s+[^)\]]+[\])]?""",
        RegexOption.IGNORE_CASE
    )
    private val ARTIST_SEPARATOR_REGEX = Regex("""[,;/&+、]|\s+(?:and|with|vs\.?|x)\s+""", RegexOption.IGNORE_CASE)
    private val MULTI_SPACE_REGEX = Regex("""\s+""")
    private val COMBINING_MARKS_REGEX = Regex("""\p{InCombiningDiacriticalMarks}+""")

    fun normalize(
        title: String,
        artist: String,
        album: String = "",
        durationMs: Long = 0L
    ): NormalizedSearchQuery {
        val cleanTitle = cleanTrackTitle(title)
        val cleanArtist = cleanArtistName(artist)
        val cleanAlbum = cleanAlbumName(album)

        return NormalizedSearchQuery(
            originalTitle = title.trim(),
            originalArtist = artist.trim(),
            originalAlbum = album.trim(),
            cleanTitle = cleanTitle,
            cleanArtist = cleanArtist,
            cleanAlbum = cleanAlbum,
            asciiTitle = foldDiacritics(cleanTitle),
            asciiArtist = foldDiacritics(cleanArtist),
            durationSec = (durationMs / 1000L).toInt().coerceAtLeast(0)
        )
    }

    fun cleanTrackTitle(raw: String): String {
        var s = raw.trim()
        s = TRACK_PREFIX_REGEX.replace(s, "")
        s = EDITION_BRACKETS_REGEX.replace(s, "")
        s = FEAT_REGEX.replace(s, "")
        s = TRAILING_REMASTER_REGEX.replace(s, "")
        return MULTI_SPACE_REGEX.replace(s, " ").trim().ifEmpty { raw.trim() }
    }

    fun cleanArtistName(raw: String): String {
        var s = raw.trim()
        s = FEAT_REGEX.replace(s, "")
        // Handle multi-artist tags separated by ";" or "/" (common in splits/collabs)
        if (s.contains(';')) {
            s = s.substringBefore(';').trim()
        }
        return MULTI_SPACE_REGEX.replace(s, " ").trim().ifEmpty { raw.trim() }
    }

    fun cleanAlbumName(raw: String): String {
        var s = EDITION_BRACKETS_REGEX.replace(raw.trim(), "")
        s = TRAILING_REMASTER_REGEX.replace(s, "")
        return MULTI_SPACE_REGEX.replace(s, " ").trim()
    }

    fun foldDiacritics(input: String): String {
        val replaced = input
            .replace("ø", "o").replace("Ø", "O")
            .replace("æ", "ae").replace("Æ", "Ae")
            .replace("œ", "oe").replace("Œ", "Oe")
            .replace("ß", "ss")
            .replace("ł", "l").replace("Ł", "L")
            .replace("đ", "d").replace("Đ", "D")
            .replace("þ", "th").replace("Þ", "Th")
        val normalized = Normalizer.normalize(replaced, Normalizer.Form.NFD)
        return COMBINING_MARKS_REGEX.replace(normalized, "")
    }

    /**
     * Scores a lyrics candidate against the normalized track query.
     * Enforces duration validation (±5s bonus, strong penalty for >15s drift) and prioritizes synced lyrics.
     */
    fun scoreCandidate(
        query: NormalizedSearchQuery,
        candidateTitle: String,
        candidateArtist: String,
        candidateDurationSec: Int?,
        isSynced: Boolean
    ): Int {
        var score = 0
        if (isSynced) score += 50

        val qTitle = foldDiacritics(query.cleanTitle).lowercase()
        val cTitle = foldDiacritics(cleanTrackTitle(candidateTitle)).lowercase()
        val qArtist = foldDiacritics(query.cleanArtist).lowercase()
        val cArtist = foldDiacritics(cleanArtistName(candidateArtist)).lowercase()

        score += when {
            cTitle == qTitle -> 40
            cTitle.contains(qTitle) || qTitle.contains(cTitle) -> 22
            else -> 0
        }

        score += when {
            cArtist == qArtist -> 35
            cArtist.contains(qArtist) || qArtist.contains(cArtist) -> 20
            else -> 0
        }

        if (query.durationSec > 0 && candidateDurationSec != null && candidateDurationSec > 0) {
            val diff = abs(query.durationSec - candidateDurationSec)
            score += when {
                diff <= 2 -> 30
                diff <= 5 -> 20
                diff <= 10 -> 5
                diff <= 20 -> -15
                else -> -35
            }
        }
        return score
    }

    /**
     * True when the candidate names the same song by the same artist. Used before saving without
     * asking the user, so it prefers missing a match over accepting a different song.
     */
    fun isSameSong(query: NormalizedSearchQuery, candidateTitle: String, candidateArtist: String): Boolean {
        val title = matchKey(cleanTrackTitle(candidateTitle))
        if (title.isEmpty() || title != matchKey(query.cleanTitle)) return false

        val wanted = artistKeys(query.originalArtist)
        return artistKeys(candidateArtist).any { it in wanted }
    }

    /** Same name, ignoring case, accents, punctuation and a leading "The". */
    fun isSameArtistName(a: String, b: String): Boolean =
        matchKey(cleanArtistName(a)).removePrefix("the ") == matchKey(cleanArtistName(b)).removePrefix("the ")

    /** Same album, ignoring also edition tags such as "(Remastered)". */
    fun isSameAlbum(a: String, b: String): Boolean =
        matchKey(cleanAlbumName(a)).let { it.isNotEmpty() && it == matchKey(cleanAlbumName(b)) }

    /** Equal for two spellings of the same title, see [isSameSong]. */
    internal fun titleKey(raw: String): String = matchKey(cleanTrackTitle(raw))

    internal fun albumKey(raw: String): String = matchKey(cleanAlbumName(raw).ifEmpty { raw })

    /** One for each artist named in [raw]; two spellings of an artist share at least one. */
    internal fun artistKeys(raw: String): Set<String> {
        val clean = cleanArtistName(raw)
        return (listOf(raw, clean) + ARTIST_SEPARATOR_REGEX.split(raw).map(::cleanArtistName))
            .map { matchKey(it).removePrefix("the ") }
            .filterTo(mutableSetOf()) { it.isNotEmpty() }
    }

    /** Lowercase words without accents or punctuation; symbol-only names are kept as they are. */
    private fun matchKey(raw: String): String {
        val folded = foldDiacritics(raw).lowercase().replace("&", " and ").replace(Regex("""['’`]"""), "")
        val words = folded.map { if (it.isLetterOrDigit()) it else ' ' }.joinToString("")
        return MULTI_SPACE_REGEX.replace(words, " ").trim().ifEmpty { raw.trim() }
    }

    fun isWithinDurationTolerance(expectedSec: Int, candidateSec: Int?, toleranceSec: Int = 5): Boolean {
        if (expectedSec <= 0 || candidateSec == null || candidateSec <= 0) return true
        return abs(expectedSec - candidateSec) <= toleranceSec
    }
}

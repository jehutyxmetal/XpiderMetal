package com.jehutyx.apps.xpidermetal.core.util

import com.jehutyx.apps.xpidermetal.data.tags.SongField

/** What a song should have to be recognized. [field] is null for the cover. */
enum class MissingInfo(val field: SongField?) {
    TITLE(SongField.TITLE),
    ARTIST(SongField.ARTIST),
    ALBUM(SongField.ALBUM),
    COVER(null),
    YEAR(SongField.YEAR),
    TRACK(SongField.TRACK),
    GENRE(SongField.GENRE);

    companion object {
        private val NOTHING = setOf("", "<unknown>", "unknown", "unknown artist", "unknown album", "unknown title", "unknown genre")

        /** @param tags what the file itself says, and not what Android makes up for what it lacks */
        fun of(tags: Map<SongField, String>, hasCover: Boolean): Set<MissingInfo> = entries.filterTo(LinkedHashSet()) { info ->
            if (info.field == null) !hasCover else valueOf(tags, info.field) == null
        }

        /** Null if it says nothing. */
        fun valueOf(tags: Map<SongField, String>, field: SongField): String? {
            val text = tags[field].orEmpty().trim()
            val isNothing = text.lowercase() in NOTHING || field.isNumber && text.takeWhile(Char::isDigit).all { it == '0' }
            return text.takeUnless { isNothing }
        }
    }
}

/** What is known of a song to look for it, from its tags or else from the name of its file and its folders. */
data class SongClue(
    val title: String,
    val artists: List<String>,
    val album: String?,
    val durationSec: Int,
    /** Whether the song says whose it is, and it isn't a guess. */
    val isArtistKnown: Boolean = false
) {
    companion object {
        private val NUMBER = Regex("""^\s*\d{1,3}(?:\s*[._)\-]+\s*|\s+(?=\D))""")
        private val YEAR = Regex("""\(?\[?\b(19|20)\d{2}\b\)?]?""")
        private val DASH = Regex("""\s+[-–—]\s+""")
        private val PLACES = setOf("music", "download", "downloads", "musica", "música", "songs", "audio", "mp3", "albums", "sdcard", "documents")

        fun of(tags: Map<SongField, String>, fileName: String, folderPath: String, durationMs: Long): SongClue {
            val name = fileName.substringBeforeLast('.').replace('_', ' ')
            val parts = DASH.split(NUMBER.replace(name, "")).map { NUMBER.replace(it, "").trim() }.filter { it.isNotEmpty() }
            val inFolders = folderPath.split('/').filter { it.isNotBlank() && it.lowercase() !in PLACES }
                // The folder of an album comes last, and that of its artist before
                .flatMap { folder -> DASH.split(folder).map { YEAR.replace(it, "").trim() } }.filter { it.length > 1 }
            val artist = MissingInfo.valueOf(tags, SongField.ARTIST)
            return SongClue(
                title = MissingInfo.valueOf(tags, SongField.TITLE) ?: parts.lastOrNull() ?: name.trim(),
                artists = if (artist != null) listOf(artist) else {
                    (listOfNotNull(parts.firstOrNull()?.takeIf { parts.size > 1 }) + inFolders).distinctBy { it.lowercase() }
                },
                album = MissingInfo.valueOf(tags, SongField.ALBUM),
                durationSec = (durationMs / 1000).toInt(),
                isArtistKnown = artist != null
            )
        }
    }
}

/** One of the songs that a server knows. */
data class SongMatch(
    val title: String,
    val artist: String,
    val album: String,
    val durationSec: Int,
    val coverUrl: String,
    val thumbnailUrl: String,
    val year: String = "",
    val track: String = "",
    val genre: String = "",
    /** To ask the server for the rest. */
    val songId: String = "",
    val albumId: String = "",
    val albumArtist: String = "",
    val disc: String = "",
    val label: String = "",
    val bpm: String = ""
) {
    enum class Certainty { NONE, MAYBE, SURE }

    /** Prefers to miss one rather than to give a song the information of another. */
    fun certainty(clue: SongClue): Certainty {
        if (MetalQueryNormalizer.titleKey(title).let { it.isEmpty() || it != MetalQueryNormalizer.titleKey(clue.title) }) return Certainty.NONE
        if (clue.durationSec <= 0 || kotlin.math.abs(durationSec - clue.durationSec) > SAME_LENGTH_SEC) return Certainty.NONE
        val names = MetalQueryNormalizer.artistKeys(artist)
        val isSameArtist = clue.artists.any { known -> MetalQueryNormalizer.artistKeys(known).any { it in names } }
        return when {
            !isSameArtist -> if (clue.isArtistKnown) Certainty.NONE else Certainty.MAYBE
            OTHER_TAKE.containsMatchIn(title) != OTHER_TAKE.containsMatchIn(clue.title) -> Certainty.MAYBE
            else -> Certainty.SURE
        }
    }

    /** Its year is that of the new edition, and not that of the music. */
    val isRemaster: Boolean get() = REMASTER in title.lowercase() || REMASTER in album.lowercase()

    /** With the names that it had at first. */
    fun withoutRemaster(): SongMatch = copy(title = original(title), album = original(album))

    fun isOfAlbum(clue: SongClue): Boolean = clue.album == null || MetalQueryNormalizer.isSameAlbum(album, clue.album)

    /** Only what the song lacks. The year, the number and the cover of another album would be wrong. */
    fun fill(missing: Set<MissingInfo>, clue: SongClue): Map<SongField, String> {
        val isSameAlbum = isOfAlbum(clue)
        return missing.mapNotNull { info ->
            val value = when (info) {
                MissingInfo.TITLE -> title
                MissingInfo.ARTIST -> artist
                MissingInfo.ALBUM -> album
                MissingInfo.GENRE -> genre
                MissingInfo.YEAR -> year.takeIf { isSameAlbum }
                MissingInfo.TRACK -> track.takeIf { isSameAlbum }
                MissingInfo.COVER -> null
            }
            info.field?.let { field -> value?.takeIf { it.isNotBlank() }?.let { field to it } }
        }.toMap()
    }

    /** All that it says, for a song that the user chose. Without what it doesn't know. */
    fun allFields(): Map<SongField, String> = mapOf(
        SongField.TITLE to title, SongField.ARTIST to artist, SongField.ALBUM to album, SongField.ALBUM_ARTIST to albumArtist,
        SongField.YEAR to year, SongField.TRACK to track, SongField.GENRE to genre, SongField.DISC to disc,
        SongField.LABEL to label, SongField.BPM to bpm
    ).filterValues { it.isNotBlank() }

    companion object {
        private const val SAME_LENGTH_SEC = 5
        private const val REMASTER = "remaster"
        private val REMASTER_NOTE = Regex("""\s*[(\[][^()\[\]]*remaster[^()\[\]]*[)\]]|\s+[-–—]\s+[^-–—]*remaster.*$""", RegexOption.IGNORE_CASE)
        private val OTHER_TAKE = Regex("""\b(live|demo|acoustic|instrumental|re-?recorded|karaoke|cover)\b""", RegexOption.IGNORE_CASE)

        private fun original(name: String): String = REMASTER_NOTE.replace(name, "").trim().ifEmpty { name }

        /** The sites say "Metal" of a song that already has "Atmospheric Black Metal". */
        fun isLessExact(field: SongField, found: String, current: String?): Boolean =
            field == SongField.GENRE && current != null && current.contains(found, ignoreCase = true)

        /** For the user to choose from: those with that name and of that artist first, and then the ones that last the same. */
        fun ranked(matches: List<SongMatch>, artist: String, title: String, durationSec: Int): List<SongMatch> {
            val artists = MetalQueryNormalizer.artistKeys(artist)
            val name = MetalQueryNormalizer.titleKey(title)
            return matches
                .distinctBy { listOf(MetalQueryNormalizer.titleKey(it.title), MetalQueryNormalizer.albumKey(it.album), it.artist.lowercase()) }
                .sortedWith(
                    compareByDescending<SongMatch> { match -> MetalQueryNormalizer.artistKeys(match.artist).any { it in artists } }
                        .thenByDescending { MetalQueryNormalizer.titleKey(it.title) == name }
                        .thenBy { OTHER_TAKE.containsMatchIn(it.title) != OTHER_TAKE.containsMatchIn(title) }
                        .thenBy { if (durationSec <= 0 || it.durationSec <= 0) 0 else kotlin.math.abs(it.durationSec - durationSec) / SAME_LENGTH_SEC }
                )
        }

        /** The surest one, and among those the one of the same album. */
        fun best(matches: List<SongMatch>, clue: SongClue): Pair<SongMatch, Certainty>? =
            matches.map { it to it.certainty(clue) }.filter { it.second != Certainty.NONE }
                .maxWithOrNull(
                    compareBy<Pair<SongMatch, Certainty>> { it.second }.thenBy { it.first.isOfAlbum(clue) }
                        .thenBy { -kotlin.math.abs(it.first.durationSec - clue.durationSec) }
                )
    }
}

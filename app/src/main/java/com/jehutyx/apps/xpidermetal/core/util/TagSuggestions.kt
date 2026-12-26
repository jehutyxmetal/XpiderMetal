package com.jehutyx.apps.xpidermetal.core.util

import com.jehutyx.apps.xpidermetal.core.model.Track
import com.jehutyx.apps.xpidermetal.data.tags.SongField

/** What the library already has for a tag that is being written, so that the same name is always written the same. */
class TagSuggestions(private val tracks: List<Track>) {
    private val artists by lazy { ranked { it.artist } }
    private val genres by lazy { ranked { it.genre } }

    /** Those that begin like [fields] says go first, and never the one that is already written. */
    fun of(field: SongField, fields: Map<SongField, String>): List<String> {
        val written = fields[field].orEmpty()
        val options = when (field) {
            SongField.ARTIST, SongField.ALBUM_ARTIST -> artists
            SongField.GENRE -> genres
            SongField.ALBUM -> albumsOf(fields[SongField.ARTIST].orEmpty())
            else -> return emptyList()
        }
        val wanted = keyOf(written)
        // Before anything is written, only the albums of the artist are of any use
        if (wanted.isEmpty() && field != SongField.ALBUM) return emptyList()
        val (starting, others) = options.filter { it != written.trim() }.map { it to keyOf(it) }
            .filter { (_, key) -> wanted in key }
            .partition { (_, key) -> key.startsWith(wanted) }
        val inWords = others.filter { (_, key) -> " $wanted" in key }
        return (starting + inWords).map { it.first }.take(MAX)
    }

    /** What the songs of that album have in common, for the tags that are still blank. */
    fun ofAlbum(album: String, fields: Map<SongField, String>): Map<SongField, String> {
        val artist = keyOf(fields[SongField.ARTIST].orEmpty())
        val songs = tracks.filter { it.album == album && (artist.isEmpty() || keyOf(it.artist) == artist) }
        fun common(value: (Track) -> String) = songs.map(value).filter { it.isNotBlank() }.distinct().singleOrNull()
        return listOfNotNull(
            common { it.year.takeIf { year -> year > 0 }?.toString().orEmpty() }?.let { SongField.YEAR to it },
            common { it.genre }?.let { SongField.GENRE to it },
            common { it.artist }?.let { SongField.ARTIST to it }
        ).filter { (field, _) -> fields[field].isNullOrBlank() }.toMap()
    }

    private fun albumsOf(artist: String): List<String> {
        val key = keyOf(artist)
        return ranked(if (key.isEmpty()) tracks else tracks.filter { keyOf(it.artist) == key }.ifEmpty { tracks }) { it.album }
    }

    /** The most common one first. */
    private fun ranked(from: List<Track> = tracks, value: (Track) -> String): List<String> =
        from.map { value(it).trim() }.filter { it.isNotEmpty() && it.lowercase() !in UNKNOWN }.groupingBy { it }.eachCount()
            .entries.sortedByDescending { it.value }.map { it.key }

    private fun keyOf(text: String) = MetalQueryNormalizer.foldDiacritics(text).lowercase().trim()

    private companion object {
        const val MAX = 6
        val UNKNOWN = setOf(
            "<unknown>", "unknown", "unknown artist", "unknown album", "unknown genre", "no genre",
            "artista desconocido", "álbum desconocido", "sin género"
        )
    }
}

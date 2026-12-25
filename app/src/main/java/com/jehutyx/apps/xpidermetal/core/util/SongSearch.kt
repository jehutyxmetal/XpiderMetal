package com.jehutyx.apps.xpidermetal.core.util

import com.jehutyx.apps.xpidermetal.core.model.Track
import java.text.Normalizer

/** Finds songs by words of their title, artist or album, in any order and without caring about accents. */
class SongSearch(tracks: List<Track>) {
    private class Entry(val track: Track, val title: String, val all: String)

    private val entries = tracks.map { track ->
        val title = plain(track.title)
        Entry(track, title, "$title ${plain(track.artist)} ${plain(track.album)}")
    }

    /** First those whose title begins with what was written, then those that have it in the title. */
    fun find(query: String, limit: Int = 100): List<Track> {
        val text = plain(query).trim()
        if (text.isEmpty()) return emptyList()
        val words = text.split(' ').filter { it.isNotEmpty() }
        return entries
            .filter { entry -> words.all { it in entry.all } }
            .sortedBy { entry ->
                when {
                    entry.title.startsWith(text) -> 0
                    words.all { it in entry.title } -> 1
                    else -> 2
                }
            }
            .take(limit)
            .map { it.track }
    }

    private companion object {
        val MARKS = Regex("""\p{Mn}+""")

        fun plain(text: String) = Normalizer.normalize(text, Normalizer.Form.NFD).replace(MARKS, "").lowercase()
    }
}

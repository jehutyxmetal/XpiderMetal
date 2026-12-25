package com.jehutyx.apps.xpidermetal.core.util

import com.jehutyx.apps.xpidermetal.core.model.Track

data class ArtistPlays(val name: String, val playCount: Int, val coverUri: String?)

data class ListeningStats(
    val totalPlays: Int = 0,
    val playedSongs: Int = 0,
    val playedArtists: Int = 0,
    /** With how many times each one was played, the most played first. */
    val topTracks: List<Pair<Track, Int>> = emptyList(),
    val topArtists: List<ArtistPlays> = emptyList(),
    val neverPlayed: List<Track> = emptyList()
) {
    companion object {
        private const val TOP = 20

        /**
         * [tracks] is the library and [playCounts] goes by track id. A song that is on the phone and in
         * Jellyfin can have been played as either of them: [localIds] has the one on the phone by the other.
         */
        fun of(tracks: List<Track>, playCounts: Map<Long, Int>, localIds: Map<Long, Long>): ListeningStats {
            val bySong = HashMap<Long, Int>()
            playCounts.forEach { (id, count) -> bySong.merge(localIds[id] ?: id, count, Int::plus) }
            fun countOf(track: Track) = bySong[localIds[track.id] ?: track.id] ?: 0

            val (played, never) = tracks.partition { countOf(it) > 0 }
            val ranked = played.map { it to countOf(it) }.sortedByDescending { it.second }
            val artists = ranked.groupBy { it.first.artist }.map { (name, songs) ->
                ArtistPlays(name, songs.sumOf { it.second }, songs.firstNotNullOfOrNull { it.first.albumArtUri })
            }.sortedByDescending { it.playCount }
            return ListeningStats(
                totalPlays = ranked.sumOf { it.second },
                playedSongs = ranked.size,
                playedArtists = artists.size,
                topTracks = ranked.take(TOP),
                topArtists = artists.take(TOP),
                neverPlayed = never
            )
        }
    }
}

package com.jehutyx.apps.xpidermetal.core.util

import com.jehutyx.apps.xpidermetal.core.model.Track

enum class MoveProblem {
    /** It is already there with that name. */
    UNCHANGED,
    /** Another song has, or is going to have, the same name in the same folder. */
    NAME_TAKEN,
    MISSING_TAGS
}

/** Where a song goes. With a [problem] it stays as it is. */
data class FileMove(
    val track: Track,
    val folderPath: String = track.folderPath,
    val fileName: String = track.fileName,
    val problem: MoveProblem? = null
) {
    val isFolderChange: Boolean get() = folderPath != track.folderPath
}

/** Decides names and folders without touching anything, so they can be reviewed first. */
object FileMovePlanner {

    /** [library] has all the songs of the phone, to not take the name of another one. */
    fun rename(tracks: List<Track>, pattern: String, library: List<Track>, unknown: Set<String> = emptySet()): List<FileMove> =
        withoutCollisions(
            tracks.map { track ->
                FileNamePattern.fileName(pattern, track, unknown)?.let { FileMove(track, fileName = it) }
                    ?: FileMove(track, problem = MoveProblem.MISSING_TAGS)
            },
            library
        )

    /**
     * To `root/artist/year album`. The songs of an album that share a folder stay together, even when
     * each one has its own guests as the artist.
     *
     * @param albumArtists by the id of the song, for those that have one.
     * @param unknown the names given to songs without an artist or album.
     */
    fun restructure(
        tracks: List<Track>,
        root: String,
        albumArtists: Map<Long, String>,
        unknown: Set<String>,
        variousArtists: String,
        library: List<Track>
    ): List<FileMove> = withoutCollisions(
        tracks.groupBy { it.folderPath to it.album.lowercase() }.values.flatMap { group ->
            val album = group.first().album
            val artist = artistOf(group, albumArtists, unknown, variousArtists)
            if (artist == null || album.isBlank() || album in unknown) {
                return@flatMap group.map { FileMove(it, problem = MoveProblem.MISSING_TAGS) }
            }
            val year = mostCommon(group.map { it.year }.filter { it > 0 })
            val folder = listOf(
                root,
                UploadPaths.cleanName(artist),
                UploadPaths.cleanName(listOfNotNull(year, album).joinToString(" "))
            ).filter { it.isNotEmpty() }.joinToString("/")
            group.map { FileMove(it, folderPath = folder) }
        },
        library
    )

    private fun artistOf(group: List<Track>, albumArtists: Map<Long, String>, unknown: Set<String>, variousArtists: String): String? {
        mostCommon(group.mapNotNull { albumArtists[it.id]?.takeIf(String::isNotBlank) })?.let { return it }
        val artists = group.map { it.artist }.filter { it.isNotBlank() && it !in unknown }
        val main = mostCommon(artists) ?: return null
        return if (artists.count { it == main } * 2 >= group.size) main else variousArtists
    }

    private fun <T> mostCommon(values: List<T>): T? =
        values.groupingBy { it }.eachCount().maxByOrNull { it.value }?.key

    private fun withoutCollisions(moves: List<FileMove>, library: List<Track>): List<FileMove> {
        fun keyOf(folder: String, name: String) = "$folder/$name".lowercase()
        // Also the names of those that are going to change: nothing says which one goes first
        val owners = HashMap<String, Long>()
        (library + moves.map { it.track }).forEach { owners[keyOf(it.folderPath, it.fileName)] = it.id }
        return moves.map { move ->
            if (move.problem != null) return@map move
            if (move.folderPath == move.track.folderPath && move.fileName == move.track.fileName) {
                return@map move.copy(problem = MoveProblem.UNCHANGED)
            }
            val owner = owners.getOrPut(keyOf(move.folderPath, move.fileName)) { move.track.id }
            if (owner == move.track.id) move else move.copy(problem = MoveProblem.NAME_TAKEN)
        }.map { if (it.problem == null) it else it.copy(folderPath = it.track.folderPath, fileName = it.track.fileName) }
    }
}

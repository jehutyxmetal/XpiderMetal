package com.jehutyx.apps.xpidermetal.data.download

import com.jehutyx.apps.xpidermetal.core.model.AudioFormat
import com.jehutyx.apps.xpidermetal.core.model.Track
import com.jehutyx.apps.xpidermetal.core.util.JellyfinMedia
import com.jehutyx.apps.xpidermetal.core.util.UploadPaths
import com.jehutyx.apps.xpidermetal.data.jellyfin.JellyfinSong

/** Where a song of the server is saved. [name] has no extension: the server says it when it sends the file. */
data class DownloadTarget(val folder: String, val name: String, val format: AudioFormat, val song: JellyfinSong) {

    companion object {
        /** `Music/Jellyfin/artist/year album`. The [songs] of an album share a folder, whatever each one says. */
        fun of(songs: List<JellyfinSong>, tracks: Map<String, Track>, unknownArtist: String, unknownAlbum: String): Map<String, DownloadTarget> =
            songs.groupBy { it.albumId ?: it.id }.values.flatMap { album ->
                val artist = mostCommon(album.mapNotNull { it.albumArtist?.ifBlank { null } })
                    ?: mostCommon(album.mapNotNull { song -> song.artists?.firstOrNull { it.isNotBlank() } })
                    ?: unknownArtist
                val year = mostCommon(album.mapNotNull { song -> song.year?.takeIf { it > 0 } })
                val title = album.firstNotNullOfOrNull { it.album?.ifBlank { null } } ?: unknownAlbum
                val folder = listOf(
                    JellyfinMedia.DOWNLOAD_FOLDER,
                    UploadPaths.cleanName(artist),
                    UploadPaths.cleanName(listOfNotNull(year, title).joinToString(" "))
                ).joinToString("/")
                album.map { song ->
                    val container = song.files?.firstOrNull()?.container ?: song.container
                    song.id to DownloadTarget(folder, nameOf(song, tracks[song.id]), JellyfinMedia.formatOf(container), song.copy(year = song.year?.takeIf { it > 0 } ?: year))
                }
            }.toMap()

        /** As in "03. Title", or "2-03. Title" in the second disc. */
        private fun nameOf(song: JellyfinSong, track: Track?): String {
            val number = song.trackNumber?.takeIf { it > 0 }?.toString()?.padStart(2, '0')
            val disc = song.disc?.takeIf { it > 1 && number != null }
            val title = song.name?.ifBlank { null } ?: track?.title.orEmpty()
            return UploadPaths.cleanName((disc?.let { "$it-" }.orEmpty()) + number?.let { "$it. " }.orEmpty() + title)
        }

        private fun <T> mostCommon(values: List<T>): T? = values.groupingBy { it }.eachCount().maxByOrNull { it.value }?.key

        private val FILE_NAME = Regex("""filename="?[^";]*\.([A-Za-z0-9]{2,5})"?""")

        /** That of the original file, which the kind of container doesn't always tell (.ogg or .opus). */
        fun extensionOf(contentDisposition: String?, format: AudioFormat): String =
            contentDisposition?.let { FILE_NAME.find(it) }?.groupValues?.get(1)?.lowercase()
                ?.takeIf { JellyfinMedia.formatOf(it).isKnown }
                ?: format.name.lowercase()
    }
}

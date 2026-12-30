package com.jehutyx.apps.xpidermetal.core.model

data class Album(
    val id: Long,
    val name: String,
    val artist: String,
    val albumArtUri: String?,
    val year: Int,
    val trackCount: Int,
    val syncedCount: Int,
    /** Songs that are certainly in Jellyfin. */
    val jellyfinCount: Int = 0,
    /** Those of them that are not on the phone. */
    val remoteCount: Int = 0,
    val isFavorite: Boolean = false
)

data class Artist(
    val name: String,
    val albumCount: Int,
    val trackCount: Int,
    val sampleArtUri: String?,
    val isFavorite: Boolean = false
)

data class Genre(
    val name: String,
    val trackCount: Int
)

data class FolderItem(
    val path: String,
    val displayName: String,
    val trackCount: Int,
    val hasSafWriteAccess: Boolean,
    val coverUri: String? = null
)

data class Playlist(
    val id: Long,
    val name: String,
    val createdAtMs: Long,
    val trackCount: Int,
    /** The one that Metal Hero fills. It can't be deleted. */
    val isOfGames: Boolean = false
)

data class HistoryEntry(
    val id: Long,
    val trackId: Long,
    val playedAtMs: Long
)

data class SafFolder(
    val treeUri: String,
    val displayName: String,
    val relativePathHint: String,
    val addedAtMs: Long
) {
    /** Not chosen by the user: it is there because the app can reach all the files. */
    val isFullAccess: Boolean get() = treeUri.startsWith("file:")
}

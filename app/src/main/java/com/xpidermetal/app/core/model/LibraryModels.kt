package com.xpidermetal.app.core.model

data class Album(
    val id: Long,
    val name: String,
    val artist: String,
    val albumArtUri: String?,
    val year: Int,
    val trackCount: Int,
    val syncedCount: Int
)

data class Artist(
    val name: String,
    val albumCount: Int,
    val trackCount: Int,
    val sampleArtUri: String?
)

data class Genre(
    val name: String,
    val trackCount: Int
)

data class FolderItem(
    val path: String,
    val displayName: String,
    val trackCount: Int,
    val hasSafWriteAccess: Boolean
)

data class Playlist(
    val id: Long,
    val name: String,
    val createdAtMs: Long,
    val trackCount: Int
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
)

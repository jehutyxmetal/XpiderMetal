package com.jehutyx.apps.xpidermetal.core.model

import com.jehutyx.apps.xpidermetal.core.util.JellyfinMedia

enum class AudioFormat(val displayLabel: String) {
    MP3("MP3"),
    FLAC("FLAC"),
    M4A("M4A"),
    OGG("OGG"),
    OPUS("OPUS"),
    UNKNOWN("AUDIO");

    val isKnown: Boolean
        get() = this != UNKNOWN

    val isLossless: Boolean
        get() = this == FLAC
}

enum class LyricsKind {
    NONE,
    PLAIN,
    SYNCED
}

enum class LyricsStatus {
    NONE,
    PLAIN_EMBEDDED,
    PLAIN_LRC,
    SYNCED_EMBEDDED,
    SYNCED_LRC,
    BOTH_SYNCED;

    val hasAnyLyrics: Boolean
        get() = this != NONE

    val isSynced: Boolean
        get() = this == SYNCED_EMBEDDED || this == SYNCED_LRC || this == BOTH_SYNCED

    val isPlainOnly: Boolean
        get() = this == PLAIN_EMBEDDED || this == PLAIN_LRC

    val hasLrcFile: Boolean
        get() = this == PLAIN_LRC || this == SYNCED_LRC || this == BOTH_SYNCED

    val hasEmbeddedLyrics: Boolean
        get() = this == PLAIN_EMBEDDED || this == SYNCED_EMBEDDED || this == BOTH_SYNCED

    companion object {
        fun of(lrc: LyricsKind, embedded: LyricsKind): LyricsStatus = when {
            lrc == LyricsKind.SYNCED && embedded == LyricsKind.SYNCED -> BOTH_SYNCED
            lrc == LyricsKind.SYNCED -> SYNCED_LRC
            embedded == LyricsKind.SYNCED -> SYNCED_EMBEDDED
            lrc == LyricsKind.PLAIN -> PLAIN_LRC
            embedded == LyricsKind.PLAIN -> PLAIN_EMBEDDED
            else -> NONE
        }
    }
}

data class Track(
    val id: Long,
    val contentUri: String,
    val title: String,
    val artist: String,
    val album: String,
    val albumId: Long,
    val albumArtUri: String?,
    val genre: String,
    val durationMs: Long,
    val trackNumber: Int,
    val year: Int,
    val folderPath: String,
    val fileName: String,
    val format: AudioFormat,
    val bitrateKbps: Int,
    val sizeBytes: Long,
    val dateAddedSec: Long,
    val lyricsStatus: LyricsStatus = LyricsStatus.NONE,
    val lrcFileUri: String? = null,
    val replayGainTrackDb: Float? = null,
    val replayGainAlbumDb: Float? = null,
    val isFavorite: Boolean = false,
    val jellyfin: JellyfinMatch = JellyfinMatch.NONE
) {
    /** Known from Jellyfin and not from a file of this phone. */
    val isRemote: Boolean get() = id < 0

    /** Plays through the network. False for a remote song that is also on the phone. */
    val isStreamed: Boolean get() = JellyfinMedia.isRemote(contentUri)

    /** Saved on this phone by the app, known by its folder. */
    val isDownloaded: Boolean get() = !isStreamed && JellyfinMedia.isDownload(folderPath)

    val isInJellyfin: Boolean get() = isRemote || jellyfin == JellyfinMatch.SAME
}

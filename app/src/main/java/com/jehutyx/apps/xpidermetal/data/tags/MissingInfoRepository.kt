package com.jehutyx.apps.xpidermetal.data.tags

import com.jehutyx.apps.xpidermetal.core.util.MetalQueryNormalizer
import com.jehutyx.apps.xpidermetal.core.model.Track
import com.jehutyx.apps.xpidermetal.core.util.MissingInfo
import com.jehutyx.apps.xpidermetal.core.util.SongClue
import com.jehutyx.apps.xpidermetal.core.util.SongMatch
import com.jehutyx.apps.xpidermetal.data.scanner.MediaFileIndex
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

data class IncompleteSong(val track: Track, val missing: Set<MissingInfo>, val clue: SongClue)

/** What was found for a song, to be written only if the user wants it. */
data class FoundInfo(
    val title: String,
    val artist: String,
    val isSure: Boolean,
    /** Only what the song lacks. */
    val fields: Map<SongField, String>,
    /** Null if it already has a cover, or none was found. */
    val coverUrl: String?,
    val thumbnailUrl: String?
) {
    val infos: List<MissingInfo> get() = MissingInfo.entries.filter { if (it.field == null) coverUrl != null else it.field in fields }
}

/** @property info null if nothing was found that the song lacks */
data class InfoSearch(val info: FoundInfo?, val hasFailed: Boolean = false)

/** Finds the songs of the phone that lack tags or a cover, and what they lack. */
@Singleton
class MissingInfoRepository @Inject constructor(
    private val tagHandler: SongTagHandler,
    private val mediaIndex: MediaFileIndex,
    private val infoSource: SongInfoSource,
    private val coverSource: CoverSource
) {
    /** Reads the files themselves. Those that can't be read are left out: nothing could be written in them either. */
    suspend fun incomplete(tracks: List<Track>, onProgress: (Int) -> Unit = {}): List<IncompleteSong> = withContext(Dispatchers.IO) {
        val paths = mediaIndex.paths(tracks.map { it.id })
        tracks.mapIndexedNotNull { index, track ->
            ensureActive()
            if (index % PROGRESS_STEP == 0) onProgress(index)
            val file = paths[track.id]?.let(::File) ?: return@mapIndexedNotNull null
            val (tags, hasCover) = runCatching { tagHandler.readWithCover(file, track.format) }.getOrNull() ?: return@mapIndexedNotNull null
            val missing = MissingInfo.of(tags, hasCover)
            if (missing.isEmpty()) null else {
                IncompleteSong(track, missing, SongClue.of(tags, track.fileName, track.folderPath, track.durationMs))
            }
        }
    }

    suspend fun search(song: IncompleteSong): InfoSearch {
        val answer = infoSource.find(song.clue)
        val match = answer.match
        val fields = match?.fill(song.missing, song.clue).orEmpty()
        var cover: Pair<String, String>? = null
        if (MissingInfo.COVER in song.missing) {
            cover = match?.takeIf { it.isOfAlbum(song.clue) && it.coverUrl.isNotEmpty() }?.let { it.coverUrl to it.thumbnailUrl }
                ?: coverOfAlbum(song.clue)
        }
        if (fields.isEmpty() && cover == null) return InfoSearch(null, answer.hasFailed)
        return InfoSearch(
            FoundInfo(
                title = match?.title ?: song.clue.title,
                artist = match?.artist ?: song.clue.artists.firstOrNull().orEmpty(),
                isSure = match == null || answer.certainty == SongMatch.Certainty.SURE,
                fields = fields,
                coverUrl = cover?.first,
                thumbnailUrl = cover?.second
            )
        )
    }

    /** For a song that the servers know from another album, or don't know at all. */
    private suspend fun coverOfAlbum(clue: SongClue): Pair<String, String>? {
        val album = clue.album ?: return null
        val artist = clue.artists.firstOrNull() ?: return null
        return coverSource.search(artist, album)?.find { found ->
            MetalQueryNormalizer.isSameAlbum(found.album, album) && MetalQueryNormalizer.isSameArtistName(found.artist, artist)
        }?.let { it.imageUrl to it.thumbnailUrl }
    }

    private companion object {
        const val PROGRESS_STEP = 10
    }
}

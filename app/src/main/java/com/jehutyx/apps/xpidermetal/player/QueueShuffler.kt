package com.jehutyx.apps.xpidermetal.player

import com.jehutyx.apps.xpidermetal.core.model.ShuffleMethod
import com.jehutyx.apps.xpidermetal.core.model.Track
import com.jehutyx.apps.xpidermetal.core.util.ShuffleSong
import com.jehutyx.apps.xpidermetal.core.util.SongShuffler
import com.jehutyx.apps.xpidermetal.data.prefs.AppSettingsRepository
import com.jehutyx.apps.xpidermetal.data.repository.LibraryRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/** Shuffles songs in the way that the user has chosen. */
@Singleton
class QueueShuffler @Inject constructor(
    private val libraryRepository: LibraryRepository,
    private val settingsRepository: AppSettingsRepository
) {
    /** See [SongShuffler.order]. */
    suspend fun order(ids: List<Long>, current: Int): IntArray {
        val method = settingsRepository.shuffleMethod.first()
        val heard = heardFor(method)
        // The first two only look at the ids
        val needsDetails = method != ShuffleMethod.ROUNDS && method != ShuffleMethod.RANDOM
        val tracks = if (needsDetails) libraryRepository.getTracksByIds(ids.distinct()).associateBy { it.id } else emptyMap()
        val songs = songsOf(method, ids, tracks)
        return withContext(Dispatchers.Default) { SongShuffler.order(method, songs, current, heard) }
    }

    suspend fun firstIndex(tracks: List<Track>, avoid: Long?): Int {
        val method = settingsRepository.shuffleMethod.first()
        val heard = heardFor(method)
        val songs = songsOf(method, tracks.map { it.id }, tracks.associateBy { it.id })
        return withContext(Dispatchers.Default) { SongShuffler.firstIndex(method, songs, avoid, heard) }
    }

    private suspend fun heardFor(method: ShuffleMethod): Set<Long> =
        if (method == ShuffleMethod.ROUNDS) libraryRepository.getHeardInShuffleRound() else emptySet()

    private suspend fun songsOf(method: ShuffleMethod, ids: List<Long>, tracks: Map<Long, Track>): List<ShuffleSong> {
        val needsCounts = method == ShuffleMethod.LEAST_PLAYED || method == ShuffleMethod.FAVORITES
        val counts = if (needsCounts) libraryRepository.getPlayCounts(ids) else emptyMap()
        return ids.map { id ->
            val track = tracks[id] ?: return@map ShuffleSong(id)
            ShuffleSong(id, track.artist, track.albumId, track.trackNumber, counts[id] ?: 0, track.isFavorite)
        }
    }
}

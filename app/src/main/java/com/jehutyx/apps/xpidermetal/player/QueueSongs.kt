package com.jehutyx.apps.xpidermetal.player

import com.jehutyx.apps.xpidermetal.core.model.Track

/**
 * The songs of the queue that are known. The player can also have others, for example one that has just been deleted,
 * so the place of a song here may not be the one it has in the player.
 */
internal class QueueSongs private constructor(private val ids: List<Long?>, val tracks: List<Track>, private val playerIndices: List<Int>) {
    private val indices = playerIndices.withIndex().associate { (index, playerIndex) -> playerIndex to index }

    /** -1 if it isn't known. */
    fun indexOf(playerIndex: Int): Int = indices[playerIndex] ?: -1

    fun playerIndexOf(index: Int): Int? = playerIndices.getOrNull(index)

    /** The same order, from places in the player to places in [tracks]. */
    fun orderOf(playerOrder: List<Int>): List<Int> = if (tracks.size == ids.size) playerOrder else playerOrder.mapNotNull(indices::get)

    /** With what is known now. The songs that are no longer in [tracksById] stay as they were. */
    fun updatedWith(tracksById: Map<Long, Track>): QueueSongs {
        val before = tracks.associateBy { it.id }
        return of(ids) { tracksById[it] ?: before[it] }
    }

    companion object {
        /** [ids] as they are in the player, null for what is not a song of the library. */
        fun of(ids: List<Long?>, trackOf: (Long) -> Track?): QueueSongs {
            val tracks = ArrayList<Track>(ids.size)
            val playerIndices = ArrayList<Int>(ids.size)
            ids.forEachIndexed { playerIndex, id ->
                val track = id?.let(trackOf) ?: return@forEachIndexed
                tracks += track
                playerIndices += playerIndex
            }
            return QueueSongs(ids, tracks, playerIndices)
        }
    }
}

package com.jehutyx.apps.xpidermetal.core.util

import kotlin.random.Random

/**
 * Shuffles in rounds, like dealing a deck: what hasn't come up in the current round goes first, and
 * the rest only after it. Within each part every order is equally likely.
 *
 * The round outlives the queue and the app, so starting a new shuffle doesn't favor the same songs.
 */
object FairShuffle {
    /**
     * The order in which to play [ids], as indices into it.
     *
     * @param current index that is already playing and stays first, or -1
     * @param heard ids that already came up in this round
     */
    fun order(ids: List<Long>, current: Int, heard: Set<Long>, random: Random = Random.Default): IntArray {
        val (old, fresh) = ids.indices.filter { it != current }.partition { ids[it] in heard }
        val start = if (current in ids.indices) listOf(current) else emptyList()
        return (start + fresh.shuffled(random) + old.shuffled(random)).toIntArray()
    }

    /** Where to start playing [ids]; never [avoid], what is playing now, if there is anything else. */
    fun firstIndex(ids: List<Long>, avoid: Long?, heard: Set<Long>, random: Random = Random.Default): Int {
        val order = order(ids, current = -1, heard = heard, random = random)
        return order.firstOrNull { ids[it] != avoid } ?: order.first()
    }
}

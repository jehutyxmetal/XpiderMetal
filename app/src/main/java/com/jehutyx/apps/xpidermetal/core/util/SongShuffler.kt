package com.jehutyx.apps.xpidermetal.core.util

import com.jehutyx.apps.xpidermetal.core.model.ShuffleMethod
import kotlin.math.ln
import kotlin.random.Random

/** What the shuffle has to know of a song. */
data class ShuffleSong(
    val id: Long,
    val artist: String = "",
    val albumId: Long = id,
    val trackNumber: Int = 0,
    val playCount: Int = 0,
    val isFavorite: Boolean = false
)

/** The orders of [ShuffleMethod]. Each one has every song once. */
object SongShuffler {
    /**
     * The order in which to play [songs], as indices into it.
     *
     * @param current index that is already playing and stays first, or -1
     * @param heard ids that already came up in this round, only for [ShuffleMethod.ROUNDS]
     */
    fun order(
        method: ShuffleMethod,
        songs: List<ShuffleSong>,
        current: Int,
        heard: Set<Long> = emptySet(),
        random: Random = Random.Default
    ): IntArray {
        val first = songs.getOrNull(current)
        val others = songs.indices.filter { it != current }
        val rest = when (method) {
            ShuffleMethod.ROUNDS -> return FairShuffle.order(songs.map { it.id }, current, heard, random)
            ShuffleMethod.RANDOM -> others.shuffled(random)
            ShuffleMethod.SPREAD_ARTISTS -> spreadArtists(songs, others, first?.artist, random)
            ShuffleMethod.ALBUMS -> wholeAlbums(songs, others, first, random)
            ShuffleMethod.LEAST_PLAYED -> others.shuffled(random).sortedBy { songs[it].playCount }
            ShuffleMethod.FAVORITES -> favoritesFirst(songs, others, random)
        }
        return (if (first != null) listOf(current) + rest else rest).toIntArray()
    }

    /** Where to start; never [avoid], what is playing now, if there is anything else. */
    fun firstIndex(method: ShuffleMethod, songs: List<ShuffleSong>, avoid: Long?, heard: Set<Long>, random: Random = Random.Default): Int {
        val order = order(method, songs, current = -1, heard = heard, random = random)
        val avoided = songs.find { it.id == avoid }
        // An album begins with its first song, so the whole album is left for later
        if (method == ShuffleMethod.ALBUMS && avoided != null) {
            order.firstOrNull { songs[it].albumId != avoided.albumId }?.let { return it }
        }
        return order.firstOrNull { songs[it].id != avoid } ?: order.first()
    }

    /**
     * Picks an artist each time, never the last one, and as likely as the songs that it has left. One that has more than
     * half of what is left goes now: later there would not be enough songs to put in between.
     */
    private fun spreadArtists(songs: List<ShuffleSong>, indices: List<Int>, playing: String?, random: Random): List<Int> {
        val queues = indices.shuffled(random).groupBy { songs[it].artist.lowercase() }
        val names = queues.keys.toList()
        val pending = queues.values.map { ArrayDeque(it) }
        val left = IntArray(pending.size) { pending[it].size }
        var last = playing?.let { names.indexOf(it.lowercase()) } ?: -1
        var total = indices.size
        val result = ArrayList<Int>(total)
        while (total > 0) {
            val most = left.indices.maxBy { left[it] }
            val available = total - if (last >= 0) left[last] else 0
            val chosen = when {
                available == 0 -> last
                most != last && left[most] * 2 > total -> most
                else -> {
                    var ticket = random.nextInt(available)
                    left.indices.first { artist ->
                        if (artist == last) return@first false
                        ticket -= left[artist]
                        ticket < 0
                    }
                }
            }
            result += pending[chosen].removeFirst()
            left[chosen]--
            total--
            last = chosen
        }
        return result
    }

    /** The album that is playing goes on, and what was before the current song in it is left for the end. */
    private fun wholeAlbums(songs: List<ShuffleSong>, indices: List<Int>, playing: ShuffleSong?, random: Random): List<Int> {
        // Without a number, the songs stay in the order in which they came
        val albums = indices.groupBy { songs[it].albumId }.mapValues { (_, album) -> album.sortedBy { songs[it].trackNumber } }
        val (next, before) = albums[playing?.albumId].orEmpty().partition { songs[it].trackNumber >= playing!!.trackNumber }
        val others = albums.keys.filter { it != playing?.albumId }.shuffled(random)
        return next + others.flatMap { albums.getValue(it) } + before
    }

    /** A draw in which each song has a weight: the higher it is, the sooner it tends to come up. */
    private fun favoritesFirst(songs: List<ShuffleSong>, indices: List<Int>, random: Random): List<Int> =
        indices.map { index ->
            val song = songs[index]
            val weight = 1.0 + (if (song.isFavorite) FAVORITE_WEIGHT else 0.0) + ln(1.0 + song.playCount)
            index to -ln(1.0 - random.nextDouble()) / weight
        }.sortedBy { it.second }.map { it.first }

    private const val FAVORITE_WEIGHT = 6.0
}

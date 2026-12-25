package com.jehutyx.apps.xpidermetal.core.model

/** In which order the songs come up while shuffling. */
enum class ShuffleMethod {
    /** Nothing comes up again until everything else has. */
    ROUNDS,

    /** Like dice, without remembering anything. */
    RANDOM,

    /** The same artist never twice in a row, if there are others left. */
    SPREAD_ARTISTS,

    /** Whole albums in any order, with their songs as they are in the album. */
    ALBUMS,

    /** Those that have been played the least go first. */
    LEAST_PLAYED,

    /** The favorites and the most played tend to go first. */
    FAVORITES
}

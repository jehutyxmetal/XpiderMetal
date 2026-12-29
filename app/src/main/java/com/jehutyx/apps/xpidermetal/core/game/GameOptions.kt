package com.jehutyx.apps.xpidermetal.core.game

/** What the buttons of the game, and its notes, look like. */
enum class TapShape { BAR, ROUND, SQUARE, DIAMOND }

/** @property heightDp of a [TapShape.BAR]. The others are as wide as they fit */
enum class TapSize(val heightDp: Int) { NORMAL(32), LARGE(60), HUGE(92) }

/** Where a finger counts. */
enum class TapArea {
    /** Anywhere over its button, from the top of the neck. */
    LANE,

    /** Only on the button, or very near. Touching somewhere else is not a mistake. */
    BUTTON
}

/** How the user likes to play. [breaksNotes] is whether the ones that are touched fall to pieces. */
data class GameOptions(
    val instrument: GameInstrument = GameInstrument.ALL,
    val shape: TapShape = TapShape.BAR,
    val size: TapSize = TapSize.LARGE,
    val area: TapArea = TapArea.LANE,
    val breaksNotes: Boolean = true
)

package com.jehutyx.apps.xpidermetal.core.game

/** What a record was played with. Now it is always the whole song, but before a single instrument could be chosen. */
enum class GameInstrument {
    ALL, GUITAR, BASS, DRUMS, VOICE,

    /** What sounds over them, such as keyboards. */
    OTHERS;

    /** The name that a level has in the records. The one of the whole song has nothing else, as before there were instruments. */
    fun recordOf(level: GameLevel): String = if (this == ALL) level.name else "${level.name}/$name"

    companion object {
        /** Null for something that this version doesn't know. */
        fun ofRecord(name: String): Pair<GameLevel, GameInstrument>? {
            val level = GameLevel.entries.find { it.name == name.substringBefore('/') } ?: return null
            val instrument = if ('/' in name) GameInstrument.entries.find { it.name == name.substringAfter('/') } ?: return null else ALL
            return level to instrument
        }
    }
}

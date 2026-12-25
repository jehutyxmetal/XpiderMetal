package com.jehutyx.apps.xpidermetal.core.model

enum class HeadsetKind { BLUETOOTH, WIRED }

/** What several presses in a row of the button of the headset do. */
enum class HeadsetAction { NEXT, PREVIOUS, FORWARD, REWIND, SHUFFLE, FAVORITE, NONE }

/** Headphones, Bluetooth and speakers. */
data class HeadsetSettings(
    val pauseOnDisconnect: Boolean = true,
    val resumeOnBluetooth: Boolean = false,
    val resumeOnWired: Boolean = false,
    /** Not when it was the user who paused. */
    val resumeOnlyAfterDisconnect: Boolean = false,
    /** Some devices send "play" by themselves as they connect. Zero to obey them. */
    val ignorePlaySeconds: Int = 0,
    val doublePress: HeadsetAction = HeadsetAction.NEXT,
    val triplePress: HeadsetAction = HeadsetAction.PREVIOUS
) {
    val resumesOnConnect: Boolean get() = resumeOnBluetooth || resumeOnWired

    fun shouldResume(kind: HeadsetKind, wasPausedByDisconnect: Boolean): Boolean {
        val isWanted = when (kind) {
            HeadsetKind.BLUETOOTH -> resumeOnBluetooth
            HeadsetKind.WIRED -> resumeOnWired
        }
        return isWanted && (wasPausedByDisconnect || !resumeOnlyAfterDisconnect)
    }

    /** [elapsedMs] is null if nothing has been connected. */
    fun isUnwantedPlay(elapsedMs: Long?): Boolean = elapsedMs != null && elapsedMs < ignorePlaySeconds * 1_000L

    companion object {
        val IGNORE_PLAY_OPTIONS = listOf(0, 3, 5, 10, 20)
    }
}

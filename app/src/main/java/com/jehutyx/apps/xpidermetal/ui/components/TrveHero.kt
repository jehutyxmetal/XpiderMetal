package com.jehutyx.apps.xpidermetal.ui.components

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import com.jehutyx.apps.xpidermetal.BuildConfig
import com.jehutyx.apps.xpidermetal.core.model.Track
import com.jehutyx.apps.xpidermetal.player.PlayerController
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

/** Xpider Metal Trve Hero, the game that plays the songs of this app and is an app of its own. */
object TrveHero {
    /** Where it is downloaded from. */
    const val PAGE = "https://github.com/jehutyxmetal/XpiderMetalTrveHero"

    /** The game knows it too: it can't change. */
    private const val PLAY_SONG = "com.jehutyx.apps.trvehero.action.PLAY_SONG"
    private const val APP = "com.jehutyx.apps.trvehero"

    /** A test build opens the one of the game first. */
    private val APPS = if (BuildConfig.DEBUG) listOf("$APP.debug", APP) else listOf(APP)

    /** To open [track] in it. Null if it is not installed, or if the song is only in the server, where it can't read it. */
    fun intentFor(context: Context, track: Track): Intent? {
        if (track.isStreamed) return null
        return APPS.map { Intent(PLAY_SONG).setPackage(it).setDataAndType(Uri.parse(track.contentUri), "audio/*") }
            .firstOrNull { it.resolveActivity(context.packageManager) != null }
            // In its own place among the recent apps, and over what it had open
            ?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
    }

    /** To open it without a song. Null if it is not installed. */
    fun intentFor(context: Context): Intent? = APPS.firstNotNullOfOrNull(context.packageManager::getLaunchIntentForPackage)

    /** Stops the music first: with it, the floating window of the player would stay over the buttons of the game. */
    suspend fun open(context: Context, intent: Intent, player: PlayerController) {
        player.pause()
        withTimeoutOrNull(PAUSE_MS) { player.state.first { !it.isPlaying } }
        // Until Android knows that the window is not wanted any more
        delay(SETTLE_MS)
        try {
            context.startActivity(intent)
        } catch (e: ActivityNotFoundException) {
            Log.w("TrveHero", "It was just removed", e)
        }
    }

    private const val PAUSE_MS = 1_000L
    private const val SETTLE_MS = 50L
}

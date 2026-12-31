package com.jehutyx.apps.xpidermetal.widget

import android.content.Context
import android.util.Log
import androidx.core.content.pm.ShortcutManagerCompat
import com.jehutyx.apps.xpidermetal.R

/** The shortcuts of the games that the app had. They stay in the home screen until somebody turns them off. */
object OldShortcuts {
    private val IDS = listOf("game_metal_hero", "game_puzzle")

    fun remove(context: Context) {
        try {
            ShortcutManagerCompat.removeAllDynamicShortcuts(context)
            // Those that the user put in the home screen can't be taken from there, but they say why they do nothing
            ShortcutManagerCompat.disableShortcuts(context, IDS, context.getString(R.string.shortcut_gone))
        } catch (e: IllegalStateException) {
            Log.w("OldShortcuts", "The phone is locked", e)
        }
    }
}

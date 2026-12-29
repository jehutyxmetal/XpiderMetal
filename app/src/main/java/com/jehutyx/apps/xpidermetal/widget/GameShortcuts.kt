package com.jehutyx.apps.xpidermetal.widget

import android.content.Context
import android.util.Log
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import com.jehutyx.apps.xpidermetal.R

/** A game that opens from the home screen of Android, without going through the app. The [id] is kept by the launcher: it can't change. */
enum class GameShortcut(val id: String, val screen: WidgetScreen.Kind, @StringRes val label: Int, @StringRes private val shortLabel: Int, @DrawableRes private val icon: Int) {
    METAL_HERO("game_metal_hero", WidgetScreen.Kind.METAL_HERO, R.string.game_title, R.string.game_title, R.mipmap.ic_shortcut_metal_hero),
    PUZZLE("game_puzzle", WidgetScreen.Kind.PUZZLE, R.string.puzzle_title, R.string.shortcuts_puzzle, R.mipmap.ic_shortcut_puzzle);

    private fun info(context: Context): ShortcutInfoCompat = ShortcutInfoCompat.Builder(context, id)
        // There is little room under an icon
        .setShortLabel(context.getString(shortLabel))
        .setLongLabel(context.getString(label))
        .setIcon(IconCompat.createWithResource(context, icon))
        .setIntent(WidgetScreen(screen).request(context))
        .build()

    /** Android asks the user where to put it. False if it can't be asked. */
    fun pin(context: Context): Boolean = try {
        ShortcutManagerCompat.requestPinShortcut(context, info(context), null)
    } catch (e: IllegalStateException) {
        // The app is not in front any more
        false
    }

    companion object {
        /** Some launchers don't have them. */
        fun canPin(context: Context): Boolean = ShortcutManagerCompat.isRequestPinShortcutSupported(context)

        /** Those that are shown by holding the icon of the app. Also gives those of the home screen their name in the language of now. */
        fun publish(context: Context) {
            try {
                ShortcutManagerCompat.setDynamicShortcuts(context, entries.map { it.info(context) })
            } catch (e: IllegalStateException) {
                Log.w("GameShortcuts", "The phone is locked", e)
            } catch (e: IllegalArgumentException) {
                Log.w("GameShortcuts", "The launcher has no room for them", e)
            }
        }
    }
}

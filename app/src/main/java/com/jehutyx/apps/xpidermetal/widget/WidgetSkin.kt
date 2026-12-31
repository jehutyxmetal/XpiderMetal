package com.jehutyx.apps.xpidermetal.widget

import android.content.Context
import android.content.res.ColorStateList
import android.os.Build
import android.widget.RemoteViews
import androidx.annotation.DrawableRes
import androidx.core.content.edit
import com.jehutyx.apps.xpidermetal.R

private const val WHITE = 0xFFFFFFFF.toInt()
private const val GRAY = 0xFFB4B4B4.toInt()
private const val LIGHT = 0xFFD1D5DB.toInt()
private const val TURQUOISE = 0xFF00F0FF.toInt()
private const val PEYOTE = 0xFFFF007F.toInt()
private const val SUN = 0xFFFFD700.toInt()
private const val GOLD = 0xFFE0B04A.toInt()

/**
 * Whether the widgets are drawn with the Huichol theme. It is written down, because they can be drawn before the settings are read.
 * A launcher keeps the views that it already has, so the usual colors have to be put back too.
 */
internal class WidgetSkin private constructor(private val isHuichol: Boolean) {

    private fun RemoteViews.background(id: Int, @DrawableRes usual: Int, @DrawableRes huichol: Int) =
        setInt(id, "setBackgroundResource", if (isHuichol) huichol else usual)

    private fun RemoteViews.text(id: Int, usual: Int, huichol: Int) = setTextColor(id, if (isHuichol) huichol else usual)

    /** Only for the white ones. */
    private fun RemoteViews.icon(id: Int, huichol: Int = TURQUOISE) = setInt(id, "setColorFilter", if (isHuichol) huichol else WHITE)

    fun paintSong(views: RemoteViews) = views.run {
        background(R.id.widget_root, R.drawable.widget_background, R.drawable.widget_background_huichol)
        text(R.id.widget_title, WHITE, SUN)
        text(R.id.widget_artist, GRAY, LIGHT)
        icon(R.id.widget_play)
        icon(R.id.widget_next)
    }

    fun paintDetails(views: RemoteViews) = views.run {
        icon(R.id.widget_previous)
        text(R.id.widget_position, GRAY, LIGHT)
        text(R.id.widget_duration, GRAY, LIGHT)
        // Before Android 12 the bar stays white
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            setColorStateList(R.id.widget_progress, "setProgressTintList", ColorStateList.valueOf(if (isHuichol) PEYOTE else WHITE))
        }
    }

    fun paintLyrics(views: RemoteViews) = views.run {
        background(R.id.lyrics_root, R.drawable.widget_background, R.drawable.widget_background_huichol)
        text(R.id.lyrics_song, GRAY, SUN)
        icon(R.id.lyrics_play)
        text(R.id.lyrics_now_0, WHITE, TURQUOISE)
        text(R.id.lyrics_now_1, WHITE, TURQUOISE)
        background(R.id.lyrics_search, R.drawable.widget_pill_white, R.drawable.widget_pill_huichol)
        background(R.id.lyrics_sync, R.drawable.widget_pill, R.drawable.widget_pill_line_huichol)
    }

    fun paintSurprise(views: RemoteViews) = views.run {
        background(R.id.surprise_root, R.drawable.widget_background, R.drawable.widget_background_huichol)
        text(R.id.surprise_title, GRAY, SUN)
        text(R.id.surprise_count, GRAY, LIGHT)
        icon(R.id.surprise_previous)
        icon(R.id.surprise_next)
        background(R.id.surprise_play, R.drawable.widget_pill_white, R.drawable.widget_pill_huichol)
    }

    /** The scenes of these ones stay as they are. */
    fun paintVis(views: RemoteViews) = views.run {
        background(R.id.vis_root, R.drawable.widget_vis_background, R.drawable.widget_background_huichol)
        text(R.id.vis_name, GOLD, SUN)
        background(R.id.vis_play, R.drawable.widget_pill_gold, R.drawable.widget_pill_huichol)
    }

    fun paintSleep(views: RemoteViews) = views.run {
        background(R.id.sleep_pages, R.drawable.widget_night_background, R.drawable.widget_night_background_huichol)
        listOf(R.id.sleep_less, R.id.sleep_more, R.id.sleep_mode, R.id.sleep_stop).forEach { background(it, R.drawable.widget_pill, R.drawable.widget_pill_line_huichol) }
        listOf(R.id.sleep_start, R.id.sleep_restart).forEach { background(it, R.drawable.widget_pill_full, R.drawable.widget_pill_huichol) }
    }

    fun paintSmallSleep(views: RemoteViews) = views.run {
        background(R.id.sleep_small, R.drawable.widget_night_background, R.drawable.widget_night_background_huichol)
        background(R.id.sleep_small_start, R.drawable.widget_pill_full, R.drawable.widget_pill_huichol)
        background(R.id.sleep_small_stop, R.drawable.widget_pill, R.drawable.widget_pill_line_huichol)
    }

    companion object {
        private const val KEY = "huichol"

        private fun saved(context: Context) = context.getSharedPreferences("widget_skin", Context.MODE_PRIVATE)

        fun of(context: Context) = WidgetSkin(saved(context).getBoolean(KEY, false))

        /** False if it already was so. */
        fun change(context: Context, isHuichol: Boolean): Boolean {
            if (saved(context).getBoolean(KEY, false) == isHuichol) return false
            saved(context).edit { putBoolean(KEY, isHuichol) }
            return true
        }
    }
}

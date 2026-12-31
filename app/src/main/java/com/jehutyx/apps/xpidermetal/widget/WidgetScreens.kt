package com.jehutyx.apps.xpidermetal.widget

import dagger.hilt.android.lifecycle.HiltViewModel
import androidx.lifecycle.ViewModel
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.jehutyx.apps.xpidermetal.MainActivity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/** The screen of the app that somebody asked for in a widget or in a notification. */
data class WidgetScreen(val kind: Kind, val trackId: Long = 0L) {
    enum class Kind { NOW_PLAYING, VIS, LYRICS_SEARCH, LYRICS_EDITOR, NEW_MUSIC }

    /** @param requestCode another one for those that must not take the place of the ones of the widgets */
    fun intent(context: Context, requestCode: Int = 25): PendingIntent = PendingIntent.getActivity(
        context, requestCode, request(context), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    fun request(context: Context): Intent = Intent(context, MainActivity::class.java).setAction(PREFIX + kind.name).putExtra(TRACK, trackId)
        .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)

    companion object {
        private const val PREFIX = "com.jehutyx.apps.xpidermetal.WIDGET_OPEN_"
        private const val TRACK = "track"

        /** Null if it is not from any of them. */
        fun of(intent: Intent): WidgetScreen? {
            val name = intent.action?.takeIf { it.startsWith(PREFIX) }?.removePrefix(PREFIX) ?: return null
            return Kind.entries.find { it.name == name }?.let { WidgetScreen(it, intent.getLongExtra(TRACK, 0L)) }
        }
    }
}

/** From the activity, which hears the touch, to the screens, which know how to go there. */
@Singleton
class WidgetScreens @Inject constructor() {
    private val _wanted = MutableStateFlow<WidgetScreen?>(null)
    val wanted: StateFlow<WidgetScreen?> = _wanted.asStateFlow()

    fun ask(screen: WidgetScreen) {
        _wanted.value = screen
    }

    fun onOpened() {
        _wanted.value = null
    }
}

@HiltViewModel
class WidgetScreensViewModel @Inject constructor(val screens: WidgetScreens) : ViewModel()

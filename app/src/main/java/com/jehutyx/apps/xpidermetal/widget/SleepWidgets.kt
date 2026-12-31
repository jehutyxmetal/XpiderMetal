package com.jehutyx.apps.xpidermetal.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import android.view.View
import android.widget.RemoteViews
import com.jehutyx.apps.xpidermetal.MainActivity
import com.jehutyx.apps.xpidermetal.R
import com.jehutyx.apps.xpidermetal.core.model.SleepSettings
import com.jehutyx.apps.xpidermetal.core.util.AppStrings
import com.jehutyx.apps.xpidermetal.data.prefs.AppSettingsRepository
import com.jehutyx.apps.xpidermetal.player.SleepNotice
import com.jehutyx.apps.xpidermetal.player.SleepNotification
import com.jehutyx.apps.xpidermetal.player.SleepNotificationReceiver
import com.jehutyx.apps.xpidermetal.player.SleepTimerManager
import com.jehutyx.apps.xpidermetal.player.SleepTimerState
import dagger.hilt.android.AndroidEntryPoint
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Draws the widgets of the sleep timer. While it is off, it shows and changes the same options as the app. While it runs,
 * the night moves by itself: it is an animated drawable, which needs nothing from the app. The small one only starts and stops it.
 */
@Singleton
class SleepWidgets @Inject constructor(
    @ApplicationContext private val context: Context,
    private val timer: SleepTimerManager,
    private val settingsRepository: AppSettingsRepository,
    private val strings: AppStrings
) {
    private val manager: AppWidgetManager? = AppWidgetManager.getInstance(context)

    /** Whether the night is on the widgets. Null until they are drawn: turning the page again would repeat its animation. */
    private var isNightShown: Boolean? = null

    /** Goes on for as long as the app is alive. */
    suspend fun watch() {
        var shown: Pair<SleepNotice?, SleepSettings>? = null
        combine(timer.state, settingsRepository.sleepSettings, ::Pair).collect { (state, settings) ->
            val notice = SleepNotice.of(state, System.currentTimeMillis())
            val last = shown
            // Android counts the time by itself
            val isSame = last != null && last.second == settings && if (notice == null) last.first == null else notice.isLike(last.first)
            if (isSame) return@collect
            shown = notice to settings
            draw(state, settings)
        }
    }

    suspend fun redraw() {
        isNightShown = null
        draw(timer.state.value, settingsRepository.sleepSettings.first())
    }

    suspend fun change(how: (SleepSettings) -> SleepSettings) =
        settingsRepository.setSleepSettings(how(settingsRepository.sleepSettings.first()))

    @Synchronized
    private fun draw(state: SleepTimerState, settings: SleepSettings) {
        drawSmall(state, settings)
        val ids = manager?.getAppWidgetIds(ComponentName(context, SleepWidget::class.java)) ?: return
        if (ids.isEmpty()) return
        val views = RemoteViews(context.packageName, R.layout.widget_sleep)
        WidgetSkin.of(context).paintSleep(views)
        drawOptions(views, settings)
        drawNight(views, state)
        // Turning the page is what plays the animation of coming in and out
        val isTurning = isNightShown != state.isActive
        if (isTurning) views.setDisplayedChild(R.id.sleep_pages, if (state.isActive) 1 else 0)
        isNightShown = state.isActive
        if (isTurning) manager.updateAppWidget(ids, views) else manager.partiallyUpdateAppWidget(ids, views)
    }

    private fun drawSmall(state: SleepTimerState, settings: SleepSettings) {
        val ids = manager?.getAppWidgetIds(ComponentName(context, SmallSleepWidget::class.java)) ?: return
        if (ids.isEmpty()) return
        val byTime = state.isActive && state.remainingMs > 0L
        val views = RemoteViews(context.packageName, R.layout.widget_sleep_small)
        WidgetSkin.of(context).paintSmallSleep(views)
        views.setViewVisibility(R.id.sleep_small_clock, if (byTime) View.VISIBLE else View.GONE)
        views.setViewVisibility(R.id.sleep_small_amount, if (byTime) View.GONE else View.VISIBLE)
        views.setChronometer(R.id.sleep_small_clock, SystemClock.elapsedRealtime() + state.remainingMs, null, byTime)
        views.setTextViewText(R.id.sleep_small_amount, if (state.isActive) strings.plural(R.plurals.songs, state.remainingTracks.coerceAtLeast(1)) else amountOf(settings))
        views.setTextViewText(R.id.sleep_small_start, strings.get(R.string.sleep_start))
        views.setTextViewText(R.id.sleep_small_stop, strings.get(R.string.sleep_notice_stop))
        views.setViewVisibility(R.id.sleep_small_start, if (state.isActive) View.GONE else View.VISIBLE)
        views.setViewVisibility(R.id.sleep_small_stop, if (state.isActive) View.VISIBLE else View.GONE)
        views.setOnClickPendingIntent(R.id.sleep_small_start, WidgetCommand.SLEEP.intent(context))
        views.setOnClickPendingIntent(R.id.sleep_small_stop, toTimer(SleepNotification.ACTION_STOP))
        views.setOnClickPendingIntent(R.id.sleep_small, openSleep())
        manager.updateAppWidget(ids, views)
    }

    private fun drawOptions(views: RemoteViews, settings: SleepSettings) {
        views.setTextViewText(R.id.sleep_amount, amountOf(settings))
        val ending = when {
            settings.bySongs -> R.string.widget_sleep_after_last
            settings.finishesSong -> R.string.sleep_finish_song
            else -> R.string.sleep_cut_song
        }
        views.setTextViewText(
            R.id.sleep_details,
            listOfNotNull(
                strings.get(ending),
                strings.get(R.string.sleep_volume_value, settings.volumePercent).takeIf { settings.changesVolume }
            ).joinToString(" · ")
        )
        views.setTextViewText(R.id.sleep_mode, strings.get(if (settings.bySongs) R.string.sleep_by_songs else R.string.sleep_by_time))
        views.setTextViewText(R.id.sleep_start, strings.get(R.string.sleep_start))
        val label = strings.get(if (settings.bySongs) R.string.tab_songs else R.string.minutes_label)
        views.setContentDescription(R.id.sleep_less, strings.get(R.string.less_of, label))
        views.setContentDescription(R.id.sleep_more, strings.get(R.string.more_of, label))
        views.setOnClickPendingIntent(R.id.sleep_mode, SleepWidget.send(context, SleepWidget.ACTION_MODE))
        views.setOnClickPendingIntent(R.id.sleep_less, SleepWidget.send(context, SleepWidget.ACTION_LESS))
        views.setOnClickPendingIntent(R.id.sleep_more, SleepWidget.send(context, SleepWidget.ACTION_MORE))
        views.setOnClickPendingIntent(R.id.sleep_start, WidgetCommand.SLEEP.intent(context))
        views.setOnClickPendingIntent(R.id.sleep_options, PlayerWidgets.openApp(context))
    }

    private fun amountOf(settings: SleepSettings): String {
        val hours = settings.minutes / 60
        val minutes = settings.minutes % 60
        return when {
            settings.bySongs -> strings.plural(R.plurals.songs, settings.songs)
            hours == 0 -> "$minutes min"
            minutes == 0 -> "$hours h"
            else -> "$hours h $minutes"
        }
    }

    private fun drawNight(views: RemoteViews, state: SleepTimerState) {
        val byTime = state.remainingMs > 0L
        views.setViewVisibility(R.id.sleep_clock, if (byTime) View.VISIBLE else View.GONE)
        views.setViewVisibility(R.id.sleep_songs, if (byTime) View.GONE else View.VISIBLE)
        views.setChronometer(R.id.sleep_clock, SystemClock.elapsedRealtime() + state.remainingMs, null, byTime)
        views.setTextViewText(R.id.sleep_songs, state.remainingTracks.toString())
        views.setTextViewText(
            R.id.sleep_left,
            when {
                byTime -> strings.get(R.string.sleep_time_left)
                state.stopsAfterThisTrack -> strings.get(R.string.sleep_after_this_song)
                else -> strings.plural(R.plurals.sleep_songs_left, state.remainingTracks)
            }
        )
        views.setTextViewText(R.id.sleep_stop, strings.get(R.string.sleep_notice_stop))
        views.setTextViewText(R.id.sleep_restart, strings.get(R.string.sleep_reset))
        views.setContentDescription(R.id.sleep_scene, strings.get(R.string.widget_sleep_scene))
        views.setOnClickPendingIntent(R.id.sleep_stop, toTimer(SleepNotification.ACTION_STOP))
        views.setOnClickPendingIntent(R.id.sleep_restart, toTimer(SleepNotification.ACTION_RESTART))
        views.setOnClickPendingIntent(R.id.sleep_night, openSleep())
    }

    private fun openSleep(): PendingIntent = PendingIntent.getActivity(
        context, 22,
        Intent(context, MainActivity::class.java).setAction(SleepNotification.ACTION_SHOW).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    )

    private fun toTimer(action: String): PendingIntent = PendingIntent.getBroadcast(
        context, 23, Intent(context, SleepNotificationReceiver::class.java).setAction(action), PendingIntent.FLAG_IMMUTABLE
    )
}

/** Goes into the sleep mode with the options of the app, and shows the night while it lasts. */
@AndroidEntryPoint
class SleepWidget : AppWidgetProvider() {
    @Inject lateinit var widgets: SleepWidgets

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        when (intent.action) {
            ACTION_MODE -> finishing { widgets.change { it.copy(bySongs = !it.bySongs) } }
            ACTION_LESS -> finishing { widgets.change(SleepSettings::shorter) }
            ACTION_MORE -> finishing { widgets.change(SleepSettings::longer) }
        }
    }

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = finishing { widgets.redraw() }

    internal companion object {
        const val ACTION_MODE = "com.jehutyx.apps.xpidermetal.SLEEP_MODE"
        const val ACTION_LESS = "com.jehutyx.apps.xpidermetal.SLEEP_LESS"
        const val ACTION_MORE = "com.jehutyx.apps.xpidermetal.SLEEP_MORE"

        fun send(context: Context, action: String): PendingIntent = PendingIntent.getBroadcast(
            context, 24, Intent(context, SleepWidget::class.java).setAction(action), PendingIntent.FLAG_IMMUTABLE
        )
    }
}

/** Only starts and stops the sleep mode, with the options of the app. */
@AndroidEntryPoint
class SmallSleepWidget : AppWidgetProvider() {
    @Inject lateinit var widgets: SleepWidgets

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = finishing { widgets.redraw() }
}

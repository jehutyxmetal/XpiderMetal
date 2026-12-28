package com.jehutyx.apps.xpidermetal.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.os.PowerManager
import android.os.SystemClock
import android.view.View
import android.widget.RemoteViews
import androidx.core.content.edit
import androidx.core.graphics.drawable.toBitmap
import coil.imageLoader
import coil.request.ImageRequest
import com.jehutyx.apps.xpidermetal.MainActivity
import com.jehutyx.apps.xpidermetal.R
import com.jehutyx.apps.xpidermetal.core.util.AppStrings
import com.jehutyx.apps.xpidermetal.core.util.DurationFormatter
import com.jehutyx.apps.xpidermetal.ui.components.appLogoCover
import dagger.hilt.android.AndroidEntryPoint
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject
import javax.inject.Singleton

/** What the widgets show of the player. */
data class WidgetSong(
    val title: String,
    val artist: String,
    val coverUri: String?,
    val durationMs: Long,
    val positionMs: Long,
    val isPlaying: Boolean,
    val isShuffled: Boolean,
    val isFavorite: Boolean,
    val isVis: Boolean
)

/** Draws the widgets of the player. The last song is written down, for when the app is not running. */
@Singleton
class PlayerWidgets @Inject constructor(@ApplicationContext private val context: Context, private val strings: AppStrings) {
    private val manager: AppWidgetManager? = AppWidgetManager.getInstance(context)
    private val power = context.getSystemService(PowerManager::class.java)
    private val saved = context.getSharedPreferences("player_widgets", Context.MODE_PRIVATE)
    private val drawing = Mutex()

    private val _songs = MutableStateFlow(load())

    /** What the player has now, or the last thing that it had. */
    val songs: StateFlow<WidgetSong?> = _songs.asStateFlow()
    private var song: WidgetSong? by _songs::value
    private var cover: Pair<String?, Bitmap>? = null

    /** Set by the player while it is alive, to draw what only it knows. */
    @Volatile
    var onAsked: (() -> Unit)? = null

    /** False if there is no player to answer. */
    fun askPlayer(): Boolean = onAsked?.let { it(); true } ?: false

    suspend fun show(new: WidgetSong) {
        song = new
        save(new)
        redraw()
    }

    suspend fun showStopped() {
        song = song?.copy(isPlaying = false)
        redraw()
    }

    /** Without waiting for a cover, for when the player is about to end. */
    fun showStoppedNow() {
        song = song?.copy(isPlaying = false)
        draw(cover?.takeIf { it.first == song?.coverUri }?.second)
    }

    suspend fun redraw() = drawing.withLock {
        if (idsOf(SimplePlayerWidget::class.java).isEmpty() && idsOf(AdvancedPlayerWidget::class.java).isEmpty()) return@withLock
        draw(coverOf(song?.coverUri))
    }

    /** The logo of the app if there is none. */
    suspend fun currentCover(): Bitmap = drawing.withLock { coverOf(song?.coverUri) }

    /** Only the bar: the clock goes on by itself. */
    fun showProgress(positionMs: Long, durationMs: Long) {
        if (durationMs <= 0L || !power.isInteractive) return
        val ids = idsOf(AdvancedPlayerWidget::class.java)
        if (ids.isEmpty()) return
        val views = RemoteViews(context.packageName, R.layout.widget_player_advanced)
        views.setProgressBar(R.id.widget_progress, PROGRESS_STEPS, stepOf(positionMs, durationMs), false)
        manager?.partiallyUpdateAppWidget(ids, views)
    }

    private fun draw(cover: Bitmap?) {
        val song = song
        for ((provider, layout) in LAYOUTS) {
            val ids = idsOf(provider)
            if (ids.isEmpty()) continue
            val views = RemoteViews(context.packageName, layout)
            drawSong(views, song, cover)
            if (layout == R.layout.widget_player_advanced) drawDetails(views, song)
            manager?.updateAppWidget(ids, views)
        }
    }

    private fun drawSong(views: RemoteViews, song: WidgetSong?, cover: Bitmap?) {
        views.setTextViewText(R.id.widget_title, song?.title ?: strings.get(R.string.app_name))
        views.setTextViewText(R.id.widget_artist, song?.artist ?: strings.get(R.string.nothing_playing))
        if (cover != null) views.setImageViewBitmap(R.id.widget_cover, cover)
        val isPlaying = song?.isPlaying == true
        button(
            views, R.id.widget_play, WidgetCommand.PLAY_PAUSE, if (isPlaying) R.drawable.ic_dots_pause else R.drawable.ic_dots_play,
            if (isPlaying) R.string.pause else R.string.play
        )
        button(views, R.id.widget_next, WidgetCommand.NEXT, R.drawable.ic_dots_next, R.string.next)
        views.setOnClickPendingIntent(R.id.widget_root, openApp(context))
    }

    private fun drawDetails(views: RemoteViews, song: WidgetSong?) {
        button(views, R.id.widget_previous, WidgetCommand.PREVIOUS, R.drawable.ic_dots_previous, R.string.previous)
        button(
            views, R.id.widget_shuffle, WidgetCommand.SHUFFLE,
            if (song?.isShuffled == true) R.drawable.ic_dots_shuffle_on else R.drawable.ic_dots_shuffle_off, R.string.shuffle
        )
        val isFavorite = song?.isFavorite == true
        button(
            views, R.id.widget_favorite, WidgetCommand.FAVORITE,
            if (isFavorite) R.drawable.ic_dots_favorite else R.drawable.ic_dots_favorite_border,
            if (isFavorite) R.string.favorite_remove else R.string.favorite
        )
        val isVis = song?.isVis == true
        button(
            views, R.id.widget_vis, WidgetCommand.VIS, if (isVis) R.drawable.ic_dots_vis else R.drawable.ic_dots_vis_border,
            if (isVis) R.string.vis_unmark else R.string.vis_mark
        )
        val position = song?.positionMs ?: 0L
        val duration = song?.durationMs ?: 0L
        views.setViewVisibility(R.id.widget_times, if (song == null) View.INVISIBLE else View.VISIBLE)
        views.setChronometer(R.id.widget_position, SystemClock.elapsedRealtime() - position, null, song?.isPlaying == true)
        views.setTextViewText(R.id.widget_duration, DurationFormatter.formatMs(duration))
        views.setProgressBar(R.id.widget_progress, PROGRESS_STEPS, stepOf(position, duration), false)
    }

    private fun button(views: RemoteViews, id: Int, command: WidgetCommand, icon: Int, label: Int) {
        views.setImageViewResource(id, icon)
        views.setContentDescription(id, strings.get(label))
        views.setOnClickPendingIntent(id, command.intent(context))
    }

    private fun stepOf(positionMs: Long, durationMs: Long): Int =
        if (durationMs <= 0L) 0 else (positionMs * PROGRESS_STEPS / durationMs).toInt().coerceIn(0, PROGRESS_STEPS)

    private suspend fun coverOf(uri: String?): Bitmap {
        cover?.takeIf { it.first == uri }?.let { return it.second }
        // What goes to another app can't be a hardware bitmap
        val request = ImageRequest.Builder(context).data(uri).size(COVER_SIZE).allowHardware(false).build()
        val loaded = if (uri == null) null else context.imageLoader.execute(request).drawable?.toBitmap()
        // One that could not be loaded is tried again the next time
        return (loaded ?: appLogoCover(context, COVER_SIZE)).also { if (loaded != null || uri == null) cover = uri to it }
    }

    private fun idsOf(provider: Class<out AppWidgetProvider>): IntArray =
        manager?.getAppWidgetIds(ComponentName(context, provider)) ?: IntArray(0)

    private fun save(song: WidgetSong) = saved.edit {
        putString("title", song.title)
        putString("artist", song.artist)
        // The versions of the covers begin again with the app
        putString("cover", song.coverUri?.substringBefore("?v="))
        putLong("duration", song.durationMs)
        putLong("position", song.positionMs)
        putBoolean("shuffled", song.isShuffled)
        putBoolean("favorite", song.isFavorite)
        putBoolean("vis", song.isVis)
    }

    private fun load(): WidgetSong? {
        val title = saved.getString("title", null) ?: return null
        return WidgetSong(
            title = title,
            artist = saved.getString("artist", null).orEmpty(),
            coverUri = saved.getString("cover", null),
            durationMs = saved.getLong("duration", 0L),
            positionMs = saved.getLong("position", 0L),
            isPlaying = false,
            isShuffled = saved.getBoolean("shuffled", false),
            isFavorite = saved.getBoolean("favorite", false),
            isVis = saved.getBoolean("vis", false)
        )
    }

    companion object {
        private const val PROGRESS_STEPS = 1_000
        private const val COVER_SIZE = 320
        private val LAYOUTS = listOf(
            SimplePlayerWidget::class.java to R.layout.widget_player_simple,
            AdvancedPlayerWidget::class.java to R.layout.widget_player_advanced
        )

        internal fun openApp(context: Context): PendingIntent = PendingIntent.getActivity(
            context, 21, Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
    }
}

private val widgetScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

/** Keeps the app alive until [work] ends. */
internal fun AppWidgetProvider.finishing(work: suspend () -> Unit) {
    val pending = goAsync()
    widgetScope.launch {
        try {
            work()
        } finally {
            pending?.finish()
        }
    }
}

/** The cover, the song, and the buttons to pause and to go on to the next one. */
@AndroidEntryPoint
class SimplePlayerWidget : AppWidgetProvider() {
    @Inject lateinit var widgets: PlayerWidgets

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = finishing { widgets.redraw() }
}

/** Also how far the song is, and the rest of the buttons of the player. */
@AndroidEntryPoint
class AdvancedPlayerWidget : AppWidgetProvider() {
    @Inject lateinit var widgets: PlayerWidgets

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = finishing { widgets.redraw() }
}

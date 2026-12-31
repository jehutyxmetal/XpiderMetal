package com.jehutyx.apps.xpidermetal.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.os.PowerManager
import android.view.View
import android.widget.RemoteViews
import androidx.core.content.edit
import com.jehutyx.apps.xpidermetal.R
import com.jehutyx.apps.xpidermetal.core.model.LrcLine
import com.jehutyx.apps.xpidermetal.core.model.ParsedLyrics
import com.jehutyx.apps.xpidermetal.core.model.Track
import com.jehutyx.apps.xpidermetal.core.util.AppStrings
import com.jehutyx.apps.xpidermetal.core.util.LrcParser
import com.jehutyx.apps.xpidermetal.core.util.LyricsCue
import com.jehutyx.apps.xpidermetal.core.util.LyricsCues
import com.jehutyx.apps.xpidermetal.data.jellyfin.JellyfinCatalogRepository
import com.jehutyx.apps.xpidermetal.data.jellyfin.JellyfinException
import com.jehutyx.apps.xpidermetal.data.jellyfin.JellyfinLyricsRepository
import com.jehutyx.apps.xpidermetal.data.lyrics.LyricsRepository
import com.jehutyx.apps.xpidermetal.data.repository.LibraryRepository
import dagger.hilt.android.AndroidEntryPoint
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.delay
import javax.inject.Inject
import javax.inject.Singleton

/** The three lines that fit: the one that is sung, the one before and the one after. */
internal data class LyricsMoment(val before: String, val now: String, val after: String) {
    companion object {
        /** [index] is -1 before the first line. */
        fun at(lines: List<LrcLine>, index: Int): LyricsMoment =
            LyricsMoment(textOf(lines.getOrNull(index - 1)), if (index < 0) LyricsCues.MUSIC_TEXT else textOf(lines[index]), textOf(lines.getOrNull(index + 1)))

        private fun textOf(line: LrcLine?): String = when {
            line == null -> ""
            // Marks such as [Instrumental], or nothing at all
            LyricsCues.of(line.text) == LyricsCue.MUSIC -> LyricsCues.MUSIC_TEXT
            else -> line.text.trim()
        }
    }
}

/** The lyrics of the song that plays, line by line. Without lyrics it offers to look for them or to sync them. */
@Singleton
class LyricsWidgets @Inject constructor(
    @ApplicationContext private val context: Context,
    private val libraryRepository: LibraryRepository,
    private val lyricsRepository: LyricsRepository,
    private val jellyfinLyrics: JellyfinLyricsRepository,
    private val jellyfinCatalog: JellyfinCatalogRepository,
    private val strings: AppStrings
) {
    private val manager: AppWidgetManager? = AppWidgetManager.getInstance(context)
    private val power = context.getSystemService(PowerManager::class.java)
    private val saved = context.getSharedPreferences("lyrics_widget", Context.MODE_PRIVATE)

    private class Shown(val track: Track, val lyrics: ParsedLyrics?)

    private var loaded: Shown? = null

    /** Which of the two pages is in view: a new line comes in on the other one, and that is what moves it. */
    private var page = 0

    private val ids: IntArray get() = manager?.getAppWidgetIds(ComponentName(context, LyricsWidget::class.java)) ?: IntArray(0)

    /** They were changed, so they are read again the next time. */
    fun forget() {
        loaded = null
    }

    /** Follows the song until it is cancelled, or until there are no more lines. */
    suspend fun follow(trackId: Long, isPlaying: Boolean, positionMs: () -> Long) {
        saved.edit { putLong(TRACK, trackId).putLong(POSITION, positionMs()) }
        if (ids.isEmpty()) return
        val shown = load(trackId) ?: return
        val lines = shown.lyrics?.takeIf { it.isSynced }?.lines.orEmpty()
        var index = LrcParser.findActiveLineIndex(lines, positionMs())
        draw(shown, isPlaying, index)
        if (!isPlaying || lines.isEmpty()) return
        var isStale = false
        while (true) {
            val next = lines.getOrNull(index + 1)?.timestampMs ?: return
            // It looks again now and then, because the speed of the music can change
            delay((next - positionMs()).coerceIn(MIN_WAIT_MS, MAX_WAIT_MS))
            val now = LrcParser.findActiveLineIndex(lines, positionMs())
            if (now == index && !isStale) continue
            index = now
            // Nobody sees it with the screen off
            isStale = !power.isInteractive
            if (!isStale) turnTo(LyricsMoment.at(lines, index))
        }
    }

    /** With the last song, for when nothing plays. */
    suspend fun redraw() {
        if (ids.isEmpty()) return
        val shown = saved.getLong(TRACK, NONE).takeIf { it != NONE }?.let { load(it) }
        val lines = shown?.lyrics?.takeIf { it.isSynced }?.lines.orEmpty()
        draw(shown, isPlaying = false, LrcParser.findActiveLineIndex(lines, saved.getLong(POSITION, 0L)))
    }

    private suspend fun load(trackId: Long): Shown? {
        // Those of a song of the server may be on this phone
        val id = jellyfinCatalog.links.value.localIds[trackId] ?: trackId
        loaded?.takeIf { it.track.id == id }?.let { return it }
        val track = libraryRepository.getTrackById(id) ?: return null
        val local = if (track.isRemote) null else lyricsRepository.loadLyricsForTrack(track)
        val lyrics = local ?: try {
            if (track.isRemote || track.isInJellyfin) jellyfinLyrics.load(id) else null
        } catch (_: JellyfinException) {
            null
        }
        return Shown(track, lyrics?.takeIf { it.lines.isNotEmpty() }).also { loaded = it }
    }

    private fun draw(shown: Shown?, isPlaying: Boolean, index: Int) {
        val views = RemoteViews(context.packageName, R.layout.widget_lyrics)
        WidgetSkin.of(context).paintLyrics(views)
        val track = shown?.track
        val lyrics = shown?.lyrics
        val isSynced = lyrics?.isSynced == true
        views.setTextViewText(
            R.id.lyrics_song, track?.let { "${it.title} · ${it.artist}" } ?: strings.get(R.string.nothing_playing)
        )
        views.setImageViewResource(R.id.lyrics_play, if (isPlaying) R.drawable.ic_dots_pause else R.drawable.ic_dots_play)
        views.setContentDescription(R.id.lyrics_play, strings.get(if (isPlaying) R.string.pause else R.string.play))
        views.setOnClickPendingIntent(R.id.lyrics_play, WidgetCommand.PLAY_PAUSE.intent(context))
        views.setOnClickPendingIntent(R.id.lyrics_root, WidgetScreen(WidgetScreen.Kind.NOW_PLAYING).intent(context))

        views.setViewVisibility(R.id.lyrics_pages, if (isSynced) View.VISIBLE else View.GONE)
        views.setViewVisibility(R.id.lyrics_text, if (isSynced || track == null) View.GONE else View.VISIBLE)
        views.setInt(R.id.lyrics_text, "setMaxLines", if (lyrics == null) 2 else PLAIN_LINES)
        if (isSynced) {
            fill(views, page, LyricsMoment.at(lyrics!!.lines, index))
            views.setDisplayedChild(R.id.lyrics_pages, page)
        } else {
            views.setTextViewText(
                R.id.lyrics_text, lyrics?.lines?.map { it.text.trim() }?.filter { it.isNotEmpty() }?.joinToString("\n") ?: strings.get(R.string.no_lyrics_yet)
            )
        }
        // They are saved next to the file, so it has to be on the phone
        val canSave = track != null && !track.isRemote && !isSynced
        views.setViewVisibility(R.id.lyrics_actions, if (canSave) View.VISIBLE else View.GONE)
        // What is already there only lacks its times
        views.setViewVisibility(R.id.lyrics_search, if (lyrics == null) View.VISIBLE else View.GONE)
        views.setTextViewText(R.id.lyrics_search, strings.get(R.string.widget_lyrics_search))
        views.setTextViewText(R.id.lyrics_sync, strings.get(R.string.widget_lyrics_sync))
        if (track != null) {
            views.setOnClickPendingIntent(R.id.lyrics_search, WidgetScreen(WidgetScreen.Kind.LYRICS_SEARCH, track.id).intent(context))
            views.setOnClickPendingIntent(R.id.lyrics_sync, WidgetScreen(WidgetScreen.Kind.LYRICS_EDITOR, track.id).intent(context))
        }
        manager?.updateAppWidget(ids, views)
    }

    private fun turnTo(moment: LyricsMoment) {
        page = 1 - page
        val views = RemoteViews(context.packageName, R.layout.widget_lyrics)
        fill(views, page, moment)
        views.setDisplayedChild(R.id.lyrics_pages, page)
        manager?.partiallyUpdateAppWidget(ids, views)
    }

    private fun fill(views: RemoteViews, page: Int, moment: LyricsMoment) {
        val (before, now, after) = PAGES[page]
        views.setTextViewText(before, moment.before)
        views.setTextViewText(now, moment.now)
        views.setTextViewText(after, moment.after)
    }

    private companion object {
        const val TRACK = "track"
        const val POSITION = "position"
        const val NONE = Long.MIN_VALUE
        const val MIN_WAIT_MS = 50L
        const val MAX_WAIT_MS = 2_000L
        const val PLAIN_LINES = 12
        val PAGES = listOf(
            Triple(R.id.lyrics_before_0, R.id.lyrics_now_0, R.id.lyrics_after_0),
            Triple(R.id.lyrics_before_1, R.id.lyrics_now_1, R.id.lyrics_after_1)
        )
    }
}

/** What is being sung, without opening the app. */
@AndroidEntryPoint
class LyricsWidget : AppWidgetProvider() {
    @Inject lateinit var widgets: LyricsWidgets
    @Inject lateinit var playerWidgets: PlayerWidgets

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = finishing {
        // If something plays, the player goes on from here
        if (!playerWidgets.askPlayer()) widgets.redraw()
    }
}

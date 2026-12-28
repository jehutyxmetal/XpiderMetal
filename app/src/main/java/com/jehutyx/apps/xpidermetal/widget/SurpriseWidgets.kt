package com.jehutyx.apps.xpidermetal.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import androidx.core.content.edit
import com.jehutyx.apps.xpidermetal.R
import com.jehutyx.apps.xpidermetal.core.model.SurpriseEra
import com.jehutyx.apps.xpidermetal.core.util.AppStrings
import com.jehutyx.apps.xpidermetal.data.repository.LibraryRepository
import com.jehutyx.apps.xpidermetal.ui.home.label
import dagger.hilt.android.AndroidEntryPoint
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

/** @param songs how many there are to choose from */
data class SurpriseChoice(val era: SurpriseEra, val songs: Int)

/** "Surprise me!" with the generation that was chosen the last time. */
@Singleton
class SurpriseWidgets @Inject constructor(
    @ApplicationContext context: Context,
    libraryRepository: LibraryRepository,
    private val strings: AppStrings
) : WatchedWidget<SurpriseChoice>(context, SurpriseWidget::class.java) {
    private val saved = context.getSharedPreferences("surprise_widget", Context.MODE_PRIVATE)
    private val _era = MutableStateFlow(SurpriseEra.entries.find { it.name == saved.getString(ERA, null) } ?: SurpriseEra.ANYTHING)

    private val counts: Flow<Map<SurpriseEra, Int>> = libraryRepository.allTracks
        .map { tracks -> SurpriseEra.entries.associateWith { era -> tracks.count(era::matches) } }.distinctUntilChanged()

    /** Whatever, if there is no widget where the generation can be seen and changed: the Glyph Toy also plays with it. */
    val era: SurpriseEra get() = if (ids.isEmpty()) SurpriseEra.ANYTHING else _era.value

    override val content: Flow<SurpriseChoice> = combine(_era, counts) { era, counts -> SurpriseChoice(era, counts[era] ?: 0) }

    /** To another one that has songs, going around. */
    suspend fun step(by: Int) {
        val next = next(_era.value, by, counts.first())
        saved.edit { putString(ERA, next.name) }
        _era.value = next
        redraw()
    }

    override fun draw(ids: IntArray, content: SurpriseChoice) {
        val views = RemoteViews(context.packageName, R.layout.widget_surprise)
        views.setTextViewText(R.id.surprise_title, strings.get(R.string.surprise_me))
        views.setTextViewText(R.id.surprise_era, strings.get(content.era.label))
        val years = content.era.years?.let { if (content.era == SurpriseEra.DINOSAUR) "≤ ${it.last}" else "${it.first}–${it.last}" }
        views.setTextViewText(R.id.surprise_count, listOfNotNull(years, strings.plural(R.plurals.songs, content.songs)).joinToString(" · "))
        views.setContentDescription(R.id.surprise_previous, strings.get(R.string.widget_surprise_previous))
        views.setContentDescription(R.id.surprise_next, strings.get(R.string.widget_surprise_next))
        views.setContentDescription(R.id.surprise_die, strings.get(R.string.widget_surprise_play))
        views.setTextViewText(R.id.surprise_play, strings.get(R.string.widget_surprise_play))
        views.setOnClickPendingIntent(R.id.surprise_previous, SurpriseWidget.send(context, SurpriseWidget.ACTION_PREVIOUS))
        views.setOnClickPendingIntent(R.id.surprise_next, SurpriseWidget.send(context, SurpriseWidget.ACTION_NEXT))
        val play = WidgetCommand.SURPRISE.intent(context)
        views.setOnClickPendingIntent(R.id.surprise_play, play)
        views.setOnClickPendingIntent(R.id.surprise_die, play)
        views.setOnClickPendingIntent(R.id.surprise_root, PlayerWidgets.openApp(context))
        manager?.updateAppWidget(ids, views)
    }

    companion object {
        private const val ERA = "era"

        /** The same one if no other has songs. */
        internal fun next(from: SurpriseEra, by: Int, counts: Map<SurpriseEra, Int>): SurpriseEra {
            val all = SurpriseEra.entries
            return (1..all.size).map { all[(from.ordinal + it * by).mod(all.size)] }.first { it == from || (counts[it] ?: 0) > 0 }
        }
    }
}

/** Plays whatever comes up, of any time or only of a generation. */
@AndroidEntryPoint
class SurpriseWidget : AppWidgetProvider() {
    @Inject lateinit var widgets: SurpriseWidgets

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        when (intent.action) {
            ACTION_PREVIOUS -> finishing { widgets.step(-1) }
            ACTION_NEXT -> finishing { widgets.step(1) }
        }
    }

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = finishing { widgets.redraw() }

    internal companion object {
        const val ACTION_PREVIOUS = "com.jehutyx.apps.xpidermetal.SURPRISE_PREVIOUS"
        const val ACTION_NEXT = "com.jehutyx.apps.xpidermetal.SURPRISE_NEXT"

        fun send(context: Context, action: String): PendingIntent = PendingIntent.getBroadcast(
            context, 26, Intent(context, SurpriseWidget::class.java).setAction(action), PendingIntent.FLAG_IMMUTABLE
        )
    }
}

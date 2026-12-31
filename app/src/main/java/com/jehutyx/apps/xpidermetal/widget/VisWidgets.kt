package com.jehutyx.apps.xpidermetal.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.view.View
import android.widget.RemoteViews
import com.jehutyx.apps.xpidermetal.R
import com.jehutyx.apps.xpidermetal.core.util.AppStrings
import com.jehutyx.apps.xpidermetal.core.util.VisProfile
import com.jehutyx.apps.xpidermetal.data.repository.VisRepository
import com.jehutyx.apps.xpidermetal.ui.vis.label
import com.jehutyx.apps.xpidermetal.ui.vis.visName
import dagger.hilt.android.AndroidEntryPoint
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import javax.inject.Inject
import javax.inject.Singleton

/** @param profile null while there are too few songs to make one */
data class VisSummary(val songs: Int, val comments: Int, val profile: VisProfile?)

/** What the Very Important Songs tell, in a few lines, next to the diamond with songs turning around it. */
@Singleton
class VisWidgets @Inject constructor(
    @ApplicationContext context: Context,
    visRepository: VisRepository,
    private val strings: AppStrings
) : WatchedWidget<VisSummary>(context, VisWidget::class.java) {

    override val content: Flow<VisSummary> = combine(visRepository.songs, visRepository.profile, visRepository.comments) { songs, profile, comments ->
        VisSummary(songs.size, songs.count { it.id in comments }, profile)
    }.distinctUntilChanged()

    override fun draw(ids: IntArray, content: VisSummary) {
        val views = RemoteViews(context.packageName, R.layout.widget_vis)
        WidgetSkin.of(context).paintVis(views)
        val profile = content.profile
        val isEmpty = content.songs == 0
        views.setTextViewText(R.id.vis_name, strings.get(profile?.mood?.visName ?: R.string.vis_title))
        views.setTextViewText(
            R.id.vis_count,
            if (isEmpty) strings.get(R.string.vis_empty)
            else listOfNotNull(
                strings.plural(R.plurals.songs, content.songs),
                content.comments.takeIf { it > 0 }?.let { strings.plural(R.plurals.vis_widget_comments, it) }
            ).joinToString(" · ")
        )
        // In the empty one the explanation needs the room
        views.setInt(R.id.vis_count, "setMaxLines", if (isEmpty) 4 else 1)
        val music = listOfNotNull(profile?.topGenre, profile?.topArtist, profile?.decade?.let { strings.get(R.string.vis_widget_decade, it) })
        line(views, R.id.vis_music, music.joinToString(" · "))
        val traits = profile?.traits.orEmpty().entries.sortedByDescending { it.value }.take(2)
        line(views, R.id.vis_traits, traits.joinToString(" · ") { (trait, value) -> "${strings.get(trait.label)} ${(value * 100).toInt()}%" })
        views.setTextViewText(R.id.vis_play, strings.get(R.string.vis_widget_play))
        views.setViewVisibility(R.id.vis_play, if (isEmpty) View.GONE else View.VISIBLE)
        views.setOnClickPendingIntent(R.id.vis_play, WidgetCommand.PLAY_VIS.intent(context))
        views.setOnClickPendingIntent(R.id.vis_root, WidgetScreen(WidgetScreen.Kind.VIS).intent(context))
        manager?.updateAppWidget(ids, views)
    }

    private fun line(views: RemoteViews, id: Int, text: String) {
        views.setTextViewText(id, text)
        views.setViewVisibility(id, if (text.isEmpty()) View.GONE else View.VISIBLE)
    }
}

/** The Very Important Songs at a glance. */
@AndroidEntryPoint
class VisWidget : AppWidgetProvider() {
    @Inject lateinit var widgets: VisWidgets

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = finishing { widgets.redraw() }
}

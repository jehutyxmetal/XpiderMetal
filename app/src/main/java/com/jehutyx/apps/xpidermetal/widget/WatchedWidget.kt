package com.jehutyx.apps.xpidermetal.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** A widget that shows something of the library. Nothing is read for as long as nobody has put it on the home screen. */
abstract class WatchedWidget<T>(protected val context: Context, private val provider: Class<out AppWidgetProvider>) {
    protected val manager: AppWidgetManager? = AppWidgetManager.getInstance(context)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var watching: Job? = null

    protected val ids: IntArray get() = manager?.getAppWidgetIds(ComponentName(context, provider)) ?: IntArray(0)

    /** What it shows, each time that it changes. */
    protected abstract val content: Flow<T>

    protected abstract fun draw(ids: IntArray, content: T)

    /** Goes on for as long as the app is alive, if there is a widget. */
    @Synchronized
    fun watch() {
        if (watching?.isActive == true || ids.isEmpty()) return
        watching = scope.launch { content.collect { value -> ids.takeIf { it.isNotEmpty() }?.let { draw(it, value) } } }
    }

    suspend fun redraw() {
        val shown = ids
        if (shown.isNotEmpty()) draw(shown, content.first())
        watch()
    }
}

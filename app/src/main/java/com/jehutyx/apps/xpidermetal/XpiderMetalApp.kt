package com.jehutyx.apps.xpidermetal

import com.jehutyx.apps.xpidermetal.widget.LyricsWidgets
import com.jehutyx.apps.xpidermetal.widget.SurpriseWidgets
import com.jehutyx.apps.xpidermetal.widget.VisWidgets
import com.jehutyx.apps.xpidermetal.widget.SleepWidgets
import com.jehutyx.apps.xpidermetal.widget.PlayerWidgets
import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import com.jehutyx.apps.xpidermetal.data.audio.SongAnalysisRepository
import com.jehutyx.apps.xpidermetal.data.jellyfin.JellyfinHttp
import com.jehutyx.apps.xpidermetal.data.scanner.LibraryWatcher
import com.jehutyx.apps.xpidermetal.data.tags.AudioFileWriter
import com.jehutyx.apps.xpidermetal.data.tasks.BackgroundTasks
import com.jehutyx.apps.xpidermetal.player.SleepNotification
import dagger.Lazy
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltAndroidApp
class XpiderMetalApp : Application(), ImageLoaderFactory {

    @Inject lateinit var audioFileWriter: AudioFileWriter
    @Inject lateinit var libraryWatcher: Lazy<LibraryWatcher>
    @Inject lateinit var songAnalysis: Lazy<SongAnalysisRepository>
    @Inject lateinit var backgroundTasks: Lazy<BackgroundTasks>
    @Inject lateinit var sleepNotification: Lazy<SleepNotification>
    @Inject lateinit var playerWidgets: Lazy<PlayerWidgets>
    @Inject lateinit var sleepWidgets: Lazy<SleepWidgets>
    @Inject lateinit var visWidgets: Lazy<VisWidgets>
    @Inject lateinit var surpriseWidgets: Lazy<SurpriseWidgets>
    @Inject lateinit var lyricsWidgets: Lazy<LyricsWidgets>
    @Inject lateinit var jellyfinHttp: Lazy<JellyfinHttp>

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** The covers of the server need its real address, see [JellyfinHttp]. */
    override fun newImageLoader(): ImageLoader =
        ImageLoader.Builder(this).okHttpClient { jellyfinHttp.get().client }.build()

    override fun onCreate() {
        super.onCreate()
        appScope.launch { runCatching { audioFileWriter.recoverInterrupted() } }
        appScope.launch { libraryWatcher.get().watch() }
        appScope.launch { backgroundTasks.get().watch() }
        appScope.launch { sleepNotification.get().watch() }
        // They may still show what an app that Android ended was playing
        appScope.launch { playerWidgets.get().redraw() }
        appScope.launch { sleepWidgets.get().watch() }
        appScope.launch { visWidgets.get().watch() }
        appScope.launch { surpriseWidgets.get().watch() }
        // A player that is already on draws them by itself
        appScope.launch { if (playerWidgets.get().onAsked == null) lyricsWidgets.get().redraw() }
        appScope.launch { songAnalysis.get().analyzeLibraryWhenWanted() }
    }
}

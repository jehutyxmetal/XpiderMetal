package com.xpidermetal.app

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import com.xpidermetal.app.data.jellyfin.JellyfinHttp
import com.xpidermetal.app.data.lyrics.SafLyricsStorage
import dagger.Lazy
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltAndroidApp
class XpiderMetalApp : Application(), ImageLoaderFactory {

    @Inject lateinit var lyricsStorage: SafLyricsStorage
    @Inject lateinit var jellyfinHttp: Lazy<JellyfinHttp>

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** The covers of the server need its real address, see [JellyfinHttp]. */
    override fun newImageLoader(): ImageLoader =
        ImageLoader.Builder(this).okHttpClient { jellyfinHttp.get().client }.build()

    override fun onCreate() {
        super.onCreate()
        appScope.launch { runCatching { lyricsStorage.recoverInterruptedWrites() } }
    }
}

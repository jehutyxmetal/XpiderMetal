package com.xpidermetal.app

import android.app.Application
import com.xpidermetal.app.data.lyrics.SafLyricsStorage
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltAndroidApp
class XpiderMetalApp : Application() {

    @Inject lateinit var lyricsStorage: SafLyricsStorage

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        appScope.launch { runCatching { lyricsStorage.recoverInterruptedWrites() } }
    }
}

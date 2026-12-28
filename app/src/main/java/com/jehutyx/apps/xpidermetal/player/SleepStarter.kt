package com.jehutyx.apps.xpidermetal.player

import com.jehutyx.apps.xpidermetal.core.model.SleepSettings
import javax.inject.Inject
import javax.inject.Singleton

/** Starts the sleep timer the way that the user has it set, from the app or from its widget. */
@Singleton
class SleepStarter @Inject constructor(private val manager: SleepTimerManager, private val volume: SleepVolume) {
    fun start(settings: SleepSettings) {
        if (settings.changesVolume) volume.change(settings.volumePercent)
        if (settings.bySongs) manager.startTracks(settings.songs) else manager.startMinutes(settings.minutes, settings.finishesSong)
    }
}

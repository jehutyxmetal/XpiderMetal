package com.jehutyx.apps.xpidermetal.ui.pip

import android.app.PictureInPictureParams
import android.content.pm.PackageManager
import android.os.Build
import android.os.SystemClock
import android.util.Rational
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.lifecycleScope
import com.jehutyx.apps.xpidermetal.data.prefs.AppSettingsRepository
import com.jehutyx.apps.xpidermetal.player.GamePlayer
import com.jehutyx.apps.xpidermetal.player.PlayerController
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * The small window that stays over the other apps when the user leaves this one while it plays.
 * Android draws its buttons by itself, from the media session of the player.
 */
class PipController(private val activity: ComponentActivity) {

    var isInPip by mutableStateOf(false)
        private set

    private val isSupported = activity.packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)
    private var isWanted = false
    private var openedOtherMs = -OTHER_SCREEN_MS

    fun start(settings: AppSettingsRepository, player: PlayerController, game: GamePlayer) {
        if (!isSupported) return
        isInPip = activity.isInPictureInPictureMode
        activity.addOnPictureInPictureModeChangedListener { isInPip = it.isInPictureInPictureMode }
        activity.lifecycleScope.launch {
            // Leaving a game pauses it
            combine(settings.isPipOn, player.state.map { it.isPlaying && it.currentTrack != null }, game.isActive) { isOn, isPlaying, isGame ->
                isOn && isPlaying && !isGame
            }.distinctUntilChanged().collect {
                isWanted = it
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) runCatching { activity.setPictureInPictureParams(params()) }
            }
        }
    }

    /** The app is opening another screen, such as the one to choose a file. */
    fun onOpenOther() {
        openedOtherMs = SystemClock.elapsedRealtime()
    }

    /** Since Android 12 it enters by itself. */
    fun onUserLeave() {
        val isOther = SystemClock.elapsedRealtime() - openedOtherMs < OTHER_SCREEN_MS
        if (!isSupported || !isWanted || isOther || Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) return
        // Fails if the user doesn't allow it in the settings of Android
        runCatching { activity.enterPictureInPictureMode(params()) }
    }

    private fun params(): PictureInPictureParams = PictureInPictureParams.Builder()
        .setAspectRatio(Rational(1, 1))
        .apply {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) setAutoEnterEnabled(isWanted).setSeamlessResizeEnabled(false)
        }
        .build()

    private companion object {
        const val OTHER_SCREEN_MS = 1_000L
    }
}

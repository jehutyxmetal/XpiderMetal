package com.jehutyx.apps.xpidermetal.player

import android.bluetooth.BluetoothA2dp
import android.bluetooth.BluetoothProfile
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.util.Log
import androidx.core.content.ContextCompat
import com.jehutyx.apps.xpidermetal.core.model.HeadsetKind
import com.jehutyx.apps.xpidermetal.data.prefs.AppSettingsRepository
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Goes on with the music when a Bluetooth device connects, also if the app was closed. */
@AndroidEntryPoint
class BluetoothConnectReceiver : BroadcastReceiver() {

    @Inject lateinit var settingsRepository: AppSettingsRepository
    @Inject lateinit var lastQueueStore: LastQueueStore

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != BluetoothA2dp.ACTION_CONNECTION_STATE_CHANGED) return
        if (intent.getIntExtra(BluetoothProfile.EXTRA_STATE, -1) != BluetoothProfile.STATE_CONNECTED) return
        val pending = goAsync()
        CoroutineScope(Dispatchers.Default).launch {
            try {
                val settings = settingsRepository.headsetSettings.first()
                val isWanted = settings.shouldResume(HeadsetKind.BLUETOOTH, lastQueueStore.wasPausedByDisconnect)
                val audioManager = context.getSystemService(AudioManager::class.java)
                if (isWanted && audioManager.isFree() && !lastQueueStore.isClosed && lastQueueStore.load() != null) {
                    ContextCompat.startForegroundService(context, XpiderPlaybackService.resumeIntent(context))
                }
            } catch (e: IllegalStateException) {
                // Android doesn't always let an app start from the background
                Log.w("BluetoothConnect", "Could not resume", e)
            } finally {
                pending.finish()
            }
        }
    }
}

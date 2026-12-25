package com.jehutyx.apps.xpidermetal.player

import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import com.jehutyx.apps.xpidermetal.core.model.HeadsetKind

/** Tells when headphones or speakers are connected, without needing any permission. */
class HeadsetMonitor(
    private val audioManager: AudioManager,
    private val onConnected: (HeadsetKind) -> Unit
) {
    /** A Bluetooth device appears more than once, one for each profile. */
    private var connected: Set<Int> = emptySet()

    private val callback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>) {
            val new = addedDevices.filter { it.isSink && it.id !in connected }
            connected = connected + new.map { it.id }
            new.firstNotNullOfOrNull { it.headsetKind }?.let(onConnected)
        }

        override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>) {
            connected = connected - removedDevices.map { it.id }.toSet()
        }
    }

    fun start() {
        // Those that were already there are also announced when registering
        connected = audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS).map { it.id }.toSet()
        audioManager.registerAudioDeviceCallback(callback, Handler(Looper.getMainLooper()))
    }

    fun stop() = audioManager.unregisterAudioDeviceCallback(callback)

    private val AudioDeviceInfo.headsetKind: HeadsetKind?
        get() = when (type) {
            AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
            AudioDeviceInfo.TYPE_HEARING_AID,
            AudioDeviceInfo.TYPE_BLE_HEADSET,
            AudioDeviceInfo.TYPE_BLE_SPEAKER -> HeadsetKind.BLUETOOTH
            AudioDeviceInfo.TYPE_WIRED_HEADSET,
            AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
            AudioDeviceInfo.TYPE_USB_HEADSET,
            AudioDeviceInfo.TYPE_USB_DEVICE,
            AudioDeviceInfo.TYPE_LINE_ANALOG -> HeadsetKind.WIRED
            else -> null
        }
}

/** Neither over the music of another app nor in the middle of a call. */
internal fun AudioManager.isFree(): Boolean = !isMusicActive && mode == AudioManager.MODE_NORMAL

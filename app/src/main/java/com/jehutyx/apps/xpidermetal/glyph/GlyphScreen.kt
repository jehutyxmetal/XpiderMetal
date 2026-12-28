package com.jehutyx.apps.xpidermetal.glyph

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import com.nothing.ketchum.Common
import com.nothing.ketchum.Glyph
import com.nothing.ketchum.GlyphException
import com.nothing.ketchum.GlyphMatrixManager

/**
 * The lights on the back of the Phone (3). There is a single connection to them for the whole app, and when going from one
 * toy to another Android can start the new one before it ends the old one: only the last one that asked may use or close it.
 *
 * From the main thread.
 */
object GlyphScreen {
    private const val TAG = "GlyphScreen"

    /** The library needs Android 13. The other phones of Nothing have another matrix, or none. */
    val isSupported: Boolean by lazy { Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && Common.is23112() }

    private var owner: Any? = null
    private var manager: GlyphMatrixManager? = null

    fun open(context: Context, newOwner: Any, onReady: () -> Unit) {
        disconnect()
        owner = newOwner
        manager = GlyphMatrixManager.getInstance(context.applicationContext)?.also { matrix ->
            matrix.init(object : GlyphMatrixManager.Callback {
                override fun onServiceConnected(name: ComponentName?) {
                    if (owner !== newOwner) return
                    if (matrix.register(Glyph.DEVICE_23112)) onReady() else Log.w(TAG, "The matrix did not accept the app")
                }

                override fun onServiceDisconnected(name: ComponentName?) = Unit
            })
        }
    }

    fun show(by: Any, picture: IntArray) {
        if (owner !== by) return
        try {
            manager?.setMatrixFrame(picture)
        } catch (e: GlyphException) {
            Log.w(TAG, "The matrix could not be drawn", e)
        }
    }

    fun close(by: Any) {
        if (owner !== by) return
        disconnect()
        owner = null
    }

    private fun disconnect() {
        manager?.let { matrix ->
            try {
                matrix.turnOff()
                matrix.unInit()
            } catch (e: RuntimeException) {
                // Its service may have ended before
                Log.w(TAG, "The matrix was already closed", e)
            }
        }
        manager = null
    }

    /** Where the user chooses which toys the button on the back goes through. Not in the first versions of its system. */
    fun toysSettings(): Intent = Intent().setComponent(
        ComponentName("com.nothing.thirdparty", "com.nothing.thirdparty.matrix.toys.manager.ToysManagerActivity")
    )
}

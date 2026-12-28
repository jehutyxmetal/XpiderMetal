package com.jehutyx.apps.xpidermetal.glyph

import android.app.Service
import android.content.Intent
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.Message
import android.os.Messenger
import android.os.SystemClock
import com.jehutyx.apps.xpidermetal.widget.WidgetCommand
import com.nothing.ketchum.GlyphToy
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.coroutines.coroutineContext

/** A toy for the lights of the phone. The system connects to it while it is the chosen one. */
abstract class GlyphToyService : Service() {
    protected var scope: CoroutineScope? = null
        private set
    private var shown: IntArray? = null

    private val messenger = Messenger(object : Handler(Looper.getMainLooper()) {
        override fun handleMessage(message: Message) {
            if (message.what != GlyphToy.MSG_GLYPH_TOY) return super.handleMessage(message)
            val isLongPress = message.data?.getString(GlyphToy.MSG_GLYPH_TOY_DATA) == GlyphToy.EVENT_CHANGE
            if (isLongPress && scope != null) onLongPress()
        }
    })

    /** Goes on until the toy is left. */
    protected abstract suspend fun play()

    protected abstract fun onLongPress()

    final override fun onBind(intent: Intent?): IBinder? {
        if (!GlyphScreen.isSupported) return null
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate).also { scope = it }
        GlyphScreen.open(this, this) { scope.launch { play() } }
        return messenger.binder
    }

    final override fun onUnbind(intent: Intent?): Boolean {
        leave()
        return false
    }

    override fun onDestroy() {
        leave()
        super.onDestroy()
    }

    private fun leave() {
        scope?.cancel()
        scope = null
        GlyphScreen.close(this)
    }

    protected fun show(picture: IntArray) {
        shown = picture
        GlyphScreen.show(this, picture)
    }

    /** @param picture by the time since it started */
    protected suspend fun animate(picture: (timeMs: Long) -> IntArray) {
        val start = SystemClock.elapsedRealtime()
        while (coroutineContext.isActive) {
            show(withContext(Dispatchers.Default) { picture(SystemClock.elapsedRealtime() - start) })
            delay(FRAME_MS)
        }
    }

    /** From what is seen now. */
    protected suspend fun fadeTo(picture: IntArray) {
        val from = shown ?: IntArray(picture.size)
        for (step in 1..FADE_STEPS) {
            show(GlyphPictures.mix(from, picture, step / FADE_STEPS.toFloat()))
            if (step < FADE_STEPS) delay(FRAME_MS)
        }
    }

    /** False if Android doesn't let the player start now. */
    protected fun ask(command: WidgetCommand): Boolean = command.start(this)

    protected companion object {
        const val FRAME_MS = 40L
        const val REFUSED_MS = 1_200L
        private const val FADE_STEPS = 8
    }
}

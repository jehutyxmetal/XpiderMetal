package com.jehutyx.apps.xpidermetal.player

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Counts the presses in a row of the only button that many headsets have. */
class HeadsetButton(
    private val scope: CoroutineScope,
    /** One, two or three, once no more can follow. */
    private val onPresses: (Int) -> Unit,
    /** At once, for each press from the fourth. */
    private val onFastForward: () -> Unit
) {
    private var count = 0
    private var waiting: Job? = null

    fun press() {
        count++
        waiting?.cancel()
        if (count >= FAST_FORWARD_FROM) onFastForward()
        waiting = scope.launch {
            delay(MAX_GAP_MS)
            val presses = count
            count = 0
            if (presses < FAST_FORWARD_FROM) onPresses(presses)
        }
    }

    companion object {
        /** The longest time between two presses that go together. */
        const val MAX_GAP_MS = 400L
        const val FAST_FORWARD_FROM = 4
    }
}

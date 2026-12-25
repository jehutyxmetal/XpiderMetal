package com.jehutyx.apps.xpidermetal.core.util

import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Runs [block], and waits if it was faster than [durationMs]: a dialog that only flashes can't be read. */
suspend fun <T> atLeast(durationMs: Long, block: suspend () -> T): T = coroutineScope {
    val pause = launch { delay(durationMs) }
    block().also { pause.join() }
}

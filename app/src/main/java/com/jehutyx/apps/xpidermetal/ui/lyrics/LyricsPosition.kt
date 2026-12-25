package com.jehutyx.apps.xpidermetal.ui.lyrics

import com.jehutyx.apps.xpidermetal.core.model.LrcLine
import com.jehutyx.apps.xpidermetal.core.util.LrcParser
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.transformLatest

/**
 * [ticks] is the position every now and then, which would light a line or a word late. This also gives it at the moment
 * when each one of [lines] begins. [exactPosition] is asked again then, because the song may have stopped.
 */
@OptIn(ExperimentalCoroutinesApi::class)
internal fun lyricsPosition(ticks: Flow<Long>, lines: List<LrcLine>, exactPosition: () -> Long): Flow<Long> =
    ticks.transformLatest { tick ->
        emit(tick)
        var position = tick
        while (true) {
            val wait = (LrcParser.nextChangeAfter(lines, position) ?: break) - position
            // The next tick comes sooner
            if (wait > MAX_WAIT_MS) break
            delay(wait)
            val now = exactPosition()
            if (now <= position) break
            position = now
            emit(now)
        }
    }

private const val MAX_WAIT_MS = 200L

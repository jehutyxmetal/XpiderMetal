package com.jehutyx.apps.xpidermetal.player

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import com.jehutyx.apps.xpidermetal.core.audio.FadeCurve
import com.jehutyx.apps.xpidermetal.core.audio.MixPlan
import com.jehutyx.apps.xpidermetal.core.audio.SongFeatures
import com.jehutyx.apps.xpidermetal.core.model.MixSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.max

/**
 * Plays the end of each song together with the beginning of the next one, as a DJ does.
 *
 * [main] is the only player that the rest of the app knows. When a mix begins, a second one takes over the end of the
 * song, and [main] goes to the next song. If the songs are about as fast, the one that ends changes its speed a little
 * to that of the next one, and its beats are brought to those of the other while that one is still low.
 */
@OptIn(UnstableApi::class)
class SongMixer(
    private val main: ExoPlayer,
    private val scope: CoroutineScope,
    /** Another player with the sound of [main]: the same equalizer and the gain that it has now. */
    private val buildTail: () -> ExoPlayer,
    private val featuresOf: suspend (mediaId: String) -> SongFeatures?,
    /** Whether something else needs the song to end by itself, such as the sleep timer. */
    private val canMix: () -> Boolean,
    /** Goes to a song of [main], which counts as if the one before it had ended. */
    private val goTo: (index: Int, positionMs: Long) -> Unit
) {
    private var job: Job? = null

    /** How long the second player takes to sound. It gets more exact with each mix. */
    private var startMs = 120L

    /** Something was chosen by the user during the mix. */
    private var isInterrupted = false
    private var isMoving = false

    private val listener = object : Player.Listener {
        override fun onPositionDiscontinuity(oldPosition: Player.PositionInfo, newPosition: Player.PositionInfo, reason: Int) {
            // The others are small corrections of the player itself
            if (!isMoving && reason in CHOSEN) isInterrupted = true
        }
    }

    init {
        main.addListener(listener)
    }

    /** Null turns it off. */
    fun setSettings(settings: MixSettings?) {
        job?.cancel()
        job = settings?.let { scope.launch { run(it) } }
    }

    private suspend fun run(settings: MixSettings) {
        while (true) {
            val index = main.currentMediaItemIndex
            val next = main.nextMediaItemIndex
            val left = main.duration.takeIf { it != C.TIME_UNSET }?.let { it - main.currentPosition }
            val isNear = left != null && left < settings.fadeSeconds * 1_000L + EARLY_MS
            if (!main.isPlaying || !isNear || next == C.INDEX_UNSET || next == index || !canMix()) {
                delay(500L)
                continue
            }
            if (!mix(index, next, settings)) continue
            // Otherwise it would try again with what is left of the song
            while (main.currentMediaItemIndex == index && (main.duration - main.currentPosition) < EARLY_MS) delay(200L)
        }
    }

    /** False if it was left before beginning, so it can still be tried again. */
    private suspend fun mix(index: Int, next: Int, settings: MixSettings): Boolean {
        val ending = main.currentMediaItem ?: return false
        val starting = main.getMediaItemAt(next)
        val endingFeatures = featuresOf(ending.mediaId)
        val startingFeatures = featuresOf(starting.mediaId)
        val plan = MixPlan.of(
            durationMs = main.duration,
            nextDurationMs = main.currentTimeline.getWindow(next, Timeline.Window()).durationMs,
            ending = endingFeatures,
            starting = startingFeatures,
            fadeMs = settings.fadeSeconds * 1_000L,
            matchesTempo = settings.matchesTempo,
            positionMs = main.currentPosition,
            leadMs = LEAD_MS
        ) ?: return true

        isInterrupted = false
        fun isAsPlanned() = !isInterrupted && main.isPlaying && canMix() &&
            main.currentMediaItemIndex == index && main.currentMediaItem?.mediaId == ending.mediaId &&
            main.nextMediaItemIndex == next && main.getMediaItemAt(next).mediaId == starting.mediaId

        val tail = buildTail()
        try {
            val speed = plan.tempo?.speed ?: 1f
            tail.volume = 0f
            tail.playbackParameters = PlaybackParameters(speed)
            tail.setMediaItem(ending, plan.outMs)
            tail.prepare()
            while (true) {
                if (!isAsPlanned()) return false
                val left = plan.outMs - startMs - main.currentPosition
                if (left <= 0L) break
                delay(left.coerceAtMost(100L))
            }
            // Slow network: the songs go one after another, as without a mix
            if (tail.playbackState != Player.STATE_READY) return true
            tail.play()
            while (main.currentPosition < plan.outMs || tail.currentPosition <= plan.outMs) {
                if (!isAsPlanned() || main.currentPosition > plan.outMs + 500L) return true
                delay(5L)
            }
            val aheadMs = tail.currentPosition - main.currentPosition
            startMs = (startMs - aheadMs / 2).coerceIn(0L, 600L)

            for (step in 1..HANDOVER_STEPS) {
                tail.volume = step.toFloat() / HANDOVER_STEPS
                main.volume = 1f - step.toFloat() / HANDOVER_STEPS
                delay(12L)
            }
            isMoving = true
            try {
                goTo(next, plan.inMs)
            } finally {
                isMoving = false
            }
            fade(tail, plan, endingFeatures, startingFeatures)
            return true
        } finally {
            main.volume = 1f
            tail.release()
        }
    }

    private suspend fun fade(tail: ExoPlayer, plan: MixPlan, ending: SongFeatures?, starting: SongFeatures?) {
        var isAligned = plan.tempo == null || plan.fadeMs < ALIGN_FADE_MS
        while (tail.playbackState != Player.STATE_ENDED && tail.playbackState != Player.STATE_IDLE) {
            val progress = (tail.currentPosition - plan.outMs).toFloat() / plan.fadeMs
            if (progress >= 1f) return
            if (isInterrupted) {
                main.volume = 1f
                val volume = tail.volume
                for (step in 9 downTo 0) {
                    tail.volume = volume * step / 10f
                    delay(15L)
                }
                return
            }
            tail.playWhenReady = main.playWhenReady && main.playbackSuppressionReason == Player.PLAYBACK_SUPPRESSION_REASON_NONE
            tail.volume = FadeCurve.ending(progress)
            main.volume = FadeCurve.starting(progress)
            if (!isAligned && main.isPlaying && main.currentPosition > plan.inMs + SETTLE_MS) {
                isAligned = true
                align(tail, plan, ending, starting)
            }
            delay(25L)
        }
    }

    /** Runs beside the fade: a bit faster or slower until the beats are together. */
    private fun align(tail: ExoPlayer, plan: MixPlan, ending: SongFeatures?, starting: SongFeatures?) {
        val tempo = plan.tempo ?: return
        val endingBeat = ending?.outro?.beatMs ?: return
        val startingBeat = starting?.intro?.beatMs ?: return
        val delayMs = tempo.delayMs(tail.currentPosition - endingBeat, main.currentPosition - startingBeat)
        if (abs(delayMs) < 8f) return
        val lastsMs = max(1_200f, abs(delayMs) / MAX_NUDGE)
        tail.playbackParameters = PlaybackParameters(tempo.speed * (1f + delayMs / lastsMs))
        scope.launch {
            delay(lastsMs.toLong())
            // Once released it does nothing
            tail.playbackParameters = PlaybackParameters(tempo.speed)
        }
    }

    fun release() {
        job?.cancel()
        main.removeListener(listener)
    }

    private companion object {
        val CHOSEN = setOf(
            Player.DISCONTINUITY_REASON_SEEK, Player.DISCONTINUITY_REASON_REMOVE, Player.DISCONTINUITY_REASON_AUTO_TRANSITION
        )

        /** Before the mix, to measure the songs and to prepare the second player. */
        const val EARLY_MS = 15_000L
        const val LEAD_MS = 1_500L
        const val HANDOVER_STEPS = 5
        const val SETTLE_MS = 400L
        const val ALIGN_FADE_MS = 4_000L
        const val MAX_NUDGE = 0.08f
    }
}

package com.jehutyx.apps.xpidermetal.glyph

import com.jehutyx.apps.xpidermetal.data.repository.VisRepository
import com.jehutyx.apps.xpidermetal.widget.PlayerWidgets
import com.jehutyx.apps.xpidermetal.widget.WidgetCommand
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject
import kotlin.math.sin

/** A die. A long press rolls it and plays whatever comes up. */
@AndroidEntryPoint
class SurpriseGlyphToy : GlyphToyService() {
    /** @param face the one it ends on */
    private data class Roll(val face: Int = 5, val isRolled: Boolean = false, val isRefused: Boolean = false)

    private val roll = MutableStateFlow(Roll())

    override suspend fun play() = roll.collectLatest { roll ->
        animate { time ->
            when {
                roll.isRefused && time < REFUSED_MS -> GlyphPictures.cross()
                roll.isRolled && time < DieRoll.LENGTH_MS -> DieRoll.at(time, roll.face)
                else -> DieRoll.resting(time, roll.face)
            }
        }
    }

    override fun onLongPress() {
        val others = (1..6).filter { it != roll.value.face }
        roll.value = if (ask(WidgetCommand.SURPRISE)) Roll(others.random(), isRolled = true) else roll.value.copy(isRolled = false, isRefused = true)
        // It is told once
        if (roll.value.isRefused) scope?.launch {
            delay(REFUSED_MS)
            roll.value = roll.value.copy(isRefused = false)
        }
    }
}

/** How the die moves. */
internal object DieRoll {
    const val LENGTH_MS = 1_500L
    private const val TURNS = 720f
    private const val FACE_MS = 130L
    private const val REST_MS = 5_000L
    private const val SHAKE_MS = 600L

    /** Fast at first. It ends straight and on [last]. */
    fun at(timeMs: Long, last: Int): IntArray {
        val left = 1f - (timeMs / LENGTH_MS.toFloat()).coerceIn(0f, 1f)
        val isLanding = timeMs >= LENGTH_MS - 3 * FACE_MS
        val face = if (isLanding) last else ((last + timeMs / FACE_MS) % 6).toInt() + 1
        return GlyphPictures.die(face, TURNS * (1f - left * left * left))
    }

    /** Still, but now and then it shakes, as if it wanted to be rolled. */
    fun resting(timeMs: Long, face: Int): IntArray {
        val shake = timeMs % REST_MS - (REST_MS - SHAKE_MS)
        val degrees = if (shake > 0) 12f * sin(shake / SHAKE_MS.toFloat() * 6f * Math.PI.toFloat()) else 0f
        return GlyphPictures.die(face, degrees)
    }
}

/** The cover of what is playing. A long press pauses it, or goes on with it. */
@AndroidEntryPoint
class CoverGlyphToy : GlyphToyService() {
    @Inject lateinit var playerWidgets: PlayerWidgets

    private val isRefused = MutableStateFlow(false)

    override suspend fun play() {
        // The position changes much more often than what is seen
        val seen = playerWidgets.songs.map { it?.coverUri to (it?.isPlaying == true) }.distinctUntilChanged()
        combine(seen, isRefused) { (cover, isPlaying), isRefused -> Triple(cover, isPlaying, isRefused) }
            .collectLatest { (_, isPlaying, isRefused) ->
                if (isRefused) {
                    show(GlyphPictures.cross())
                    delay(REFUSED_MS)
                    this.isRefused.value = false
                    return@collectLatest
                }
                val cover = playerWidgets.currentCover()
                val picture = withContext(Dispatchers.Default) {
                    val pixels = IntArray(cover.width * cover.height)
                    cover.getPixels(pixels, 0, cover.width, 0, 0, cover.width, cover.height)
                    GlyphPictures.cover(pixels, cover.width, cover.height).let { if (isPlaying) it else GlyphPictures.paused(it) }
                }
                fadeTo(picture)
            }
    }

    override fun onLongPress() {
        if (!ask(WidgetCommand.PLAY_PAUSE)) isRefused.value = true
    }
}

/** The Very Important Songs turning around their diamond. A long press plays them. */
@AndroidEntryPoint
class VisGlyphToy : GlyphToyService() {
    @Inject lateinit var visRepository: VisRepository

    /** @param isAccepted null if nothing was asked */
    private data class Press(val count: Int = 0, val isAccepted: Boolean? = null)

    private val press = MutableStateFlow(Press())
    private var songs = 0

    override suspend fun play() = combine(visRepository.songs.map { it.size }.distinctUntilChanged(), press, ::Pair).collectLatest { (count, press) ->
        songs = count
        animate { time ->
            val picture = GlyphPictures.vis(count, time)
            when {
                press.isAccepted == true && time < RING_MS -> GlyphPictures.ring(picture, time / RING_MS.toFloat())
                press.isAccepted == false && time < REFUSED_MS -> GlyphPictures.cross()
                else -> picture
            }
        }
    }

    override fun onLongPress() {
        // Without any, the player would have nothing to do
        press.value = Press(press.value.count + 1, isAccepted = songs > 0 && ask(WidgetCommand.PLAY_VIS))
    }

    private companion object {
        const val RING_MS = 700L
    }
}

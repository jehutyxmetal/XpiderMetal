package com.jehutyx.apps.xpidermetal.player

import com.jehutyx.apps.xpidermetal.core.audio.AutoEqCurve
import com.jehutyx.apps.xpidermetal.core.audio.AutoEqualizer
import com.jehutyx.apps.xpidermetal.data.audio.SongAnalysisRepository
import com.jehutyx.apps.xpidermetal.data.prefs.AppSettingsRepository
import com.jehutyx.apps.xpidermetal.data.repository.LibraryRepository
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

/** While it is on, each song has its own equalization. The one that the user chose by hand stays as it was. */
@Singleton
class AutoEqualizerMode @Inject constructor(
    private val settingsRepository: AppSettingsRepository,
    private val libraryRepository: LibraryRepository,
    private val songAnalysis: SongAnalysisRepository
) {
    private val _curve = MutableStateFlow<AutoEqCurve?>(null)

    /** The one of the song that plays. Null while it is off. */
    val curve: StateFlow<AutoEqCurve?> = _curve.asStateFlow()

    private val _levels = MutableStateFlow<List<Int>?>(null)

    /** Those of [curve], but going to them slowly when they change in the middle of a song. */
    val levels: StateFlow<List<Int>?> = _levels.asStateFlow()

    /** @param next the song that comes after, which is measured in the meantime so that it has its own from its beginning */
    suspend fun follow(songs: Flow<Long?>, next: () -> Long?) {
        val isOn = settingsRepository.audioSettings.map { it.isAuto }.distinctUntilChanged()
        combine(isOn, songs.distinctUntilChanged(), settingsRepository.genreEqualizers, ::Triple).collectLatest { (isOn, songId, chosen) ->
            val track = if (isOn) songId?.let { libraryRepository.getTrackById(it) } else null
            if (track == null) {
                show(null)
                return@collectLatest
            }
            chosen[track.genre]?.let {
                show(AutoEqCurve(it.bandLevelsMb, track.genre))
                measureNext(next)
                return@collectLatest
            }
            val known = songAnalysis.knownFeaturesOf(track)
            // Without them, at once with the genre and better in a moment
            show(AutoEqualizer.curveOf(track.genre, known))
            if (known == null) {
                songAnalysis.quickFeaturesOf(listOf(track))[track.id]?.let { glideTo(AutoEqualizer.curveOf(track.genre, it)) }
            }
            measureNext(next)
        }
    }

    private fun show(curve: AutoEqCurve?) {
        _curve.value = curve
        _levels.value = curve?.levelsMb
    }

    /** All at once it would be heard as a change of the volume. */
    private suspend fun glideTo(curve: AutoEqCurve) {
        val from = _levels.value ?: return show(curve)
        _curve.value = curve
        for (step in 1..GLIDE_STEPS) {
            _levels.value = from.zip(curve.levelsMb) { a, b -> a + (b - a) * step / GLIDE_STEPS }
            delay(GLIDE_STEP_MS)
        }
    }

    private suspend fun measureNext(next: () -> Long?) {
        // The queue may be about to be shuffled
        delay(NEXT_DELAY_MS)
        next()?.let { libraryRepository.getTrackById(it) }?.let { songAnalysis.quickFeaturesOf(listOf(it)) }
    }

    private companion object {
        const val GLIDE_STEPS = 30
        const val GLIDE_STEP_MS = 100L
        const val NEXT_DELAY_MS = 5_000L
    }
}

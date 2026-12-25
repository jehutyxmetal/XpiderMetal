package com.jehutyx.apps.xpidermetal.player

import com.jehutyx.apps.xpidermetal.core.audio.AutoEqCurve
import com.jehutyx.apps.xpidermetal.core.audio.AutoEqualizer
import com.jehutyx.apps.xpidermetal.data.audio.SongAnalysisRepository
import com.jehutyx.apps.xpidermetal.data.prefs.AppSettingsRepository
import com.jehutyx.apps.xpidermetal.data.repository.LibraryRepository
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

    suspend fun follow(songs: Flow<Long?>) {
        val isOn = settingsRepository.audioSettings.map { it.isAuto }.distinctUntilChanged()
        combine(isOn, songs.distinctUntilChanged(), settingsRepository.genreEqualizers, ::Triple).collectLatest { (isOn, songId, chosen) ->
            val track = if (isOn) songId?.let { libraryRepository.getTrackById(it) } else null
            if (track == null) {
                _curve.value = null
                return@collectLatest
            }
            chosen[track.genre]?.let {
                _curve.value = AutoEqCurve(it.bandLevelsMb, track.genre)
                return@collectLatest
            }
            // At once with the genre, and better in a moment if the song has to be measured
            _curve.value = AutoEqualizer.curveOf(track.genre, null)
            songAnalysis.quickFeaturesOf(listOf(track))[track.id]?.let { _curve.value = AutoEqualizer.curveOf(track.genre, it) }
        }
    }
}

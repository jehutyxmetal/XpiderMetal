package com.xpidermetal.app.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.xpidermetal.app.R
import com.xpidermetal.app.core.model.JellyfinAccount
import com.xpidermetal.app.core.model.JellyfinMatch
import com.xpidermetal.app.core.model.StreamQuality
import com.xpidermetal.app.core.util.AppStrings
import com.xpidermetal.app.data.db.JellyfinCatalogEntity
import com.xpidermetal.app.data.jellyfin.JellyfinCatalogRepository
import com.xpidermetal.app.data.jellyfin.JellyfinException
import com.xpidermetal.app.data.jellyfin.JellyfinFailure
import com.xpidermetal.app.data.jellyfin.JellyfinRepository
import com.xpidermetal.app.data.jellyfin.JellyfinSyncProgress
import com.xpidermetal.app.data.prefs.AppSettingsRepository
import com.xpidermetal.app.data.repository.LibraryRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class JellyfinUiState(
    /** False until the stored account is read. */
    val isLoaded: Boolean = false,
    val account: JellyfinAccount? = null,
    val catalog: JellyfinCatalogEntity? = null,
    /** Null while the catalog is not being read. */
    val progress: JellyfinSyncProgress? = null,
    val songsOnPhone: Int = 0,
    val songsInJellyfin: Int = 0,
    val possibleSongs: Int = 0,
    val awayQuality: StreamQuality = StreamQuality.ASK,
    val isBusy: Boolean = false,
    val message: String? = null,
    val isError: Boolean = false
)

@HiltViewModel
class JellyfinViewModel @Inject constructor(
    private val repository: JellyfinRepository,
    private val catalogRepository: JellyfinCatalogRepository,
    libraryRepository: LibraryRepository,
    private val settingsRepository: AppSettingsRepository,
    private val strings: AppStrings
) : ViewModel() {

    private val _uiState = MutableStateFlow(JellyfinUiState())
    val uiState: StateFlow<JellyfinUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            repository.account.collect { account ->
                _uiState.update { it.copy(isLoaded = true, account = account) }
            }
        }
        viewModelScope.launch {
            combine(catalogRepository.catalog, catalogRepository.progress, ::Pair).collect { (catalog, progress) ->
                _uiState.update { it.copy(catalog = catalog, progress = progress) }
            }
        }
        viewModelScope.launch {
            settingsRepository.awayQuality.collect { quality -> _uiState.update { it.copy(awayQuality = quality) } }
        }
        viewModelScope.launch {
            libraryRepository.allTracks.collect { all ->
                val tracks = all.filterNot { it.isRemote }
                _uiState.update { state ->
                    state.copy(
                        songsOnPhone = tracks.size,
                        songsInJellyfin = tracks.count { it.jellyfin == JellyfinMatch.SAME },
                        possibleSongs = tracks.count { it.jellyfin == JellyfinMatch.POSSIBLE }
                    )
                }
            }
        }
        refresh()
    }

    fun testConnection(address: String) = run {
        val info = repository.checkServer(address)
        strings.get(R.string.jellyfin_found, info.name.orEmpty(), info.version.orEmpty())
    }

    fun login(address: String, userName: String, password: String) = run {
        repository.login(address, userName, password)
        catalogRepository.sync()
        null
    }

    fun syncCatalog() = run {
        catalogRepository.sync()
        null
    }

    fun setAddresses(home: String, away: String) = run {
        val allAnswer = repository.setAddresses(home, away)
        strings.get(if (allAnswer) R.string.jellyfin_addresses_saved else R.string.jellyfin_addresses_unchecked)
    }

    fun setAwayQuality(quality: StreamQuality) {
        viewModelScope.launch { settingsRepository.setAwayQuality(quality) }
    }

    fun refresh() = run {
        repository.refresh()
        null
    }

    fun logout() = run {
        if (repository.logout()) null else strings.get(R.string.jellyfin_logout_offline)
    }

    /** [action] returns what to tell the user, if anything. */
    private fun run(action: suspend () -> String?) {
        if (_uiState.value.isBusy) return
        _uiState.update { it.copy(isBusy = true, message = null, isError = false) }
        viewModelScope.launch {
            try {
                val message = action()
                _uiState.update { it.copy(message = message) }
            } catch (e: JellyfinException) {
                _uiState.update { it.copy(message = describe(e), isError = true) }
            } finally {
                _uiState.update { it.copy(isBusy = false) }
            }
        }
    }

    private fun describe(e: JellyfinException): String = when (e.failure) {
        JellyfinFailure.OTHER_SERVER -> strings.get(R.string.jellyfin_error_other_server)
        JellyfinFailure.INVALID_URL -> strings.get(R.string.jellyfin_error_url)
        JellyfinFailure.INSECURE_URL -> strings.get(R.string.jellyfin_error_insecure)
        JellyfinFailure.UNREACHABLE -> strings.get(R.string.jellyfin_error_unreachable)
        JellyfinFailure.CERTIFICATE -> strings.get(R.string.jellyfin_error_certificate)
        JellyfinFailure.NOT_JELLYFIN -> strings.get(R.string.jellyfin_error_not_jellyfin)
        JellyfinFailure.REDIRECTED -> strings.get(R.string.jellyfin_error_redirected, e.detail)
        JellyfinFailure.WRONG_CREDENTIALS -> strings.get(R.string.jellyfin_error_credentials)
        JellyfinFailure.SIGNED_OUT -> strings.get(R.string.jellyfin_error_signed_out)
        JellyfinFailure.NOT_ALLOWED -> strings.get(R.string.jellyfin_error_not_allowed)
        JellyfinFailure.SERVER_ERROR -> strings.get(R.string.jellyfin_error_server, e.detail)
    }
}

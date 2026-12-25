package com.jehutyx.apps.xpidermetal.ui.settings

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.jehutyx.apps.xpidermetal.R
import com.jehutyx.apps.xpidermetal.core.model.SftpAccount
import com.jehutyx.apps.xpidermetal.core.util.AppStrings
import com.jehutyx.apps.xpidermetal.data.jellyfin.JellyfinClient
import com.jehutyx.apps.xpidermetal.data.jellyfin.JellyfinException
import com.jehutyx.apps.xpidermetal.data.jellyfin.JellyfinRepository
import com.jehutyx.apps.xpidermetal.data.sftp.ServerKey
import com.jehutyx.apps.xpidermetal.data.sftp.SftpFailure
import com.jehutyx.apps.xpidermetal.data.sftp.SftpRepository
import com.jehutyx.apps.xpidermetal.data.sftp.SftpUploadException
import com.jehutyx.apps.xpidermetal.data.upload.SftpMessages
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import javax.inject.Inject

/** The user has to say whether [key] is the one of the server, before anything secret is sent to it. */
data class ServerKeyQuestion(val account: SftpAccount, val key: ServerKey, val isChanged: Boolean)

data class SftpUiState(
    /** False until the stored account is read. */
    val isLoaded: Boolean = false,
    val account: SftpAccount? = null,
    /** The music folders as Jellyfin sees them. Only administrators can know them. */
    val jellyfinFolders: List<String> = emptyList(),
    val question: ServerKeyQuestion? = null,
    val isBusy: Boolean = false,
    val message: String? = null,
    val isError: Boolean = false
)

@HiltViewModel
class SftpViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val repository: SftpRepository,
    private val jellyfinRepository: JellyfinRepository,
    private val jellyfinClient: JellyfinClient,
    private val strings: AppStrings
) : ViewModel() {
    private val _uiState = MutableStateFlow(SftpUiState())
    val uiState: StateFlow<SftpUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            repository.account.collect { account -> _uiState.update { it.copy(isLoaded = true, account = account) } }
        }
        viewModelScope.launch {
            jellyfinRepository.account.map { it?.isSignedIn == true && it.permissions.isAdministrator }
                .distinctUntilChanged()
                .collect { isAdministrator ->
                    val folders = if (isAdministrator) readJellyfinFolders() else emptyList()
                    _uiState.update { it.copy(jellyfinFolders = folders) }
                }
        }
    }

    /** Without them everything works, but new songs wait for the next scan of the server. */
    private suspend fun readJellyfinFolders(): List<String> = try {
        jellyfinRepository.withSession { jellyfinClient.libraries(it) }
            .filter { it.type == "music" }
            .flatMap { it.folders.orEmpty() }
    } catch (_: JellyfinException) {
        emptyList()
    }

    /** Tries it first, and only stores what works. */
    fun save(account: SftpAccount) {
        if (_uiState.value.isBusy) return
        _uiState.update { it.copy(isBusy = true, message = null, isError = false, question = null) }
        viewModelScope.launch {
            try {
                repository.checkAndSave(account)
                _uiState.update { it.copy(message = strings.get(R.string.sftp_saved)) }
            } catch (e: SftpUploadException) {
                val key = e.serverKey
                if (key != null) {
                    val question = ServerKeyQuestion(account, key, isChanged = e.failure == SftpFailure.CHANGED_SERVER)
                    _uiState.update { it.copy(question = question) }
                } else {
                    _uiState.update { it.copy(message = SftpMessages.describe(strings, e), isError = true) }
                }
            } finally {
                _uiState.update { it.copy(isBusy = false) }
            }
        }
    }

    fun answer(isTrusted: Boolean) {
        val question = _uiState.value.question ?: return
        _uiState.update { it.copy(question = null) }
        if (isTrusted) save(question.account.copy(hostKey = question.key.encoded))
    }

    fun remove() {
        viewModelScope.launch {
            repository.remove()
            _uiState.update { it.copy(message = null, isError = false) }
        }
    }

    /** Gives the text of a private key to [onRead]. */
    fun readKey(uri: Uri, onRead: (String) -> Unit) {
        viewModelScope.launch {
            val text = withContext(Dispatchers.IO) {
                try {
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        val buffer = ByteArray(MAX_KEY_BYTES)
                        var size = 0
                        while (size < buffer.size) {
                            val read = input.read(buffer, size, buffer.size - size)
                            if (read < 0) break
                            size += read
                        }
                        String(buffer, 0, size)
                    }
                } catch (_: IOException) {
                    null
                } catch (_: SecurityException) {
                    null
                }
            }
            if (text != null && "PRIVATE KEY" in text) {
                _uiState.update { it.copy(message = null, isError = false) }
                onRead(text)
            } else {
                _uiState.update { it.copy(message = strings.get(R.string.sftp_error_not_key), isError = true) }
            }
        }
    }

    private companion object {
        const val MAX_KEY_BYTES = 64 * 1024
    }
}

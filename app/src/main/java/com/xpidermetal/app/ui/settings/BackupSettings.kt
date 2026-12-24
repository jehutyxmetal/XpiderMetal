package com.xpidermetal.app.ui.settings

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.xpidermetal.app.R
import com.xpidermetal.app.core.util.AppStrings
import com.xpidermetal.app.data.backup.BackupCipher
import com.xpidermetal.app.data.backup.BackupContent
import com.xpidermetal.app.data.backup.BackupFile
import com.xpidermetal.app.data.backup.BackupParts
import com.xpidermetal.app.data.backup.BackupRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.IOException
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import javax.inject.Inject

data class BackupUiState(
    val isWorking: Boolean = false,
    /** Null until it is known. */
    val hasAiKeys: Boolean? = null,
    /** The one that was chosen to restore, while the user decides. */
    val opened: BackupFile? = null,
    /** What it has inside, once the password was right. */
    val content: BackupContent? = null,
    val isPasswordWrong: Boolean = false,
    val message: String? = null
)

@HiltViewModel
class BackupViewModel @Inject constructor(
    private val backups: BackupRepository,
    private val strings: AppStrings
) : ViewModel() {
    private val _state = MutableStateFlow(BackupUiState())
    val state: StateFlow<BackupUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            val hasKeys = backups.hasAiKeys()
            _state.update { it.copy(hasAiKeys = hasKeys) }
        }
    }

    fun save(uri: Uri, parts: BackupParts, password: String) = work {
        backups.write(uri, parts, password)
        strings.get(R.string.backup_saved)
    }

    fun open(uri: Uri) = work {
        val backup = backups.read(uri)
        _state.update { it.copy(opened = backup, content = null, isPasswordWrong = false) }
        if (backup == null) strings.get(R.string.backup_not_valid) else null
    }

    fun close() = _state.update { it.copy(opened = null, content = null, isPasswordWrong = false) }

    fun unlock(password: String) {
        val backup = _state.value.opened ?: return
        work {
            val content = backups.unlock(backup, password)
            _state.update { it.copy(content = content, isPasswordWrong = content == null) }
            null
        }
    }

    fun restore(parts: BackupParts) {
        val content = _state.value.content ?: return
        work {
            val result = backups.restore(content, parts)
            _state.update { it.copy(opened = null, content = null, hasAiKeys = backups.hasAiKeys()) }
            if (result.missingSongs == 0) strings.get(R.string.backup_restored) else {
                strings.get(R.string.backup_restored) + " " + strings.plural(R.plurals.backup_missing_songs, result.missingSongs)
            }
        }
    }

    /** [action] returns what to tell the user. */
    private fun work(action: suspend () -> String?) {
        if (_state.value.isWorking) return
        _state.update { it.copy(isWorking = true, message = null) }
        viewModelScope.launch {
            val message = try {
                action()
            } catch (_: IOException) {
                strings.get(R.string.backup_file_error)
            } catch (_: SecurityException) {
                strings.get(R.string.backup_file_error)
            }
            _state.update { it.copy(isWorking = false, message = message) }
        }
    }
}

@Composable
internal fun BackupSettings() {
    val viewModel: BackupViewModel = hiltViewModel()
    val state by viewModel.state.collectAsStateWithLifecycle()
    var withSettings by rememberSaveable { mutableStateOf(true) }
    var withHistory by rememberSaveable { mutableStateOf(true) }
    var withKeys by rememberSaveable { mutableStateOf(false) }
    // Not saved: it would be written outside the memory of the app
    var password by remember { mutableStateOf("") }
    var repeated by remember { mutableStateOf("") }
    val parts = BackupParts(withSettings, withHistory, withKeys)
    val isPasswordReady = password.length >= BackupCipher.MIN_PASSWORD && password == repeated

    val creator = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        // Android can have closed the app meanwhile, and then there is no password
        if (uri != null && isPasswordReady) viewModel.save(uri, parts, password)
    }
    val opener = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> if (uri != null) viewModel.open(uri) }

    GroupLabel(stringResource(R.string.backup_create))
    PartSwitch(R.string.backup_settings, R.string.backup_settings_desc, withSettings) { withSettings = it }
    PartSwitch(R.string.backup_history, R.string.backup_history_desc, withHistory) { withHistory = it }
    val hasKeys = state.hasAiKeys != false
    PartSwitch(
        R.string.backup_keys, if (hasKeys) R.string.backup_keys_desc else R.string.backup_no_keys, withKeys && hasKeys, isEnabled = hasKeys
    ) { withKeys = it }
    PasswordField(
        value = password,
        onValueChange = { password = it },
        hint = stringResource(R.string.backup_password_hint, BackupCipher.MIN_PASSWORD)
    )
    // A slip here would only be found out when the backup is needed
    val isDifferent = repeated.isNotEmpty() && password != repeated
    PasswordField(
        value = repeated,
        onValueChange = { repeated = it },
        label = R.string.backup_password_repeat,
        hint = if (isDifferent) stringResource(R.string.backup_password_different) else null,
        isError = isDifferent
    )
    Button(
        onClick = { creator.launch("xpidermetal-${LocalDate.now()}.json") },
        enabled = !state.isWorking && !parts.isEmpty && isPasswordReady,
        modifier = Modifier.fillMaxWidth()
    ) { Text(stringResource(R.string.backup_create_action)) }

    GroupLabel(stringResource(R.string.backup_restore))
    Text(
        text = stringResource(R.string.backup_restore_desc),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    // Some file managers don't know that it is JSON
    OutlinedButton(onClick = { opener.launch(arrayOf("*/*")) }, enabled = !state.isWorking, modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.backup_choose_file))
    }
    if (state.isWorking) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
    state.message?.let { Text(it, style = MaterialTheme.typography.bodyLarge) }

    state.opened?.let { backup ->
        val content = state.content
        if (content == null) {
            UnlockDialog(backup, state, onUnlock = viewModel::unlock, onDismiss = viewModel::close)
        } else {
            RestoreDialog(backup, content, state, onRestore = viewModel::restore, onDismiss = viewModel::close)
        }
    }
}

/** Nothing of the backup can be told before this, only its date. */
@Composable
private fun UnlockDialog(backup: BackupFile, state: BackupUiState, onUnlock: (String) -> Unit, onDismiss: () -> Unit) {
    var password by remember(backup) { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = { if (!state.isWorking) onDismiss() },
        title = { Text(stringResource(R.string.backup_restore)) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.backup_from, dateOf(backup)))
                PasswordField(
                    value = password,
                    onValueChange = { password = it },
                    hint = if (state.isPasswordWrong) stringResource(R.string.backup_password_wrong) else null,
                    isError = state.isPasswordWrong
                )
                if (state.isWorking) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            TextButton(onClick = { onUnlock(password) }, enabled = !state.isWorking && password.isNotEmpty()) {
                Text(stringResource(R.string.backup_unlock_action))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss, enabled = !state.isWorking) { Text(stringResource(R.string.cancel)) } }
    )
}

@Composable
private fun RestoreDialog(
    backup: BackupFile,
    content: BackupContent,
    state: BackupUiState,
    onRestore: (BackupParts) -> Unit,
    onDismiss: () -> Unit
) {
    var withSettings by remember { mutableStateOf(content.settings != null) }
    var withHistory by remember { mutableStateOf(content.history != null) }
    var withKeys by remember { mutableStateOf(content.keys != null) }
    val parts = BackupParts(withSettings, withHistory, withKeys)

    AlertDialog(
        onDismissRequest = { if (!state.isWorking) onDismiss() },
        title = { Text(stringResource(R.string.backup_restore)) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.backup_from, dateOf(backup)))
                if (content.settings != null) {
                    PartSwitch(R.string.backup_settings, R.string.backup_restore_settings_desc, withSettings) { withSettings = it }
                }
                if (content.history != null) {
                    PartSwitch(R.string.backup_history, R.string.backup_restore_history_desc, withHistory) { withHistory = it }
                }
                if (content.keys != null) {
                    PartSwitch(R.string.backup_keys_part, R.string.backup_restore_keys_desc, withKeys) { withKeys = it }
                }
                if (state.isWorking) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            TextButton(onClick = { onRestore(parts) }, enabled = !state.isWorking && !parts.isEmpty) {
                Text(stringResource(R.string.backup_restore_action))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss, enabled = !state.isWorking) { Text(stringResource(R.string.cancel)) } }
    )
}

@Composable
private fun dateOf(backup: BackupFile): String {
    val format = DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT)
        .withLocale(LocalConfiguration.current.locales[0])
    return Instant.ofEpochMilli(backup.createdAtMs).atZone(ZoneId.systemDefault()).format(format)
}

@Composable
private fun PasswordField(
    value: String,
    onValueChange: (String) -> Unit,
    hint: String?,
    label: Int = R.string.backup_password,
    isError: Boolean = false
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(stringResource(label)) },
        supportingText = hint?.let { { Text(it) } },
        isError = isError,
        singleLine = true,
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
        modifier = Modifier.fillMaxWidth()
    )
}

@Composable
private fun PartSwitch(title: Int, detail: Int, isOn: Boolean, isEnabled: Boolean = true, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(isOn, enabled = isEnabled, role = Role.Switch, onValueChange = onChange)
            .alpha(if (isEnabled) 1f else 0.6f)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(stringResource(title), style = MaterialTheme.typography.bodyLarge)
            Text(stringResource(detail), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.width(16.dp))
        Switch(checked = isOn, onCheckedChange = null, enabled = isEnabled)
    }
}

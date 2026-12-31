package com.jehutyx.apps.xpidermetal.ui.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jehutyx.apps.xpidermetal.R
import com.jehutyx.apps.xpidermetal.core.model.SftpAccount
import com.jehutyx.apps.xpidermetal.core.model.SftpLibrary
import com.jehutyx.apps.xpidermetal.ui.skin.AlertDialog
import com.jehutyx.apps.xpidermetal.ui.skin.Button
import com.jehutyx.apps.xpidermetal.ui.skin.FilterChip
import com.jehutyx.apps.xpidermetal.ui.skin.OutlinedButton
import com.jehutyx.apps.xpidermetal.ui.skin.TextButton

/** [suggestedHost] is where Jellyfin is, which usually is the same machine. */
@Composable
internal fun SftpSettings(isSignedIn: Boolean, suggestedHost: String, viewModel: SftpViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    // Without a session it can still be removed
    if (!state.isLoaded || (!isSignedIn && state.account == null)) return

    GroupLabel(stringResource(R.string.sftp_title))
    Description(stringResource(R.string.sftp_desc))
    // The form starts again from what was stored
    key(state.account) { SftpForm(state, suggestedHost, viewModel) }

    if (state.isBusy) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
    state.message?.let { message ->
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = if (state.isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
        )
    }
    state.question?.let { question ->
        AlertDialog(
            onDismissRequest = { viewModel.answer(false) },
            title = { Text(stringResource(if (question.isChanged) R.string.sftp_key_changed_title else R.string.sftp_key_title)) },
            text = {
                Text(
                    stringResource(
                        if (question.isChanged) R.string.sftp_key_changed_desc else R.string.sftp_key_desc,
                        question.key.fingerprint
                    )
                )
            },
            confirmButton = {
                TextButton(onClick = { viewModel.answer(true) }) { Text(stringResource(R.string.sftp_key_trust)) }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.answer(false) }) { Text(stringResource(R.string.cancel)) }
            }
        )
    }
}

@Composable
private fun SftpForm(state: SftpUiState, suggestedHost: String, viewModel: SftpViewModel) {
    val stored = state.account
    var host by remember { mutableStateOf(stored?.host ?: suggestedHost) }
    var port by remember { mutableStateOf((stored?.port ?: 22).toString()) }
    var awayHost by remember { mutableStateOf(stored?.awayHost.orEmpty()) }
    var userName by remember { mutableStateOf(stored?.userName.orEmpty()) }
    var usesKey by remember { mutableStateOf(stored?.privateKey?.isNotEmpty() == true) }
    // Not saveable: that would write them to the saved state of the activity
    var password by remember { mutableStateOf("") }
    var privateKey by remember { mutableStateOf(stored?.privateKey.orEmpty()) }
    var passphrase by remember { mutableStateOf(stored?.passphrase.orEmpty()) }
    val libraries = remember {
        mutableStateListOf<LibraryDraft>().apply {
            addAll(stored?.libraries.orEmpty().ifEmpty { listOf(SftpLibrary("", "")) }.map(::LibraryDraft))
        }
    }
    val keyPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let { viewModel.readKey(it) { text -> privateKey = text } }
    }

    val address = KeyboardOptions(keyboardType = KeyboardType.Uri)
    SettingTextField(host, { host = it }, stringResource(R.string.sftp_host), keyboardOptions = address)
    SettingTextField(awayHost, { awayHost = it }, stringResource(R.string.jellyfin_address_away), keyboardOptions = address)
    SettingTextField(
        port, { port = it }, stringResource(R.string.sftp_port), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
    )
    SettingTextField(
        userName, { userName = it }, stringResource(R.string.sftp_user), keyboardOptions = KeyboardOptions(autoCorrectEnabled = false)
    )
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(!usesKey, { usesKey = false }, label = { Text(stringResource(R.string.jellyfin_password)) })
        FilterChip(usesKey, { usesKey = true }, label = { Text(stringResource(R.string.sftp_key)) })
    }
    val hasStoredPassword = stored?.password?.isNotEmpty() == true
    if (usesKey) {
        OutlinedButton(onClick = { keyPicker.launch(arrayOf("*/*")) }) {
            Text(stringResource(if (privateKey.isEmpty()) R.string.sftp_key_choose else R.string.sftp_key_change))
        }
        SecretTextField(passphrase, { passphrase = it }, stringResource(R.string.sftp_passphrase))
    } else {
        SecretTextField(
            password, { password = it },
            stringResource(if (hasStoredPassword) R.string.sftp_password_stored else R.string.jellyfin_password)
        )
    }

    GroupLabel(stringResource(R.string.sftp_libraries))
    Description(stringResource(R.string.sftp_libraries_desc))
    libraries.forEach { draft ->
        key(draft) {
            LibraryFields(
                library = draft.library,
                jellyfinFolders = state.jellyfinFolders,
                isOnly = libraries.size == 1,
                onChange = { draft.library = it },
                onRemove = { libraries -= draft }.takeIf { libraries.size > 1 }
            )
        }
    }
    TextButton(onClick = { libraries += LibraryDraft(SftpLibrary("", "")) }) { Text(stringResource(R.string.sftp_library_add)) }

    val account = SftpAccount(
        host = host.trim(),
        port = port.trim().toIntOrNull()?.takeIf { it in 1..65535 } ?: 0,
        awayHost = awayHost.trim(),
        userName = userName.trim(),
        password = if (usesKey) "" else password.ifEmpty { stored?.password.orEmpty() },
        privateKey = if (usesKey) privateKey else "",
        passphrase = if (usesKey) passphrase else "",
        hostKey = stored?.hostKey.orEmpty(),
        libraries = libraries.map { it.library }.map { library ->
            val path = library.path.trim().trimEnd('/')
            library.copy(
                name = library.name.trim().ifEmpty { path.substringAfterLast('/') },
                path = path,
                // With a single one there is no doubt
                jellyfinPath = library.jellyfinPath.trim().ifEmpty { state.jellyfinFolders.singleOrNull()?.takeIf { libraries.size == 1 }.orEmpty() }
            )
        }
    )
    val isComplete = account.host.isNotEmpty() && account.port > 0 && account.userName.isNotEmpty() &&
        (account.password.isNotEmpty() || account.privateKey.isNotEmpty()) &&
        account.libraries.all { it.path.startsWith("/") && it.path.length > 1 }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(onClick = { viewModel.save(account) }, enabled = isComplete && !state.isBusy) {
            Text(stringResource(R.string.sftp_save))
        }
        if (stored != null) {
            OutlinedButton(onClick = viewModel::remove, enabled = !state.isBusy) { Text(stringResource(R.string.sftp_remove)) }
        }
    }
}

/** Its own identity, so that removing one doesn't mix up what is being typed in the others. */
private class LibraryDraft(library: SftpLibrary) {
    var library by mutableStateOf(library)
}

@Composable
private fun LibraryFields(
    library: SftpLibrary,
    jellyfinFolders: List<String>,
    isOnly: Boolean,
    onChange: (SftpLibrary) -> Unit,
    onRemove: (() -> Unit)?
) {
    SettingTextField(
        library.path, { onChange(library.copy(path = it)) }, stringResource(R.string.sftp_library_path),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri)
    )
    SettingTextField(library.name, { onChange(library.copy(name = it)) }, stringResource(R.string.sftp_library_name))
    if (jellyfinFolders.isEmpty()) {
        // Jellyfin only tells them to administrators
        SettingTextField(
            library.jellyfinPath, { onChange(library.copy(jellyfinPath = it)) }, stringResource(R.string.sftp_library_jellyfin_path),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri)
        )
    } else if (jellyfinFolders.size > 1 || !isOnly) {
        Description(stringResource(R.string.sftp_library_jellyfin))
        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            jellyfinFolders.forEach { folder ->
                FilterChip(
                    selected = library.jellyfinPath == folder,
                    onClick = { onChange(library.copy(jellyfinPath = if (library.jellyfinPath == folder) "" else folder)) },
                    label = { Text(folder) }
                )
            }
        }
    }
    if (onRemove != null) TextButton(onClick = onRemove) { Text(stringResource(R.string.sftp_library_remove)) }
}

@Composable
private fun Description(text: String) = Text(
    text = text,
    style = MaterialTheme.typography.bodyMedium,
    color = MaterialTheme.colorScheme.onSurfaceVariant
)

package com.jehutyx.apps.xpidermetal.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jehutyx.apps.xpidermetal.R
import com.jehutyx.apps.xpidermetal.core.model.JellyfinAccount
import com.jehutyx.apps.xpidermetal.core.model.StreamQuality
import com.jehutyx.apps.xpidermetal.ui.player.StreamQualityPicker
import com.jehutyx.apps.xpidermetal.ui.skin.AlertDialog
import com.jehutyx.apps.xpidermetal.ui.skin.Button
import com.jehutyx.apps.xpidermetal.ui.skin.OutlinedButton
import com.jehutyx.apps.xpidermetal.ui.skin.TextButton
import java.text.DateFormat
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

@Composable
internal fun JellyfinSettings(viewModel: JellyfinViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    if (!state.isLoaded) return

    val account = state.account
    if (account?.isSignedIn == true) {
        SignedInAccount(account, state.isBusy, onRefresh = viewModel::refresh, onLogout = viewModel::logout)
        CatalogStatus(state, onSync = viewModel::syncCatalog)
        Addresses(account, state.isBusy, onSave = viewModel::setAddresses)
        if (account.permissions.canPlay && account.permissions.canConvert) {
            GroupLabel(stringResource(R.string.stream_quality_title))
            Text(
                text = stringResource(R.string.stream_quality_setting_desc),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            StreamQualityPicker(StreamQuality.entries, state.awayQuality, viewModel::setAwayQuality)
        }
    } else {
        SignInForm(account, state.isBusy, onTest = viewModel::testConnection, onLogin = viewModel::login)
    }

    if (state.isBusy) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
    state.message?.let { message ->
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = if (state.isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
        )
    }
    SftpSettings(
        isSignedIn = account?.isSignedIn == true,
        suggestedHost = account?.serverUrl?.toHttpUrlOrNull()?.host.orEmpty()
    )
}

/** [previous] is an account whose session ended. */
@Composable
private fun SignInForm(
    previous: JellyfinAccount?,
    isBusy: Boolean,
    onTest: (String) -> Unit,
    onLogin: (String, String, String) -> Unit
) {
    var address by rememberSaveable { mutableStateOf(previous?.serverUrl.orEmpty()) }
    var userName by rememberSaveable { mutableStateOf(previous?.userName.orEmpty()) }
    // Not saveable: that would write it to the saved state of the activity
    var password by remember { mutableStateOf("") }

    Text(
        text = stringResource(R.string.jellyfin_desc),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    SettingTextField(
        value = address,
        onValueChange = { address = it },
        label = stringResource(R.string.jellyfin_url),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri)
    )
    Text(
        text = stringResource(R.string.jellyfin_url_hint),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    SettingTextField(
        value = userName,
        onValueChange = { userName = it },
        label = stringResource(R.string.jellyfin_user),
        keyboardOptions = KeyboardOptions(autoCorrectEnabled = false)
    )
    SecretTextField(
        value = password,
        onValueChange = { password = it },
        label = stringResource(R.string.jellyfin_password)
    )
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        // Some users have no password
        Button(
            onClick = { onLogin(address, userName, password) },
            enabled = !isBusy && address.isNotBlank() && userName.isNotBlank()
        ) { Text(stringResource(R.string.jellyfin_sign_in)) }
        OutlinedButton(onClick = { onTest(address) }, enabled = !isBusy && address.isNotBlank()) {
            Text(stringResource(R.string.jellyfin_test))
        }
    }
}

@Composable
private fun SignedInAccount(
    account: JellyfinAccount,
    isBusy: Boolean,
    onRefresh: () -> Unit,
    onLogout: () -> Unit
) {
    var isLeaving by remember { mutableStateOf(false) }
    if (isLeaving) {
        AlertDialog(
            onDismissRequest = { isLeaving = false },
            title = { Text(stringResource(R.string.jellyfin_sign_out)) },
            text = { Text(stringResource(R.string.jellyfin_sign_out_desc)) },
            confirmButton = {
                TextButton(onClick = { isLeaving = false; onLogout() }) { Text(stringResource(R.string.jellyfin_sign_out)) }
            },
            dismissButton = { TextButton(onClick = { isLeaving = false }) { Text(stringResource(R.string.cancel)) } }
        )
    }
    Text(
        text = stringResource(R.string.jellyfin_summary, account.userName, account.serverName),
        style = MaterialTheme.typography.titleMedium
    )
    Text(
        text = account.serverUrl + "\n" + stringResource(R.string.jellyfin_server_version, account.serverVersion),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )

    GroupLabel(stringResource(R.string.jellyfin_permissions))
    val permissions = account.permissions
    PermissionRow(stringResource(R.string.jellyfin_perm_play), permissions.canPlay)
    PermissionRow(stringResource(R.string.jellyfin_perm_download), permissions.canDownload)
    PermissionRow(stringResource(R.string.jellyfin_perm_lyrics), permissions.canManageLyrics)
    PermissionRow(stringResource(R.string.jellyfin_perm_admin), permissions.isAdministrator)
    if (!permissions.canManageLyrics) {
        Text(
            text = stringResource(R.string.jellyfin_perm_lyrics_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }

    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(onClick = onRefresh, enabled = !isBusy) { Text(stringResource(R.string.jellyfin_refresh)) }
        OutlinedButton(onClick = { isLeaving = true }, enabled = !isBusy) { Text(stringResource(R.string.jellyfin_sign_out)) }
    }
}

@Composable
private fun Addresses(account: JellyfinAccount, isBusy: Boolean, onSave: (String, String) -> Unit) {
    var home by rememberSaveable(account.serverUrl) { mutableStateOf(account.serverUrl) }
    var away by rememberSaveable(account.awayUrl) { mutableStateOf(account.awayUrl) }
    GroupLabel(stringResource(R.string.jellyfin_addresses))
    Text(
        text = stringResource(R.string.jellyfin_addresses_desc),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    val keyboard = KeyboardOptions(keyboardType = KeyboardType.Uri)
    SettingTextField(home, { home = it }, stringResource(R.string.jellyfin_address_home), keyboardOptions = keyboard)
    SettingTextField(away, { away = it }, stringResource(R.string.jellyfin_address_away), keyboardOptions = keyboard)
    OutlinedButton(
        onClick = { onSave(home, away) },
        enabled = !isBusy && home.isNotBlank() && (home != account.serverUrl || away != account.awayUrl)
    ) { Text(stringResource(R.string.save)) }
}

@Composable
private fun CatalogStatus(state: JellyfinUiState, onSync: () -> Unit) {
    GroupLabel(stringResource(R.string.jellyfin_catalog))
    val catalog = state.catalog
    val locale = LocalConfiguration.current.locales[0]
    Text(
        text = if (catalog == null) {
            stringResource(R.string.jellyfin_catalog_never)
        } else {
            stringResource(
                R.string.jellyfin_catalog_summary,
                pluralStringResource(R.plurals.songs, catalog.songCount, catalog.songCount),
                DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT, locale).format(catalog.syncedAtMs)
            )
        },
        style = MaterialTheme.typography.bodyLarge
    )
    if (catalog != null) {
        Text(
            text = stringResource(
                R.string.jellyfin_catalog_matches, state.songsInJellyfin, state.songsOnPhone, state.possibleSongs
            ),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
    state.progress?.let { progress ->
        Text(
            text = stringResource(R.string.jellyfin_catalog_reading, progress.done, progress.total),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
    OutlinedButton(onClick = onSync, enabled = !state.isBusy && state.progress == null) {
        Text(stringResource(R.string.jellyfin_catalog_update))
    }
}

@Composable
private fun PermissionRow(label: String, allowed: Boolean) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Text(
            text = stringResource(if (allowed) R.string.jellyfin_perm_yes else R.string.jellyfin_perm_no),
            style = MaterialTheme.typography.bodyMedium,
            color = if (allowed) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

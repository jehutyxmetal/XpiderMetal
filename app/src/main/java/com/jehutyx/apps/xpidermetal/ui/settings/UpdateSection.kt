package com.jehutyx.apps.xpidermetal.ui.settings

import android.content.ActivityNotFoundException
import android.text.format.DateUtils
import android.text.format.Formatter
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.jehutyx.apps.xpidermetal.R
import com.jehutyx.apps.xpidermetal.data.update.AppRelease
import com.jehutyx.apps.xpidermetal.data.update.AppUpdater
import com.jehutyx.apps.xpidermetal.data.update.UpdateNotification
import com.jehutyx.apps.xpidermetal.data.update.UpdateState
import com.jehutyx.apps.xpidermetal.ui.skin.Button
import com.jehutyx.apps.xpidermetal.ui.skin.OutlinedButton
import com.jehutyx.apps.xpidermetal.ui.skin.Switch
import com.jehutyx.apps.xpidermetal.ui.skin.TextButton
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class UpdateViewModel @Inject constructor(val updater: AppUpdater, val notification: UpdateNotification) : ViewModel() {
    val isAutomatic: StateFlow<Boolean> = updater.isAutomatic.stateIn(viewModelScope, SharingStarted.Eagerly, true)

    fun setAutomatic(isOn: Boolean) {
        viewModelScope.launch { updater.setAutomatic(isOn) }
    }
}

/** Whether there is a new version of the app, and how to get it. */
@Composable
internal fun UpdateSection() {
    val viewModel: UpdateViewModel = hiltViewModel()
    val updater = viewModel.updater
    val state by updater.state.collectAsStateWithLifecycle()
    val isAutomatic by viewModel.isAutomatic.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val install = {
        try {
            updater.installer()?.let(context::startActivity)
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(context, context.getString(R.string.update_no_installer), Toast.LENGTH_LONG).show()
        }
    }
    // Whoever asked for the download wants it installed, but only while this is in sight
    var isWaiting by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(state.file, state.failure) {
        if (isWaiting && state.file != null) install()
        if (state.file != null || state.failure != null) isWaiting = false
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        val release = state.release
        if (release == null) {
            UpToDate(state) { updater.check(isAsked = true) }
        } else {
            NewVersion(
                release = release,
                state = state,
                onDownload = {
                    isWaiting = true
                    updater.download()
                },
                onCancel = {
                    isWaiting = false
                    updater.cancelDownload()
                },
                onInstall = { install() }
            )
        }
        state.failure?.let { failure ->
            Text(
                text = stringResource(
                    when (failure) {
                        UpdateState.Failure.CHECK -> R.string.update_failed_check
                        UpdateState.Failure.DOWNLOAD -> R.string.update_failed_download
                        UpdateState.Failure.DAMAGED -> R.string.update_failed_damaged
                    }
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth().toggleable(isAutomatic, role = Role.Switch, onValueChange = viewModel::setAutomatic).heightIn(min = 48.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f).padding(end = 12.dp)) {
                Text(stringResource(R.string.update_automatic), style = MaterialTheme.typography.bodyLarge)
                Text(
                    text = stringResource(R.string.update_automatic_desc),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Switch(checked = isAutomatic, onCheckedChange = null)
        }
    }
}

@Composable
private fun UpToDate(state: UpdateState, onCheck: () -> Unit) {
    if (state.checkedAtMs > 0L && !state.isChecking && state.failure == null) {
        val time = DateUtils.formatDateTime(
            LocalContext.current, state.checkedAtMs, DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_TIME or DateUtils.FORMAT_ABBREV_MONTH
        )
        Text(stringResource(R.string.update_none), style = MaterialTheme.typography.bodyLarge)
        Text(
            text = stringResource(R.string.update_checked, time),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
    OutlinedButton(onClick = onCheck, enabled = !state.isChecking, modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(if (state.isChecking) R.string.update_checking else R.string.update_check))
    }
}

@Composable
private fun NewVersion(release: AppRelease, state: UpdateState, onDownload: () -> Unit, onCancel: () -> Unit, onInstall: () -> Unit) {
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    Text(
        text = stringResource(R.string.update_available, release.version),
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.primary
    )
    val progress = state.progress
    when {
        progress != null -> {
            LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = stringResource(R.string.update_downloading, (progress * 100).toInt()),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.weight(1f)
                )
                TextButton(onClick = onCancel) { Text(stringResource(R.string.cancel)) }
            }
        }
        state.file != null -> Button(onClick = onInstall, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.update_install)) }
        else -> Button(onClick = onDownload, enabled = !state.isChecking, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.update_download, Formatter.formatShortFileSize(context, release.sizeBytes)))
        }
    }
    Text(
        text = stringResource(R.string.update_hint),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    if (release.notes.isNotBlank()) {
        var showsNotes by rememberSaveable { mutableStateOf(false) }
        TextButton(onClick = { showsNotes = !showsNotes }) {
            Text(stringResource(if (showsNotes) R.string.update_notes_hide else R.string.update_notes))
        }
        if (showsNotes) Text(AppRelease.plain(release.notes), style = MaterialTheme.typography.bodyMedium)
    }
    TextButton(
        onClick = {
            // Throws when no app can open web pages
            runCatching { uriHandler.openUri(release.pageUrl) }
                .onFailure { Toast.makeText(context, context.getString(R.string.share_no_app), Toast.LENGTH_SHORT).show() }
        }
    ) { Text(stringResource(R.string.update_page)) }
}

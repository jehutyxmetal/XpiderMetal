package com.jehutyx.apps.xpidermetal.ui.info

import android.app.Activity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.jehutyx.apps.xpidermetal.R
import com.jehutyx.apps.xpidermetal.ui.skin.AlertDialog
import com.jehutyx.apps.xpidermetal.ui.skin.TextButton

/** Asks before the file is deleted. Android may ask too, if the app can't write in its folder. */
@Composable
internal fun DeleteSongDialog(state: SongDeletion, onConfirm: () -> Unit, onConsent: (Boolean) -> Unit, onDismiss: () -> Unit) {
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
        onConsent(result.resultCode == Activity.RESULT_OK)
    }
    LaunchedEffect(state.request) {
        state.request?.let { launcher.launch(IntentSenderRequest.Builder(it).build()) }
    }

    AlertDialog(
        onDismissRequest = { if (!state.isWorking) onDismiss() },
        title = { Text(stringResource(R.string.delete_song_title)) },
        text = {
            Column(modifier = Modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.delete_song_desc, state.track.title, state.track.artist))
                if (state.track.isInJellyfin) Text(stringResource(R.string.delete_song_jellyfin))
                state.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            TextButton(onClick = onConfirm, enabled = !state.isWorking) {
                Text(
                    text = stringResource(R.string.delete).uppercase(),
                    color = if (state.isWorking) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !state.isWorking) { Text(stringResource(R.string.cancel).uppercase()) }
        }
    )
}

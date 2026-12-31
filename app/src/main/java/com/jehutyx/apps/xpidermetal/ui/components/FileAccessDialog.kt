package com.jehutyx.apps.xpidermetal.ui.components

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.jehutyx.apps.xpidermetal.R
import com.jehutyx.apps.xpidermetal.ui.skin.AlertDialog
import com.jehutyx.apps.xpidermetal.ui.skin.Button
import com.jehutyx.apps.xpidermetal.ui.skin.TextButton

/** Says what for, because Android only shows a switch. */
@Composable
fun FileAccessDialog(onAllow: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.file_access_title)) },
        text = { Text(stringResource(R.string.file_access_desc)) },
        confirmButton = { Button(onClick = onAllow) { Text(stringResource(R.string.file_access_allow).uppercase()) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.file_access_later).uppercase()) } }
    )
}

package com.jehutyx.apps.xpidermetal.ui.player

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.jehutyx.apps.xpidermetal.R
import com.jehutyx.apps.xpidermetal.core.model.StreamQuality
import com.jehutyx.apps.xpidermetal.ui.skin.AlertDialog
import com.jehutyx.apps.xpidermetal.ui.skin.Checkbox
import com.jehutyx.apps.xpidermetal.ui.skin.RadioButton
import com.jehutyx.apps.xpidermetal.ui.skin.TextButton

/** Asks before using mobile data, or the server from away. */
@Composable
internal fun StreamingQualityDialog(onChoose: (StreamQuality, Boolean) -> Unit, onDismiss: () -> Unit) {
    var selected by remember { mutableStateOf(StreamQuality.MEDIUM) }
    var remembers by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.stream_quality_title)) },
        text = {
            Column {
                Text(stringResource(R.string.stream_quality_desc), style = MaterialTheme.typography.bodyMedium)
                StreamQualityPicker(StreamQuality.entries - StreamQuality.ASK, selected) { selected = it }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .toggleable(value = remembers, role = Role.Checkbox, onValueChange = { remembers = it })
                ) {
                    Checkbox(checked = remembers, onCheckedChange = null)
                    Text(stringResource(R.string.stream_quality_remember), modifier = Modifier.padding(start = 12.dp))
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onChoose(selected, remembers) }) { Text(stringResource(R.string.play)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } }
    )
}

@Composable
internal fun StreamQualityPicker(
    options: List<StreamQuality>,
    selected: StreamQuality,
    onSelect: (StreamQuality) -> Unit
) {
    Column {
        options.forEach { option ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .selectable(selected = option == selected, role = Role.RadioButton, onClick = { onSelect(option) })
            ) {
                RadioButton(selected = option == selected, onClick = null)
                Text(stringResource(option.label), modifier = Modifier.padding(start = 12.dp))
            }
        }
    }
}

@get:StringRes
private val StreamQuality.label: Int
    get() = when (this) {
        StreamQuality.ASK -> R.string.stream_quality_ask
        StreamQuality.ORIGINAL -> R.string.stream_quality_original
        StreamQuality.HIGH -> R.string.stream_quality_high
        StreamQuality.MEDIUM -> R.string.stream_quality_medium
        StreamQuality.LOW -> R.string.stream_quality_low
    }

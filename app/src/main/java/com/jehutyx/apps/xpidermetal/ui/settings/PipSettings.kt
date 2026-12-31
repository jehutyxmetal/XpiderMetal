package com.jehutyx.apps.xpidermetal.ui.settings

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jehutyx.apps.xpidermetal.R
import com.jehutyx.apps.xpidermetal.ui.skin.Switch

@Composable
internal fun PipSettings(viewModel: SettingsViewModel) {
    val loaded by viewModel.isPipOn.collectAsStateWithLifecycle()
    val isOn = loaded ?: return
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(isOn, role = Role.Switch, onValueChange = viewModel::setPipOn),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(stringResource(R.string.pip_switch), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
        Switch(checked = isOn, onCheckedChange = null)
    }
    Text(
        text = stringResource(R.string.pip_desc),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

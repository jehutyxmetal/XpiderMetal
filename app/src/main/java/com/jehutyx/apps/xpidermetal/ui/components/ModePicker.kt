package com.jehutyx.apps.xpidermetal.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.jehutyx.apps.xpidermetal.R
import com.jehutyx.apps.xpidermetal.core.model.AppMode
import com.jehutyx.apps.xpidermetal.ui.skin.RadioButton
import com.jehutyx.apps.xpidermetal.ui.theme.LocalXpiderTokens

/** How much of the app is shown. */
@Composable
internal fun ModePicker(selected: AppMode, onSelect: (AppMode) -> Unit) {
    val tokens = LocalXpiderTokens.current
    val shape = RoundedCornerShape(tokens.radiusCard)
    Column(modifier = Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(tokens.spaceSm)) {
        AppMode.entries.forEach { mode ->
            val isSelected = mode == selected
            Surface(
                shape = shape,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(if (isSelected) 2.dp else 1.dp, if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth().clip(shape).selectable(isSelected, role = Role.RadioButton) { onSelect(mode) }
            ) {
                Row(modifier = Modifier.padding(tokens.spaceMd), verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f).padding(end = tokens.spaceSm)) {
                        Text(stringResource(if (mode.isAdvanced) R.string.mode_advanced else R.string.mode_simple), style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = stringResource(if (mode.isAdvanced) R.string.mode_advanced_desc else R.string.mode_simple_desc),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    RadioButton(selected = isSelected, onClick = null)
                }
            }
        }
    }
}

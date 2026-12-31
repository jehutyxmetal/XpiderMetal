package com.jehutyx.apps.xpidermetal.ui.home

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.border
import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Album
import androidx.compose.material.icons.outlined.Casino
import androidx.compose.material.icons.outlined.Radio
import androidx.compose.material.icons.outlined.SmartToy
import androidx.compose.material.icons.outlined.Smartphone
import androidx.compose.material.icons.outlined.SportsEsports
import androidx.compose.material.icons.outlined.TabletAndroid
import androidx.compose.material.icons.outlined.Voicemail
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.jehutyx.apps.xpidermetal.R
import com.jehutyx.apps.xpidermetal.ui.components.grouped
import com.jehutyx.apps.xpidermetal.core.model.SurpriseEra
import com.jehutyx.apps.xpidermetal.ui.skin.AlertDialog
import com.jehutyx.apps.xpidermetal.ui.skin.TextButton

@Composable
internal fun SurpriseDialog(
    counts: Map<SurpriseEra, Int>,
    /** The generation of the user, null if they didn't tell when they were born. */
    yours: SurpriseEra?,
    onSelect: (SurpriseEra) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.surprise_me)) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                if (yours != null) {
                    Text(
                        text = stringResource(R.string.era_yours, stringResource(yours.label)),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(bottom = 8.dp)
                    )
                }
                SurpriseEra.entries.forEach { era ->
                    EraRow(era = era, count = counts[era] ?: 0, isYours = era == yours, onClick = { onSelect(era) })
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel).uppercase()) }
        }
    )
}

@Composable
private fun EraRow(era: SurpriseEra, count: Int, isYours: Boolean, onClick: () -> Unit) {
    val enabled = count > 0
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (isYours) Modifier.border(1.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(12.dp)) else Modifier)
            .clickable(enabled = enabled, onClick = onClick)
            .heightIn(min = 52.dp)
            .padding(vertical = 6.dp, horizontal = if (isYours) 12.dp else 0.dp)
            .alpha(if (enabled) 1f else 0.4f),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Icon(era.icon(), contentDescription = null, tint = MaterialTheme.colorScheme.onSurface)
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(era.label),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            era.years?.let { years ->
                Text(
                    text = if (era == SurpriseEra.DINOSAUR) "≤ ${years.last}" else "${years.first}–${years.last}",
                    style = MaterialTheme.typography.labelMedium
                )
            }
        }
        if (isYours) {
            Text(
                text = stringResource(R.string.era_yours_badge).uppercase(),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary
            )
        }
        Text(text = grouped(count), style = MaterialTheme.typography.labelLarge)
    }
}

@get:StringRes
internal val SurpriseEra.label: Int
    get() = when (this) {
        SurpriseEra.ANYTHING -> R.string.era_anything
        SurpriseEra.DINOSAUR -> R.string.era_dinosaur
        SurpriseEra.SILENT -> R.string.era_silent
        SurpriseEra.BOOMER -> R.string.era_boomer
        SurpriseEra.GEN_X -> R.string.era_gen_x
        SurpriseEra.MILLENNIAL -> R.string.era_millennial
        SurpriseEra.GEN_Z -> R.string.era_gen_z
        SurpriseEra.ALPHA -> R.string.era_alpha
        SurpriseEra.BETA -> R.string.era_beta
    }

/** What each generation grew up with: radio, vinyl, cassette, console, phone, tablet and AI. */
@Composable
private fun SurpriseEra.icon(): Painter = when (this) {
    SurpriseEra.DINOSAUR -> painterResource(R.drawable.ic_dinosaur)
    else -> rememberVectorPainter(
        when (this) {
            SurpriseEra.SILENT -> Icons.Outlined.Radio
            SurpriseEra.BOOMER -> Icons.Outlined.Album
            SurpriseEra.GEN_X -> Icons.Outlined.Voicemail
            SurpriseEra.MILLENNIAL -> Icons.Outlined.SportsEsports
            SurpriseEra.GEN_Z -> Icons.Outlined.Smartphone
            SurpriseEra.ALPHA -> Icons.Outlined.TabletAndroid
            SurpriseEra.BETA -> Icons.Outlined.SmartToy
            else -> Icons.Outlined.Casino
        }
    )
}

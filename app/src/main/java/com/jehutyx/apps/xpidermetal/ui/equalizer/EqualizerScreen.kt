package com.jehutyx.apps.xpidermetal.ui.equalizer

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jehutyx.apps.xpidermetal.R
import com.jehutyx.apps.xpidermetal.core.model.EqPreset
import com.jehutyx.apps.xpidermetal.core.model.ReplayGainMode
import com.jehutyx.apps.xpidermetal.ui.skin.Card
import com.jehutyx.apps.xpidermetal.ui.skin.FilterChip
import com.jehutyx.apps.xpidermetal.ui.skin.Slider
import com.jehutyx.apps.xpidermetal.ui.skin.Switch
import com.jehutyx.apps.xpidermetal.ui.skin.TopAppBar
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.semantics.Role
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun EqualizerScreen(
    viewModel: EqualizerViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val settings by viewModel.audioSettings.collectAsStateWithLifecycle()
    val autoEqCurve by viewModel.autoEqCurve.collectAsStateWithLifecycle()
    // While the automatic one is on, the one by hand waits
    val isByHand = settings.eqEnabled && !settings.isAuto
    val hwInfo by viewModel.hardwareInfo.collectAsStateWithLifecycle()

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
    ) {
        TopAppBar(
            title = { Text(stringResource(R.string.eq_title)) },
            navigationIcon = {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = stringResource(R.string.back))
                }
            },
            actions = {
                val label = stringResource(R.string.eq_enable)
                Switch(
                    checked = settings.eqEnabled,
                    onCheckedChange = viewModel::setEqEnabled,
                    modifier = Modifier
                        .padding(end = 16.dp)
                        .semantics { contentDescription = label }
                )
            }
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Equalizer card
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth().toggleable(settings.isAuto, role = Role.Switch, onValueChange = viewModel::setAutoEq)
                            .padding(bottom = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 16.dp)) {
                            Text(stringResource(R.string.auto_eq), style = MaterialTheme.typography.titleMedium)
                            Text(stringResource(R.string.auto_eq_desc), style = MaterialTheme.typography.bodySmall)
                        }
                        Switch(checked = settings.isAuto, onCheckedChange = null)
                    }
                    Text(stringResource(R.string.eq_presets), style = MaterialTheme.typography.labelSmall)
                    FlowRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        EqPreset.entries.forEach { preset ->
                            FilterChip(
                                selected = !settings.isAuto && settings.eqPreset == preset,
                                onClick = { viewModel.selectPreset(preset) },
                                enabled = isByHand,
                                label = { Text(preset.label()) }
                            )
                        }
                    }

                    val activeLevels = if (settings.isAuto) {
                        autoEqCurve?.levelsMb ?: EqPreset.FLAT.bandLevelsMb
                    } else if (settings.eqPreset == EqPreset.CUSTOM) {
                        settings.customBandLevelsMb
                    } else {
                        settings.eqPreset.bandLevelsMb
                    }

                    hwInfo.bands.forEachIndexed { idx, band ->
                        val levelMb = activeLevels.getOrElse(idx) { 0 }
                            .coerceIn(hwInfo.minLevelMb, hwInfo.maxLevelMb)
                        val freqLabel = if (band.centerFreqHz >= 1000) {
                            String.format(Locale.US, "%.1f kHz", band.centerFreqHz / 1000f)
                        } else {
                            "${band.centerFreqHz} Hz"
                        }
                        val dbLabel = String.format(Locale.US, "%+.1f dB", levelMb / 100f)

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(freqLabel, style = MaterialTheme.typography.bodyMedium)
                            Text(dbLabel, style = MaterialTheme.typography.labelSmall)
                        }
                        Slider(
                            value = levelMb.toFloat(),
                            onValueChange = { viewModel.setBandLevel(idx, it.toInt()) },
                            valueRange = hwInfo.minLevelMb.toFloat()..hwInfo.maxLevelMb.toFloat(),
                            enabled = isByHand
                        )
                    }

                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(stringResource(R.string.eq_bass_boost), style = MaterialTheme.typography.bodyMedium)
                        Text("${settings.bassBoostStrength / 10}%", style = MaterialTheme.typography.labelSmall)
                    }
                    Slider(
                        value = settings.bassBoostStrength.toFloat(),
                        onValueChange = { viewModel.setBassBoost(it.toInt()) },
                        valueRange = 0f..1000f,
                        enabled = isByHand
                    )
                }
            }

            // ReplayGain & Gapless card
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(stringResource(R.string.eq_replay_gain), style = MaterialTheme.typography.titleMedium)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ReplayGainMode.entries.forEach { mode ->
                            FilterChip(
                                selected = settings.replayGainMode == mode,
                                onClick = { viewModel.setReplayGainMode(mode) },
                                label = { Text(stringResource(mode.nameRes)) }
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(stringResource(R.string.eq_preamp), style = MaterialTheme.typography.bodyMedium)
                        Text(
                            String.format(Locale.US, "%+.1f dB", settings.replayGainPreampDb),
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                    Slider(
                        value = settings.replayGainPreampDb,
                        onValueChange = viewModel::setReplayGainPreamp,
                        valueRange = -12f..12f,
                        enabled = settings.replayGainMode != ReplayGainMode.OFF
                    )

                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(stringResource(R.string.eq_gapless), style = MaterialTheme.typography.titleMedium)
                        Switch(
                            checked = settings.gaplessEnabled,
                            onCheckedChange = viewModel::setGaplessEnabled
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun EqPreset.label(): String = nameRes?.let { stringResource(it) } ?: displayName

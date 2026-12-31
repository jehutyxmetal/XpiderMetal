package com.jehutyx.apps.xpidermetal.ui.settings

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jehutyx.apps.xpidermetal.R
import com.jehutyx.apps.xpidermetal.core.model.HeadsetAction
import com.jehutyx.apps.xpidermetal.core.model.HeadsetSettings
import com.jehutyx.apps.xpidermetal.player.HeadsetButton
import com.jehutyx.apps.xpidermetal.ui.skin.AlertDialog
import com.jehutyx.apps.xpidermetal.ui.skin.Checkbox
import com.jehutyx.apps.xpidermetal.ui.skin.RadioButton
import com.jehutyx.apps.xpidermetal.ui.skin.Switch
import com.jehutyx.apps.xpidermetal.ui.skin.TextButton

private enum class HeadsetDialog { IGNORE_PLAY, DOUBLE_PRESS, TRIPLE_PRESS }

@Composable
internal fun HeadsetSettingsContent(viewModel: SettingsViewModel) {
    val loaded by viewModel.headsetSettings.collectAsStateWithLifecycle()
    val settings = loaded ?: return
    var dialog by remember { mutableStateOf<HeadsetDialog?>(null) }
    val change = viewModel::updateHeadsetSettings

    HeadsetGroup(R.string.headset_disconnect) {
        ToggleRow(
            title = stringResource(R.string.headset_pause),
            detail = stringResource(R.string.headset_pause_desc),
            isOn = settings.pauseOnDisconnect,
            onChange = { isOn -> change { it.copy(pauseOnDisconnect = isOn) } }
        )
    }

    HeadsetGroup(R.string.headset_connect) {
        BluetoothRows(settings, change)
        ToggleRow(
            title = stringResource(R.string.headset_resume_wired),
            detail = stringResource(R.string.headset_resume_wired_desc),
            isOn = settings.resumeOnWired,
            onChange = { isOn -> change { it.copy(resumeOnWired = isOn) } }
        )
        ToggleRow(
            title = stringResource(R.string.headset_resume_only),
            detail = stringResource(R.string.headset_resume_only_desc),
            isOn = settings.resumeOnlyAfterDisconnect,
            isEnabled = settings.resumesOnConnect,
            isCheckbox = true,
            onChange = { isOn -> change { it.copy(resumeOnlyAfterDisconnect = isOn) } }
        )
    }

    HeadsetGroup(R.string.headset_autoplay) {
        ChoiceRow(R.string.headset_ignore_play, ignorePlayLabel(settings.ignorePlaySeconds)) { dialog = HeadsetDialog.IGNORE_PLAY }
        Note(R.string.headset_ignore_play_desc)
    }

    HeadsetGroup(R.string.headset_button) {
        ChoiceRow(R.string.headset_double_press, stringResource(settings.doublePress.label)) { dialog = HeadsetDialog.DOUBLE_PRESS }
        ChoiceRow(R.string.headset_triple_press, stringResource(settings.triplePress.label)) { dialog = HeadsetDialog.TRIPLE_PRESS }
        Note(R.string.headset_fast_forward)
        Note(R.string.headset_gap, "%.1f".format(HeadsetButton.MAX_GAP_MS / 1_000f))
        Note(R.string.headset_button_note)
    }

    val close = { dialog = null }
    when (dialog) {
        HeadsetDialog.IGNORE_PLAY -> ChoiceDialog(
            R.string.headset_ignore_play, HeadsetSettings.IGNORE_PLAY_OPTIONS, settings.ignorePlaySeconds, { ignorePlayLabel(it) },
            onSelect = { seconds -> change { it.copy(ignorePlaySeconds = seconds) } }, onDismiss = close
        )
        HeadsetDialog.DOUBLE_PRESS -> ChoiceDialog(
            R.string.headset_double_press, HeadsetAction.entries, settings.doublePress, { stringResource(it.label) },
            onSelect = { action -> change { it.copy(doublePress = action) } }, onDismiss = close
        )
        HeadsetDialog.TRIPLE_PRESS -> ChoiceDialog(
            R.string.headset_triple_press, HeadsetAction.entries, settings.triplePress, { stringResource(it.label) },
            onSelect = { action -> change { it.copy(triplePress = action) } }, onDismiss = close
        )
        null -> Unit
    }
}

/** Android only tells a closed app about Bluetooth with a permission. Without it, it still works while the app is open. */
@Composable
private fun BluetoothRows(settings: HeadsetSettings, change: ((HeadsetSettings) -> HeadsetSettings) -> Unit) {
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    var isAllowed by remember { mutableStateOf(context.canSeeBluetooth()) }
    LifecycleResumeEffect(Unit) {
        isAllowed = context.canSeeBluetooth()
        onPauseOrDispose { }
    }
    var wasDenied by remember { mutableStateOf(false) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        isAllowed = it
        wasDenied = !it
    }
    val ask = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) launcher.launch(Manifest.permission.BLUETOOTH_CONNECT)
    }

    ToggleRow(
        title = stringResource(R.string.headset_resume_bluetooth),
        detail = stringResource(R.string.headset_resume_bluetooth_desc),
        isOn = settings.resumeOnBluetooth,
        onChange = { isOn ->
            change { it.copy(resumeOnBluetooth = isOn) }
            if (isOn && !isAllowed) ask()
        }
    )
    if (settings.resumeOnBluetooth && !isAllowed) {
        Note(R.string.headset_permission_missing)
        TextButton(
            onClick = {
                val canAskAgain = activity != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                    activity.shouldShowRequestPermissionRationale(Manifest.permission.BLUETOOTH_CONNECT)
                // After two refusals Android doesn't ask anymore
                if (wasDenied && !canAskAgain) {
                    context.startActivity(
                        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
                    )
                } else {
                    ask()
                }
            }
        ) { Text(stringResource(R.string.headset_permission_allow).uppercase()) }
    }
}

internal tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

private fun Context.canSeeBluetooth(): Boolean = Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
    ContextCompat.checkSelfPermission(this, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED

@Composable
private fun HeadsetGroup(@StringRes title: Int, content: @Composable () -> Unit) {
    Column(modifier = Modifier.padding(bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        GroupLabel(stringResource(title))
        content()
    }
}

@Composable
private fun ToggleRow(
    title: String,
    detail: String,
    isOn: Boolean,
    onChange: (Boolean) -> Unit,
    isEnabled: Boolean = true,
    isCheckbox: Boolean = false
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(
                value = isOn, enabled = isEnabled, role = if (isCheckbox) Role.Checkbox else Role.Switch, onValueChange = onChange
            )
            .heightIn(min = 64.dp)
            .padding(vertical = 8.dp)
            .alpha(if (isEnabled) 1f else 0.4f),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(detail, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (isCheckbox) Checkbox(checked = isOn, onCheckedChange = null) else Switch(checked = isOn, onCheckedChange = null)
    }
}

@Composable
private fun ChoiceRow(@StringRes title: Int, value: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .heightIn(min = 56.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(stringResource(title), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Text(value.uppercase(), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun Note(@StringRes text: Int, vararg args: Any) {
    Text(
        text = stringResource(text, *args),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

@Composable
private fun <T> ChoiceDialog(
    @StringRes title: Int,
    options: List<T>,
    selected: T,
    label: @Composable (T) -> String,
    onSelect: (T) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(title)) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                options.forEach { option ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .selectable(
                                selected = option == selected,
                                role = Role.RadioButton,
                                onClick = {
                                    onSelect(option)
                                    onDismiss()
                                }
                            )
                            .heightIn(min = 48.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        RadioButton(selected = option == selected, onClick = null)
                        Text(label(option), style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel).uppercase()) } }
    )
}

@Composable
private fun ignorePlayLabel(seconds: Int): String =
    if (seconds == 0) stringResource(R.string.headset_ignore_play_off) else stringResource(R.string.headset_ignore_play_seconds, seconds)

@get:StringRes
private val HeadsetAction.label: Int
    get() = when (this) {
        HeadsetAction.NEXT -> R.string.headset_action_next
        HeadsetAction.PREVIOUS -> R.string.headset_action_previous
        HeadsetAction.FORWARD -> R.string.headset_action_forward
        HeadsetAction.REWIND -> R.string.headset_action_rewind
        HeadsetAction.SHUFFLE -> R.string.headset_action_shuffle
        HeadsetAction.FAVORITE -> R.string.headset_action_favorite
        HeadsetAction.NONE -> R.string.headset_action_none
    }

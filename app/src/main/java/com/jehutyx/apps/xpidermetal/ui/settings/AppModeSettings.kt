package com.jehutyx.apps.xpidermetal.ui.settings

import android.content.ActivityNotFoundException
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jehutyx.apps.xpidermetal.R
import com.jehutyx.apps.xpidermetal.core.model.HomeAction
import com.jehutyx.apps.xpidermetal.core.model.HomeLayout
import com.jehutyx.apps.xpidermetal.core.model.HomeSection
import com.jehutyx.apps.xpidermetal.ui.components.LocalAppMode
import com.jehutyx.apps.xpidermetal.ui.components.ModePicker
import com.jehutyx.apps.xpidermetal.ui.components.OptionRow
import com.jehutyx.apps.xpidermetal.ui.skin.Button
import com.jehutyx.apps.xpidermetal.ui.skin.OutlinedButton
import com.jehutyx.apps.xpidermetal.ui.skin.TextButton

internal const val REPOSITORY = "https://github.com/jehutyxmetal/XpiderMetal"
private const val LATEST_RELEASE = "$REPOSITORY/releases/latest"

@Composable
internal fun ModeSettings(viewModel: SettingsViewModel) {
    ModePicker(LocalAppMode.current, viewModel::setAppMode)
    OutlinedButton(onClick = viewModel::repeatWelcome, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.welcome_again)) }
}

/** What Home shows, and in what order. */
@Composable
internal fun HomeLayoutSettings(viewModel: SettingsViewModel) {
    val current by viewModel.homeLayout.collectAsStateWithLifecycle()
    val layout = current ?: return
    val mode = LocalAppMode.current
    Text(
        text = stringResource(R.string.home_edit_desc),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    GroupLabel(stringResource(R.string.home_edit_actions))
    OrderEditor(order = layout.actions, label = { labelOf(it) }, onReorder = { viewModel.setHomeLayout(layout.copy(actions = it)) })
    GroupLabel(stringResource(R.string.home_edit_sections))
    OrderEditor(
        order = layout.sections.filter { mode.isAdvanced || !it.isAdvanced },
        label = { labelOf(it) },
        onReorder = { viewModel.setHomeLayout(layout.reordered(it, mode)) },
        isVisible = { it !in layout.hidden },
        onVisibility = { section, isVisible -> viewModel.setHomeLayout(layout.withVisibility(section, isVisible)) }
    )
    TextButton(onClick = { viewModel.setHomeLayout(HomeLayout()) }) { Text(stringResource(R.string.home_edit_reset)) }
}

@Composable
private fun labelOf(action: HomeAction): String = stringResource(
    when (action) {
        HomeAction.SURPRISE -> R.string.surprise_me
        HomeAction.SEARCH -> R.string.home_search
        HomeAction.EQUALIZER -> R.string.nav_equalizer
        HomeAction.SLEEP -> R.string.sleep_timer
    }
)

@Composable
private fun labelOf(section: HomeSection): String = stringResource(
    when (section) {
        HomeSection.CONTINUE -> R.string.home_continue
        HomeSection.VIS -> R.string.vis_title
        HomeSection.MODES -> R.string.home_modes
        HomeSection.RECENT -> R.string.home_recent
        HomeSection.FAVORITES -> R.string.home_favorites
        HomeSection.REDISCOVER -> R.string.home_rediscover
        HomeSection.TOTALS -> R.string.home_totals
    }
)

/** Where the app comes from, to give it to somebody else. */
@Composable
internal fun ShareContent() {
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    val clipboard = LocalClipboardManager.current
    val message = stringResource(R.string.share_message, REPOSITORY, LATEST_RELEASE)
    val noApp = stringResource(R.string.share_no_app)
    // Throws when no app can open web pages
    val open = { url: String ->
        runCatching { uriHandler.openUri(url) }.onFailure { Toast.makeText(context, noApp, Toast.LENGTH_SHORT).show() }
        Unit
    }
    Text(stringResource(R.string.share_desc), style = MaterialTheme.typography.bodyLarge)
    Button(
        onClick = {
            val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, message)
            try {
                context.startActivity(Intent.createChooser(send, null))
            } catch (_: ActivityNotFoundException) {
                Toast.makeText(context, noApp, Toast.LENGTH_SHORT).show()
            }
        },
        modifier = Modifier.fillMaxWidth()
    ) { Text(stringResource(R.string.share_action)) }
    OptionRow(Icons.Outlined.Code, stringResource(R.string.share_repository), { open(REPOSITORY) }, REPOSITORY.removePrefix("https://"), contentPadding = PaddingValues(0.dp))
    OptionRow(Icons.Outlined.Download, stringResource(R.string.share_release), { open(LATEST_RELEASE) }, LATEST_RELEASE.removePrefix("https://"), contentPadding = PaddingValues(0.dp))
    GroupLabel(stringResource(R.string.share_obtainium))
    Text(stringResource(R.string.share_obtainium_desc), style = MaterialTheme.typography.bodyMedium)
    SelectionContainer { Text(REPOSITORY, style = MaterialTheme.typography.bodyLarge) }
    OutlinedButton(onClick = { clipboard.setText(AnnotatedString(REPOSITORY)) }, modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.share_obtainium_copy))
    }
}

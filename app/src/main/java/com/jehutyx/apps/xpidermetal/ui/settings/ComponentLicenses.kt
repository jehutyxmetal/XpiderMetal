package com.jehutyx.apps.xpidermetal.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.outlined.TextFields
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.jehutyx.apps.xpidermetal.R
import com.jehutyx.apps.xpidermetal.core.model.AppComponent
import com.jehutyx.apps.xpidermetal.core.model.AppComponents
import com.jehutyx.apps.xpidermetal.core.model.ComponentKind
import com.jehutyx.apps.xpidermetal.core.model.licenseParagraphs
import com.jehutyx.apps.xpidermetal.ui.components.OptionRow
import com.jehutyx.apps.xpidermetal.ui.skin.ModalBottomSheet
import com.jehutyx.apps.xpidermetal.ui.skin.OutlinedButton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** What the app is made with. Each one opens its license. */
@Composable
internal fun ComponentList() {
    var openIndex by rememberSaveable { mutableStateOf<Int?>(null) }

    Column(modifier = Modifier.fillMaxWidth()) {
        GroupLabel(stringResource(R.string.about_components))
        Text(
            text = stringResource(R.string.about_components_desc),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 4.dp, bottom = 8.dp)
        )
        AppComponents.forEachIndexed { index, component ->
            OptionRow(
                icon = when (component.kind) {
                    ComponentKind.LIBRARY -> Icons.Outlined.Extension
                    ComponentKind.FONT -> Icons.Outlined.TextFields
                    ComponentKind.AI_MODEL -> Icons.Outlined.AutoAwesome
                },
                title = component.label(),
                detail = component.license.displayName,
                value = component.version,
                onClick = { openIndex = index },
                contentPadding = PaddingValues(0.dp)
            )
        }
    }

    openIndex?.let(AppComponents::getOrNull)?.let { LicenseSheet(it, onDismiss = { openIndex = null }) }
}

@Composable
private fun AppComponent.label(): String = name ?: stringResource(R.string.component_androidx)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LicenseSheet(component: AppComponent, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    val license = component.license
    val paragraphs by produceState(emptyList<String>(), license) {
        value = license.asset?.let { asset ->
            withContext(Dispatchers.IO) {
                licenseParagraphs(context.assets.open(asset).bufferedReader().use { it.readText() })
            }
        }.orEmpty()
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = license.asset != null)
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding(),
            contentPadding = PaddingValues(start = 24.dp, end = 24.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = listOfNotNull(component.label(), component.version).joinToString(" "),
                        style = MaterialTheme.typography.titleLarge
                    )
                    Text(license.displayName, style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = component.copyright,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (component.kind == ComponentKind.AI_MODEL) {
                        Text(
                            text = stringResource(R.string.component_downloaded),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    OutlinedButton(
                        onClick = { runCatching { uriHandler.openUri(component.url) } },
                        modifier = Modifier.padding(top = 8.dp)
                    ) {
                        Text(stringResource(R.string.component_website))
                    }
                }
            }
            if (license.asset == null) {
                item {
                    Text(stringResource(R.string.component_terms_online), style = MaterialTheme.typography.bodyMedium)
                    OutlinedButton(
                        onClick = { runCatching { uriHandler.openUri(license.url) } },
                        modifier = Modifier.padding(top = 8.dp)
                    ) {
                        Text(stringResource(R.string.component_terms))
                    }
                }
            }
            items(paragraphs) { Text(it, style = MaterialTheme.typography.bodyMedium) }
        }
    }
}

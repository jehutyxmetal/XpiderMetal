package com.jehutyx.apps.xpidermetal.ui.settings

import android.content.ActivityNotFoundException
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.BookmarkAdd
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FileOpen
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jehutyx.apps.xpidermetal.R
import com.jehutyx.apps.xpidermetal.core.model.CoverMotion
import com.jehutyx.apps.xpidermetal.core.model.Look
import com.jehutyx.apps.xpidermetal.core.model.LookFile
import com.jehutyx.apps.xpidermetal.core.model.OwnBuild
import com.jehutyx.apps.xpidermetal.core.model.PresetBuild
import com.jehutyx.apps.xpidermetal.core.model.ThemeMode
import com.jehutyx.apps.xpidermetal.ui.lyrics.family
import com.jehutyx.apps.xpidermetal.ui.lyrics.label
import com.jehutyx.apps.xpidermetal.ui.player.label
import com.jehutyx.apps.xpidermetal.ui.skin.AlertDialog
import com.jehutyx.apps.xpidermetal.ui.skin.Button
import com.jehutyx.apps.xpidermetal.ui.skin.DropdownMenu
import com.jehutyx.apps.xpidermetal.ui.skin.ModalBottomSheet
import com.jehutyx.apps.xpidermetal.ui.skin.OutlinedButton
import com.jehutyx.apps.xpidermetal.ui.skin.OutlinedTextField
import com.jehutyx.apps.xpidermetal.ui.skin.TextButton
import com.jehutyx.apps.xpidermetal.ui.skin.destructiveColor
import com.jehutyx.apps.xpidermetal.ui.theme.HuicholScheme
import com.jehutyx.apps.xpidermetal.ui.theme.LocalXpiderTokens
import com.jehutyx.apps.xpidermetal.ui.theme.MetalFixedDarkScheme
import com.jehutyx.apps.xpidermetal.ui.theme.NothingDarkScheme
import java.util.UUID
import kotlinx.coroutines.launch

@get:StringRes
internal val PresetBuild.label: Int
    get() = when (this) {
        PresetBuild.XPIDER -> R.string.build_xpider
        PresetBuild.BLACK_FROST -> R.string.build_black_frost
        PresetBuild.DOOM_RITUAL -> R.string.build_doom_ritual
        PresetBuild.TOXIC_THRASH -> R.string.build_toxic_thrash
        PresetBuild.BLOOD_STORM -> R.string.build_blood_storm
        PresetBuild.DEMO_TAPE -> R.string.build_demo_tape
        PresetBuild.NEON_NIGHT -> R.string.build_neon_night
        PresetBuild.PARCHMENT -> R.string.build_parchment
        PresetBuild.WIXARIKA -> R.string.build_wixarika
    }

/** Null if it is none of them. */
@Composable
internal fun nameOf(look: Look, own: List<OwnBuild>): String? =
    own.find { it.look.normalized() == look }?.name ?: PresetBuild.entries.find { it.look.normalized() == look }?.let { stringResource(it.label) }

/** The looks of the app, those that come with it and those of the user. */
@Composable
internal fun BuildsSettings(viewModel: SettingsViewModel) {
    val look by viewModel.look.collectAsStateWithLifecycle()
    val own by viewModel.ownBuilds.collectAsStateWithLifecycle()
    var edited by remember { mutableStateOf<OwnBuild?>(null) }
    var isCreating by remember { mutableStateOf(false) }
    var isKeeping by remember { mutableStateOf(false) }
    var deleted by remember { mutableStateOf<OwnBuild?>(null) }
    val files = rememberBuildFiles(viewModel)
    val now = look ?: return
    val quiet = MaterialTheme.colorScheme.onSurfaceVariant

    Text(stringResource(R.string.builds_desc), style = MaterialTheme.typography.bodyMedium, color = quiet)
    Button(
        onClick = { isCreating = true },
        modifier = Modifier.fillMaxWidth()
    ) {
        Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
        Text(stringResource(R.string.build_create).uppercase(), modifier = Modifier.padding(start = 8.dp))
    }
    val kept = own.find { it.look.normalized() == now }
    OutlinedButton(onClick = { isKeeping = true }, enabled = kept == null, modifier = Modifier.fillMaxWidth()) {
        Icon(Icons.Outlined.BookmarkAdd, contentDescription = null, modifier = Modifier.size(18.dp))
        Text(stringResource(R.string.build_keep_now).uppercase(), modifier = Modifier.padding(start = 8.dp))
    }
    if (kept != null) Text(stringResource(R.string.build_kept_as, kept.name), style = MaterialTheme.typography.bodySmall, color = quiet)
    OutlinedButton(onClick = files.load, modifier = Modifier.fillMaxWidth()) {
        Icon(Icons.Outlined.FileOpen, contentDescription = null, modifier = Modifier.size(18.dp))
        Text(stringResource(R.string.build_load).uppercase(), modifier = Modifier.padding(start = 8.dp))
    }
    Text(stringResource(R.string.build_files_desc), style = MaterialTheme.typography.bodySmall, color = quiet)
    if (own.isNotEmpty()) {
        Text(stringResource(R.string.builds_own).uppercase(), style = MaterialTheme.typography.labelMedium, color = quiet)
        own.forEach { build ->
            BuildCard(build.name, build.look, isSelected = build.look.normalized() == now, onSelect = { viewModel.applyLook(build.look) }) {
                IconButton(onClick = { edited = build }) {
                    Icon(Icons.Outlined.Edit, contentDescription = stringResource(R.string.build_edit, build.name))
                }
                BuildMenu(build.name, build.look, files, onDelete = { deleted = build })
            }
        }
    }
    Text(stringResource(R.string.builds_preset).uppercase(), style = MaterialTheme.typography.labelMedium, color = quiet)
    PresetBuild.entries.forEach { build ->
        val name = stringResource(build.label)
        BuildCard(name, build.look, build.look.normalized() == now, onSelect = { viewModel.applyLook(build.look) }) {
            BuildMenu(name, build.look, files)
        }
    }

    edited?.let { build ->
        // The same one while it is open, even if the song changes
        val cover = remember { viewModel.currentCover ?: SAMPLE_COVER }
        BuildEditor(
            build = build,
            cover = cover,
            onSave = {
                edited = null
                viewModel.saveBuild(it)
            },
            onDismiss = { edited = null }
        )
    }
    if (isCreating) {
        val cover = remember { viewModel.currentCover ?: SAMPLE_COVER }
        BuildAssistant(
            first = remember { now },
            cover = cover,
            onSave = {
                isCreating = false
                viewModel.saveBuild(it)
            },
            onDismiss = { isCreating = false }
        )
    }
    if (isKeeping) {
        KeepLookDialog(
            look = now,
            onSave = { name ->
                isKeeping = false
                viewModel.saveBuild(OwnBuild(UUID.randomUUID().toString(), name, now))
            },
            onDismiss = { isKeeping = false }
        )
    }
    deleted?.let { build ->
        AlertDialog(
            onDismissRequest = { deleted = null },
            title = { Text(stringResource(R.string.build_delete, build.name)) },
            text = { Text(stringResource(R.string.build_delete_desc)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        deleted = null
                        viewModel.deleteBuild(build)
                    }
                ) { Text(stringResource(R.string.delete), color = destructiveColor()) }
            },
            dismissButton = { TextButton({ deleted = null }) { Text(stringResource(R.string.cancel)) } }
        )
    }
}

private class BuildFiles(val load: () -> Unit, val download: (String, Look) -> Unit, val share: (String, Look) -> Unit)

@Composable
private fun rememberBuildFiles(viewModel: SettingsViewModel): BuildFiles {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    // Android can close the app while the place is chosen
    var written by rememberSaveable { mutableStateOf("") }
    fun tell(text: String) = Toast.makeText(context, text, Toast.LENGTH_LONG).show()
    val creator = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null && written.isNotEmpty()) scope.launch {
            tell(context.getString(if (LookFiles.save(context, uri, written)) R.string.build_saved else R.string.build_not_saved))
        }
    }
    val opener = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) scope.launch {
            val read = uris.mapNotNull { LookFiles.read(context, it) }
            val added = if (read.isEmpty()) 0 else viewModel.addBuilds(read, context.getString(R.string.build_unnamed))
            val resources = context.resources
            val invalid = uris.size - read.size
            val repeated = read.size - added
            tell(
                listOfNotNull(
                    if (added > 0) resources.getQuantityString(R.plurals.build_loaded, added, added) else null,
                    if (repeated > 0) resources.getQuantityString(R.plurals.build_repeated, repeated, repeated) else null,
                    if (invalid > 0) resources.getQuantityString(R.plurals.build_invalid, invalid, invalid) else null
                ).joinToString("\n")
            )
        }
    }
    fun launch(action: () -> Unit) = try {
        action()
    } catch (_: ActivityNotFoundException) {
        tell(context.getString(R.string.lyrics_file_no_picker))
    }
    return BuildFiles(
        // Some apps don't know the type of the .json that they keep, and any other would hide them
        load = { launch { opener.launch(arrayOf("*/*")) } },
        download = { name, look ->
            written = LookFile.write(name, look)
            launch { creator.launch(LookFile.fileName(name)) }
        },
        share = { name, look ->
            scope.launch {
                val chooser = LookFiles.chooser(context, name, LookFile.write(name, look))
                if (chooser == null) tell(context.getString(R.string.build_not_saved)) else context.startActivity(chooser)
            }
        }
    )
}

@Composable
private fun BuildMenu(name: String, look: Look, files: BuildFiles, onDelete: (() -> Unit)? = null) {
    var isOpen by remember { mutableStateOf(false) }
    @Composable
    fun Option(icon: ImageVector, @StringRes label: Int, onClick: () -> Unit) = DropdownMenuItem(
        text = { Text(stringResource(label)) },
        leadingIcon = { Icon(icon, contentDescription = null) },
        onClick = {
            isOpen = false
            onClick()
        }
    )
    Box {
        IconButton(onClick = { isOpen = true }) { Icon(Icons.Outlined.MoreVert, contentDescription = stringResource(R.string.build_options, name)) }
        DropdownMenu(expanded = isOpen, onDismissRequest = { isOpen = false }) {
            Option(Icons.Outlined.Download, R.string.build_download) { files.download(name, look) }
            Option(Icons.Outlined.Share, R.string.build_share) { files.share(name, look) }
            if (onDelete != null) Option(Icons.Outlined.Delete, R.string.delete, onDelete)
        }
    }
}

@Composable
private fun BuildCard(name: String, look: Look, isSelected: Boolean, onSelect: () -> Unit, actions: @Composable () -> Unit = {}) {
    val shape = RoundedCornerShape(LocalXpiderTokens.current.radiusCard)
    val line = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .border(if (isSelected) 2.dp else 1.dp, line, shape)
            .selectable(isSelected, role = Role.RadioButton, onClick = onSelect)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Swatch(look)
        Column(Modifier.weight(1f)) {
            Text(name, style = MaterialTheme.typography.titleMedium.copy(fontFamily = look.lyricsFont.family), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                summaryOf(look),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (isSelected) Icon(Icons.Outlined.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        actions()
    }
}

@Composable
private fun summaryOf(look: Look): String = listOfNotNull(
    look.palette?.takeIf { look.theme == ThemeMode.CUSTOM }?.name ?: stringResource(look.theme.label),
    stringResource(look.frame.label),
    look.effect?.let { stringResource(it.label) },
    look.motion.takeIf { it != CoverMotion.NONE }?.let { stringResource(it.label) },
    look.visualizer.takeIf { look.hasVisualizer }?.let { stringResource(it.label) },
    stringResource(look.progress.label),
    stringResource(look.lyricsFont.label)
).joinToString(" · ")

/** The colors of its theme. Those that follow the cover or the wallpaper show the ones of now. */
@Composable
private fun Swatch(look: Look) {
    val scheme = when (look.theme) {
        ThemeMode.NOTHING -> NothingDarkScheme
        ThemeMode.METAL_DARK -> MetalFixedDarkScheme
        ThemeMode.HUICHOL -> HuicholScheme
        else -> MaterialTheme.colorScheme
    }
    val palette = look.palette?.takeIf { look.theme == ThemeMode.CUSTOM }
    val colors = when {
        palette != null -> listOf(palette.backgroundArgb, palette.primaryArgb, palette.secondaryArgb).map { Color(it) }
        look.theme == ThemeMode.NOTHING -> listOf(scheme.background, scheme.primary, NothingRed)
        else -> listOf(scheme.background, scheme.primary, scheme.tertiary)
    }
    Box(
        modifier = Modifier.size(48.dp).background(colors[0], CircleShape).border(1.dp, MaterialTheme.colorScheme.outline, CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Box(Modifier.size(14.dp).background(colors[1], CircleShape))
            Box(Modifier.size(14.dp).background(colors[2], CircleShape))
        }
    }
}

/** Everything that a build has. Nothing changes in the app until it is saved. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BuildEditor(build: OwnBuild, cover: String, onSave: (OwnBuild) -> Unit, onDismiss: () -> Unit) {
    var name by remember { mutableStateOf(build.name) }
    var look by remember { mutableStateOf(build.look) }
    var isPreviewed by remember { mutableStateOf(false) }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxHeight().imePadding().navigationBarsPadding()) {
            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp)
            ) {
                item {
                    NameField(name) { name = it }
                }
                lookOptions(look, cover) { look = it }
            }
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton({ isPreviewed = true }, Modifier.fillMaxWidth()) {
                    Icon(Icons.Outlined.Visibility, contentDescription = null, modifier = Modifier.size(18.dp))
                    Text(stringResource(R.string.build_preview).uppercase(), modifier = Modifier.padding(start = 8.dp))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onDismiss, Modifier.weight(1f)) { Text(stringResource(R.string.cancel).uppercase()) }
                    Button(
                        onClick = { onSave(build.copy(name = name.trim(), look = look.normalized())) },
                        enabled = name.isNotBlank(),
                        modifier = Modifier.weight(1f)
                    ) { Text(stringResource(R.string.save).uppercase()) }
                }
            }
        }
    }
    if (isPreviewed) LookPreview(look.normalized(), cover, name.trim()) { isPreviewed = false }
}

@Composable
private fun NameField(name: String, onChange: (String) -> Unit) = OutlinedTextField(
    value = name,
    onValueChange = { onChange(it.take(LookFile.MAX_NAME)) },
    label = { Text(stringResource(R.string.build_name)) },
    singleLine = true,
    modifier = Modifier.fillMaxWidth()
)

/** What is seen now becomes a build. It only needs a name. */
@Composable
private fun KeepLookDialog(look: Look, onSave: (String) -> Unit, onDismiss: () -> Unit) {
    var name by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.build_keep_now)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(summaryOf(look), style = MaterialTheme.typography.bodySmall)
                NameField(name) { name = it }
            }
        },
        confirmButton = { TextButton({ onSave(name.trim()) }, enabled = name.isNotBlank()) { Text(stringResource(R.string.save)) } },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(R.string.cancel)) } }
    )
}

/** Makes a build one part at a time, always with what it looks like. The last step gives it a name. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BuildAssistant(first: Look, cover: String, onSave: (OwnBuild) -> Unit, onDismiss: () -> Unit) {
    val parts = LookPart.entries
    var step by remember { mutableIntStateOf(0) }
    var name by remember { mutableStateOf("") }
    var look by remember { mutableStateOf(first) }
    var isPreviewed by remember { mutableStateOf(false) }
    val part = parts.getOrNull(step)
    val quiet = MaterialTheme.colorScheme.onSurfaceVariant
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxHeight().imePadding().navigationBarsPadding()) {
            Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.build_step, step + 1, parts.size + 1).uppercase(), style = MaterialTheme.typography.labelMedium, color = quiet)
                LinearProgressIndicator(progress = { (step + 1f) / (parts.size + 1) }, modifier = Modifier.fillMaxWidth())
                Text(stringResource(part?.title ?: R.string.build_part_name), style = MaterialTheme.typography.titleLarge)
                Text(stringResource(part?.hint ?: R.string.build_part_name_hint), style = MaterialTheme.typography.bodyMedium, color = quiet)
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(150.dp)
                        .clip(RoundedCornerShape(LocalXpiderTokens.current.radiusCard))
                        .clickable(onClickLabel = stringResource(R.string.build_preview), role = Role.Button) { isPreviewed = true }
                ) {
                    LookMiniature(look.normalized(), cover)
                    Icon(
                        Icons.Outlined.Visibility, contentDescription = stringResource(R.string.build_preview), tint = Color.White,
                        modifier = Modifier.align(Alignment.TopEnd).padding(8.dp).background(Color.Black.copy(alpha = 0.6f), CircleShape).padding(6.dp).size(18.dp)
                    )
                }
            }
            // Each step begins at its top
            key(step) {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(20.dp)
                ) {
                    if (part != null) lookOptions(look, cover, only = part, first = first) { look = it }
                    else {
                        item { NameField(name) { name = it } }
                        item { Text(summaryOf(look.normalized()), style = MaterialTheme.typography.bodyMedium, color = quiet) }
                    }
                }
            }
            Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton({ if (step == 0) onDismiss() else step-- }, Modifier.weight(1f)) {
                    Text(stringResource(if (step == 0) R.string.cancel else R.string.previous).uppercase())
                }
                Button(
                    onClick = { if (part != null) step++ else onSave(OwnBuild(UUID.randomUUID().toString(), name.trim(), look.normalized())) },
                    enabled = part != null || name.isNotBlank(),
                    modifier = Modifier.weight(1f)
                ) { Text(stringResource(if (part != null) R.string.next else R.string.save).uppercase()) }
            }
        }
    }
    if (isPreviewed) LookPreview(look.normalized(), cover, name.trim()) { isPreviewed = false }
}

/** The other themes put their own color in its place. */
private val NothingRed = Color(0xFFD71921)

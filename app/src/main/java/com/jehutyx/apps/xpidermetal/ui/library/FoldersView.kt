package com.jehutyx.apps.xpidermetal.ui.library

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.RemoveCircleOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.jehutyx.apps.xpidermetal.R
import com.jehutyx.apps.xpidermetal.core.model.FolderItem
import com.jehutyx.apps.xpidermetal.ui.skin.HorizontalDivider
import com.jehutyx.apps.xpidermetal.ui.skin.OutlinedButton
import com.jehutyx.apps.xpidermetal.ui.skin.TextButton
import com.jehutyx.apps.xpidermetal.ui.theme.LocalXpiderTokens

@Composable
internal fun FoldersView(
    folders: List<FolderItem>,
    removedFolders: List<FolderItem>,
    isGrid: Boolean,
    onOpen: (FolderItem) -> Unit,
    onAdd: () -> Unit,
    onRemove: (FolderItem) -> Unit,
    onRestore: (FolderItem) -> Unit
) {
    val tokens = LocalXpiderTokens.current
    if (isGrid) {
        CoverGrid {
            item(key = "add", span = { GridItemSpan(maxLineSpan) }) { AddFolderButton(onAdd) }
            items(folders, key = { "folder:${it.path}" }) { folder ->
                CoverCard(
                    title = folder.displayName,
                    detail = pluralStringResource(R.plurals.tracks, folder.trackCount, folder.trackCount),
                    coverUri = folder.coverUri,
                    placeholder = Icons.Outlined.Folder,
                    titleLines = 2,
                    onClick = { onOpen(folder) }
                ) {
                    CoverButton(
                        icon = Icons.Outlined.RemoveCircleOutline,
                        description = stringResource(R.string.folder_remove, folder.displayName),
                        modifier = Modifier.align(Alignment.BottomEnd)
                    ) { onRemove(folder) }
                }
            }
            if (removedFolders.isNotEmpty()) {
                item(key = "removed", span = { GridItemSpan(maxLineSpan) }) { RemovedFoldersTitle() }
                items(removedFolders, key = { "removed:${it.path}" }, span = { GridItemSpan(maxLineSpan) }) { folder ->
                    RemovedFolderRow(folder, onRestore)
                }
            }
        }
        return
    }
    LazyColumn(contentPadding = PaddingValues(bottom = tokens.floatingPlayerSpace)) {
        item(key = "add") { AddFolderButton(onAdd, Modifier.padding(horizontal = tokens.spaceMd)) }

        items(folders, key = { "folder:${it.path}" }) { folder ->
            FolderRow(folder = folder, onClick = { onOpen(folder) }) {
                if (folder.hasSafWriteAccess) {
                    Icon(
                        imageVector = Icons.Outlined.LockOpen,
                        contentDescription = stringResource(R.string.saf_authorized),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                RemoveFolderButton(folder, onRemove)
            }
        }

        if (removedFolders.isNotEmpty()) {
            item(key = "removed") { RemovedFoldersTitle(Modifier.padding(horizontal = tokens.spaceMd)) }
            items(removedFolders, key = { "removed:${it.path}" }) { RemovedFolderRow(it, onRestore) }
        }
    }
}

@Composable
private fun AddFolderButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    OutlinedButton(
        onClick = onClick,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 12.dp)
            .heightIn(min = 48.dp)
    ) {
        Icon(Icons.Outlined.CreateNewFolder, contentDescription = null)
        Spacer(Modifier.width(LocalXpiderTokens.current.spaceSm))
        Text(stringResource(R.string.folder_add).uppercase())
    }
}

@Composable
private fun RemoveFolderButton(folder: FolderItem, onRemove: (FolderItem) -> Unit) {
    IconButton(onClick = { onRemove(folder) }) {
        Icon(
            imageVector = Icons.Outlined.RemoveCircleOutline,
            contentDescription = stringResource(R.string.folder_remove, folder.displayName),
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun RemovedFoldersTitle(modifier: Modifier = Modifier) {
    Column(modifier = modifier.padding(top = 32.dp, bottom = LocalXpiderTokens.current.spaceSm)) {
        Text(
            text = stringResource(R.string.folders_removed).uppercase(),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = stringResource(R.string.folders_removed_note),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun RemovedFolderRow(folder: FolderItem, onRestore: (FolderItem) -> Unit) {
    FolderRow(folder = folder, onClick = null) {
        TextButton(onClick = { onRestore(folder) }) {
            Text(stringResource(R.string.folder_restore).uppercase())
        }
    }
}

/** Without [onClick] the folder is not in the library, and it is drawn dimmed. */
@Composable
private fun FolderRow(folder: FolderItem, onClick: (() -> Unit)?, trailing: @Composable () -> Unit) {
    val tokens = LocalXpiderTokens.current
    val titleColor: Color =
        if (onClick != null) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(start = tokens.spaceMd, end = tokens.spaceXs, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(Icons.Outlined.Folder, contentDescription = null, tint = titleColor)
        Spacer(Modifier.width(tokens.spaceMd))
        Column(Modifier.weight(1f)) {
            Text(
                text = folder.displayName,
                style = MaterialTheme.typography.titleMedium,
                color = titleColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = pluralStringResource(R.plurals.tracks, folder.trackCount, folder.trackCount) +
                    " · " + folder.path.ifBlank { "/" },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        trailing()
    }
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
}

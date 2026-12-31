package com.jehutyx.apps.xpidermetal.ui.library

import com.jehutyx.apps.xpidermetal.ui.navigation.MenuButton
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SelectAll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.jehutyx.apps.xpidermetal.R
import com.jehutyx.apps.xpidermetal.ui.components.grouped
import com.jehutyx.apps.xpidermetal.ui.skin.HorizontalDivider
import com.jehutyx.apps.xpidermetal.ui.theme.LocalXpiderTokens

/**
 * One row for everything above the list: what is shown and how much of it, the search (which opens
 * in place) and the [actions] of the current section.
 */
@Composable
internal fun LibraryToolbar(
    query: String,
    onQueryChange: (String) -> Unit,
    onBack: (() -> Unit)?,
    summary: @Composable RowScope.() -> Unit,
    actions: @Composable RowScope.() -> Unit
) {
    val tokens = LocalXpiderTokens.current
    var searchOpen by rememberSaveable { mutableStateOf(false) }
    val closeSearch = {
        searchOpen = false
        onQueryChange("")
    }

    Box(modifier = Modifier.statusBarsPadding()) {
        if (searchOpen) {
            BackHandler(onBack = closeSearch)
            SearchField(query = query, onQueryChange = onQueryChange, onClose = closeSearch)
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(TOOLBAR_HEIGHT)
                    .padding(horizontal = tokens.spaceXs),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (onBack == null) {
                    MenuButton()
                } else {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = stringResource(R.string.back))
                    }
                }
                Row(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    content = summary
                )
                IconButton(onClick = { searchOpen = true }) {
                    Icon(Icons.Outlined.Search, contentDescription = stringResource(R.string.search_hint))
                }
                actions()
            }
        }
    }
}

/** In place of the toolbar while several songs are being chosen. */
@Composable
internal fun SelectionToolbar(
    count: Int,
    onClose: () -> Unit,
    onSelectAll: () -> Unit,
    actions: @Composable RowScope.() -> Unit
) {
    BackHandler(onBack = onClose)
    Row(
        modifier = Modifier
            .statusBarsPadding()
            .fillMaxWidth()
            .height(TOOLBAR_HEIGHT)
            .padding(horizontal = LocalXpiderTokens.current.spaceXs),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(onClick = onClose) {
            Icon(Icons.Outlined.Close, contentDescription = stringResource(R.string.cancel))
        }
        Text(
            text = pluralStringResource(R.plurals.selected_songs, count, count),
            style = MaterialTheme.typography.titleLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        IconButton(onClick = onSelectAll) {
            Icon(Icons.Outlined.SelectAll, contentDescription = stringResource(R.string.select_all))
        }
        actions()
    }
}

/** The hero number of the screen, with its unit and detail stacked beside it. */
@Composable
internal fun RowScope.CountSummary(count: Int, label: String, detail: String) {
    Text(
        text = grouped(count),
        style = MaterialTheme.typography.displaySmall,
        color = MaterialTheme.colorScheme.onBackground,
        maxLines = 1
    )
    SummaryLines(title = label.uppercase(), detail = detail, titleIsLabel = true)
}

@Composable
internal fun RowScope.SummaryLines(title: String, detail: String, titleIsLabel: Boolean = false) {
    Column(modifier = Modifier.weight(1f)) {
        Text(
            text = title,
            style = if (titleIsLabel) MaterialTheme.typography.labelMedium else MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = detail.uppercase(),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun SearchField(query: String, onQueryChange: (String) -> Unit, onClose: () -> Unit) {
    // The filtered library comes back later than the next letter
    var text by remember { mutableStateOf(query) }
    val focusRequester = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    LaunchedEffect(Unit) { focusRequester.requestFocus() }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(TOOLBAR_HEIGHT)
            .padding(start = LocalXpiderTokens.current.spaceMd, end = LocalXpiderTokens.current.spaceXs)
    ) {
        Row(
            modifier = Modifier.align(Alignment.Center),
            verticalAlignment = Alignment.CenterVertically
        ) {
            BasicTextField(
                value = text,
                onValueChange = {
                    text = it
                    onQueryChange(it)
                },
                singleLine = true,
                textStyle = MaterialTheme.typography.titleLarge.copy(color = MaterialTheme.colorScheme.onBackground),
                cursorBrush = SolidColor(LocalXpiderTokens.current.signal),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
                modifier = Modifier
                    .weight(1f)
                    .focusRequester(focusRequester),
                decorationBox = { field ->
                    if (text.isEmpty()) {
                        Text(
                            text = stringResource(R.string.search_hint),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    field()
                }
            )
            IconButton(onClick = onClose) {
                Icon(Icons.Outlined.Close, contentDescription = stringResource(R.string.close_search))
            }
        }
        HorizontalDivider(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(end = 12.dp),
            color = MaterialTheme.colorScheme.onBackground
        )
    }
}

private val TOOLBAR_HEIGHT = 64.dp

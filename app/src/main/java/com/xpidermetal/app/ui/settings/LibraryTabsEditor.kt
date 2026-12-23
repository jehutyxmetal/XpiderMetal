package com.xpidermetal.app.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DragHandle
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.xpidermetal.app.R
import com.xpidermetal.app.core.model.LibraryTab
import com.xpidermetal.app.core.model.LibraryTabs
import com.xpidermetal.app.ui.library.tabLabel
import kotlin.math.roundToInt

/** Drag by the handle to reorder, and switch off to hide. */
@Composable
internal fun LibraryTabsEditor(tabs: LibraryTabs, onChange: (LibraryTabs) -> Unit) {
    // While dragging the order only changes here; it is saved on release
    var draft by remember { mutableStateOf(tabs) }
    var dragged by remember { mutableStateOf<LibraryTab?>(null) }
    var dragOffset by remember { mutableFloatStateOf(0f) }
    val save by rememberUpdatedState(onChange)
    val rowHeightPx = with(LocalDensity.current) { ROW_HEIGHT.toPx() }

    LaunchedEffect(tabs) { if (dragged == null) draft = tabs }

    fun commit(changed: LibraryTabs) {
        draft = changed
        save(changed)
    }

    fun endDrag() {
        dragged = null
        dragOffset = 0f
        save(draft)
    }

    Column {
        draft.order.forEachIndexed { index, tab ->
            key(tab) {
                val isDragged = dragged == tab
                val isVisible = tab !in draft.hidden
                val label = tabLabel(tab)
                val moveUp = stringResource(R.string.move_up)
                val moveDown = stringResource(R.string.move_down)
                val reorder = stringResource(R.string.reorder_tab, label)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(ROW_HEIGHT)
                        .zIndex(if (isDragged) 1f else 0f)
                        .offset { IntOffset(0, if (isDragged) dragOffset.roundToInt() else 0) }
                        .background(
                            if (isDragged) MaterialTheme.colorScheme.surfaceVariant else MaterialTheme.colorScheme.background
                        ),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(ROW_HEIGHT)
                            .semantics {
                                contentDescription = reorder
                                customActions = listOf(
                                    CustomAccessibilityAction(moveUp) { commit(draft.moved(index, index - 1)); true },
                                    CustomAccessibilityAction(moveDown) { commit(draft.moved(index, index + 1)); true }
                                )
                            }
                            .pointerInput(tab) {
                                detectVerticalDragGestures(
                                    onDragStart = {
                                        dragged = tab
                                        dragOffset = 0f
                                    },
                                    onDragEnd = ::endDrag,
                                    onDragCancel = ::endDrag
                                ) { change, amount ->
                                    change.consume()
                                    dragOffset += amount
                                    val from = draft.order.indexOf(tab)
                                    val steps = (dragOffset / rowHeightPx).roundToInt()
                                    val to = (from + steps).coerceIn(draft.order.indices)
                                    if (to != from) {
                                        draft = draft.moved(from, to)
                                        dragOffset -= (to - from) * rowHeightPx
                                    }
                                }
                            }
                    ) {
                        Icon(
                            Icons.Outlined.DragHandle,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Text(
                        text = label,
                        style = MaterialTheme.typography.titleMedium,
                        color = if (isVisible) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                    Switch(
                        checked = isVisible,
                        onCheckedChange = { commit(draft.withVisibility(tab, it)) },
                        enabled = !isVisible || draft.canHide(tab),
                        modifier = Modifier.semantics { contentDescription = label }
                    )
                }
            }
        }
    }
}

private val ROW_HEIGHT = 60.dp

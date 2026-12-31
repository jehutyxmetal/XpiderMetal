package com.jehutyx.apps.xpidermetal.ui.settings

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
import com.jehutyx.apps.xpidermetal.R
import com.jehutyx.apps.xpidermetal.core.model.LibraryTabs
import com.jehutyx.apps.xpidermetal.ui.library.tabLabel
import com.jehutyx.apps.xpidermetal.ui.skin.Switch
import com.jehutyx.apps.xpidermetal.ui.theme.LocalXpiderTokens
import kotlin.math.roundToInt

/** Drag by the handle to reorder, and switch off to hide. */
@Composable
internal fun LibraryTabsEditor(tabs: LibraryTabs, onChange: (LibraryTabs) -> Unit) {
    OrderEditor(
        order = tabs.order,
        label = { tabLabel(it) },
        onReorder = { onChange(tabs.copy(order = it)) },
        isVisible = { it !in tabs.hidden },
        canHide = tabs::canHide,
        onVisibility = { tab, isVisible -> onChange(tabs.withVisibility(tab, isVisible)) }
    )
}

/** @param onVisibility null for those that can't be hidden */
@Composable
internal fun <T : Any> OrderEditor(
    order: List<T>,
    label: @Composable (T) -> String,
    onReorder: (List<T>) -> Unit,
    isVisible: (T) -> Boolean = { true },
    canHide: (T) -> Boolean = { true },
    onVisibility: ((T, Boolean) -> Unit)? = null
) {
    // While dragging the order only changes here; it is saved on release
    var draft by remember { mutableStateOf(order) }
    var dragged by remember { mutableStateOf<T?>(null) }
    var dragOffset by remember { mutableFloatStateOf(0f) }
    val save by rememberUpdatedState(onReorder)
    val rowHeightPx = with(LocalDensity.current) { ROW_HEIGHT.toPx() }

    LaunchedEffect(order) { if (dragged == null) draft = order }

    fun move(from: Int, to: Int) {
        if (to in draft.indices) draft = draft.toMutableList().apply { add(to, removeAt(from)) }
    }

    fun endDrag() {
        dragged = null
        dragOffset = 0f
        save(draft)
    }

    Column {
        draft.forEachIndexed { index, item ->
            key(item) {
                val isDragged = dragged == item
                val isShown = isVisible(item)
                val name = label(item)
                val moveUp = stringResource(R.string.move_up)
                val moveDown = stringResource(R.string.move_down)
                val reorder = stringResource(R.string.reorder_tab, name)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(ROW_HEIGHT)
                        .zIndex(if (isDragged) 1f else 0f)
                        .offset { IntOffset(0, if (isDragged) dragOffset.roundToInt() else 0) }
                        .background(
                            if (isDragged) MaterialTheme.colorScheme.surfaceVariant else LocalXpiderTokens.current.screen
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
                                    CustomAccessibilityAction(moveUp) { move(index, index - 1); save(draft); true },
                                    CustomAccessibilityAction(moveDown) { move(index, index + 1); save(draft); true }
                                )
                            }
                            .pointerInput(item) {
                                detectVerticalDragGestures(
                                    onDragStart = {
                                        dragged = item
                                        dragOffset = 0f
                                    },
                                    onDragEnd = ::endDrag,
                                    onDragCancel = ::endDrag
                                ) { change, amount ->
                                    change.consume()
                                    dragOffset += amount
                                    val from = draft.indexOf(item)
                                    val steps = (dragOffset / rowHeightPx).roundToInt()
                                    val to = (from + steps).coerceIn(draft.indices)
                                    if (to != from) {
                                        move(from, to)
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
                        text = name,
                        style = MaterialTheme.typography.titleMedium,
                        color = if (isShown) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                    if (onVisibility != null) {
                        Switch(
                            checked = isShown,
                            onCheckedChange = { onVisibility(item, it) },
                            enabled = !isShown || canHide(item),
                            modifier = Modifier.semantics { contentDescription = name }
                        )
                    }
                }
            }
        }
    }
}

private val ROW_HEIGHT = 60.dp

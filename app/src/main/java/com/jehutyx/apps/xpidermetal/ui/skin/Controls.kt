@file:OptIn(ExperimentalMaterial3Api::class)

/**
 * The controls of the app. They are those of Material with the same names and parameters, and with the Huichol theme they get
 * its look. The screens import them from here instead of from Material.
 */
package com.jehutyx.apps.xpidermetal.ui.skin

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.ButtonColors
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DividerDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SelectableChipColors
import androidx.compose.material3.SheetState
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.TextFieldColors
import androidx.compose.material3.TopAppBarColors
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.jehutyx.apps.xpidermetal.ui.theme.Beads
import com.jehutyx.apps.xpidermetal.ui.theme.LocalXpiderTokens
import androidx.compose.material3.AlertDialog as PlainAlertDialog
import androidx.compose.material3.Button as PlainButton
import androidx.compose.material3.Card as PlainCard
import androidx.compose.material3.CenterAlignedTopAppBar as PlainCenterAlignedTopAppBar
import androidx.compose.material3.Checkbox as PlainCheckbox
import androidx.compose.material3.DropdownMenu as PlainDropdownMenu
import androidx.compose.material3.FilterChip as PlainFilterChip
import androidx.compose.material3.HorizontalDivider as PlainHorizontalDivider
import androidx.compose.material3.ModalBottomSheet as PlainModalBottomSheet
import androidx.compose.material3.OutlinedButton as PlainOutlinedButton
import androidx.compose.material3.OutlinedTextField as PlainOutlinedTextField
import androidx.compose.material3.RadioButton as PlainRadioButton
import androidx.compose.material3.Slider as PlainSlider
import androidx.compose.material3.Switch as PlainSwitch
import androidx.compose.material3.TextButton as PlainTextButton
import androidx.compose.material3.TopAppBar as PlainTopAppBar

private const val DISABLED = 0.38f
private val PanelShape = RoundedCornerShape(16.dp)
private val FieldShape = RoundedCornerShape(10.dp)

/** Of the buttons that only have text: those of a dialog say what they do with it. */
private val LocalTextButtonColor = compositionLocalOf { Color.Unspecified }

private val isHuichol: Boolean @Composable get() = LocalXpiderTokens.current.isHuichol

@Composable
fun Button(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: Shape? = null,
    colors: ButtonColors? = null,
    contentPadding: PaddingValues = ButtonDefaults.ContentPadding,
    content: @Composable RowScope.() -> Unit
) {
    if (!isHuichol) {
        return PlainButton(onClick, modifier, enabled, shape ?: ButtonDefaults.shape, colors ?: ButtonDefaults.buttonColors(), contentPadding = contentPadding, content = content)
    }
    PlainButton(
        onClick, modifier, enabled, shape ?: SlantedShape,
        colors ?: ButtonDefaults.buttonColors(
            containerColor = Beads.Green, contentColor = Beads.Obsidian,
            disabledContainerColor = Color(0xFF1C1129), disabledContentColor = Color(0xFF9A93A6)
        ),
        contentPadding = contentPadding
    ) {
        // One with its own shape is round, and has no room for it
        if (shape == null) {
            FretGem(if (enabled) Color(0xFF00A152) else Color(0xFF4B5563))
            Spacer(Modifier.width(8.dp))
        }
        content()
    }
}

@Composable
fun OutlinedButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    colors: ButtonColors? = null,
    border: BorderStroke? = null,
    contentPadding: PaddingValues = ButtonDefaults.ContentPadding,
    content: @Composable RowScope.() -> Unit
) {
    if (!isHuichol) {
        return PlainOutlinedButton(
            onClick, modifier, enabled, colors = colors ?: ButtonDefaults.outlinedButtonColors(),
            border = border ?: ButtonDefaults.outlinedButtonBorder(enabled), contentPadding = contentPadding, content = content
        )
    }
    PlainOutlinedButton(
        onClick, modifier, enabled, SlantedShape,
        colors ?: ButtonDefaults.outlinedButtonColors(containerColor = Beads.Panel.copy(alpha = 0.88f), contentColor = Beads.Turquoise),
        border = border ?: BorderStroke(2.dp, if (enabled) (colors?.contentColor ?: Beads.Turquoise) else Color(0xFF4B5563)),
        contentPadding = contentPadding, content = content
    )
}

@Composable
fun TextButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    contentPadding: PaddingValues = ButtonDefaults.TextButtonContentPadding,
    content: @Composable RowScope.() -> Unit
) = PlainTextButton(
    onClick, modifier, enabled, colors = ButtonDefaults.textButtonColors(contentColor = LocalTextButtonColor.current),
    contentPadding = contentPadding, content = content
)

@Composable
fun Switch(checked: Boolean, onCheckedChange: ((Boolean) -> Unit)?, modifier: Modifier = Modifier, enabled: Boolean = true) {
    if (!isHuichol) return PlainSwitch(checked, onCheckedChange, modifier, enabled = enabled)
    PlainSwitch(
        checked, onCheckedChange, modifier,
        // The white line around the bead
        thumbContent = { Box(Modifier.fillMaxSize().border(2.dp, Color.White, CircleShape)) },
        enabled = enabled,
        colors = SwitchDefaults.colors(
            checkedThumbColor = Beads.Green, checkedTrackColor = Color(0xFF06323A), checkedBorderColor = Beads.Turquoise,
            uncheckedThumbColor = Beads.Crimson, uncheckedTrackColor = Beads.Panel, uncheckedBorderColor = Color(0xFF7A8494)
        )
    )
}

@Composable
fun Checkbox(checked: Boolean, onCheckedChange: ((Boolean) -> Unit)?, modifier: Modifier = Modifier, enabled: Boolean = true) {
    if (!isHuichol) return PlainCheckbox(checked, onCheckedChange, modifier, enabled)
    val touch = if (onCheckedChange == null) Modifier else Modifier.minimumInteractiveComponentSize().toggleable(
        checked, remember { MutableInteractionSource() }, ripple(bounded = false, radius = 20.dp), enabled, Role.Checkbox, onCheckedChange
    )
    Box(modifier.then(touch).alpha(if (enabled) 1f else DISABLED), Alignment.Center) {
        val shape = RoundedCornerShape(4.dp)
        Box(
            Modifier
                .then(if (checked) Modifier.glow(Beads.Green, 20.dp) else Modifier)
                .size(22.dp)
                .background(if (checked) Beads.Green else Beads.Panel, shape)
                .border(2.dp, if (checked) Color.White else Beads.Sun.copy(alpha = 0.7f), shape),
            Alignment.Center
        ) {
            if (checked) Icon(Icons.Filled.Check, contentDescription = null, tint = Beads.Obsidian, modifier = Modifier.size(16.dp))
        }
    }
}

@Composable
fun RadioButton(selected: Boolean, onClick: (() -> Unit)?, modifier: Modifier = Modifier, enabled: Boolean = true) {
    if (!isHuichol) return PlainRadioButton(selected, onClick, modifier, enabled)
    val touch = if (onClick == null) Modifier else Modifier.minimumInteractiveComponentSize().selectable(
        selected, remember { MutableInteractionSource() }, ripple(bounded = false, radius = 20.dp), enabled, Role.RadioButton, onClick
    )
    Box(modifier.then(touch).alpha(if (enabled) 1f else DISABLED), Alignment.Center) {
        Box(
            Modifier
                .then(if (selected) Modifier.glow(Beads.Turquoise, 20.dp) else Modifier)
                .size(22.dp)
                .background(Beads.Panel, CircleShape)
                .border(2.dp, if (selected) Color.White else Beads.Turquoise.copy(alpha = 0.7f), CircleShape),
            Alignment.Center
        ) {
            if (selected) Box(Modifier.size(10.dp).background(Beads.Sun, CircleShape))
        }
    }
}

@Composable
fun OutlinedTextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    readOnly: Boolean = false,
    textStyle: TextStyle = LocalTextStyle.current,
    label: @Composable (() -> Unit)? = null,
    placeholder: @Composable (() -> Unit)? = null,
    leadingIcon: @Composable (() -> Unit)? = null,
    trailingIcon: @Composable (() -> Unit)? = null,
    supportingText: @Composable (() -> Unit)? = null,
    isError: Boolean = false,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    singleLine: Boolean = false,
    maxLines: Int = if (singleLine) 1 else Int.MAX_VALUE,
    minLines: Int = 1
) {
    PlainOutlinedTextField(
        value, onValueChange, modifier, enabled, readOnly, textStyle, label, placeholder, leadingIcon, trailingIcon,
        supportingText = supportingText, isError = isError, visualTransformation = visualTransformation, keyboardOptions = keyboardOptions,
        keyboardActions = keyboardActions, singleLine = singleLine, maxLines = maxLines, minLines = minLines,
        shape = fieldShape(), colors = fieldColors()
    )
}

/** For when the place of the cursor matters. */
@Composable
fun OutlinedTextField(
    value: TextFieldValue,
    onValueChange: (TextFieldValue) -> Unit,
    modifier: Modifier = Modifier,
    label: @Composable (() -> Unit)? = null,
    isError: Boolean = false,
    singleLine: Boolean = false
) = PlainOutlinedTextField(
    value, onValueChange, modifier, label = label, isError = isError, singleLine = singleLine, shape = fieldShape(), colors = fieldColors()
)

@Composable
private fun fieldShape(): Shape = if (isHuichol) FieldShape else OutlinedTextFieldDefaults.shape

@Composable
private fun fieldColors(): TextFieldColors {
    if (!isHuichol) return OutlinedTextFieldDefaults.colors()
    val field = Beads.Obsidian.copy(alpha = 0.9f)
    return OutlinedTextFieldDefaults.colors(
        focusedContainerColor = field, unfocusedContainerColor = field, errorContainerColor = field, disabledContainerColor = field,
        focusedBorderColor = Beads.Turquoise, unfocusedBorderColor = Beads.Sun.copy(alpha = 0.55f), errorBorderColor = Beads.Crimson,
        unfocusedLabelColor = Beads.Sun, cursorColor = Beads.Peyote
    )
}

@Composable
fun Slider(
    value: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    valueRange: ClosedFloatingPointRange<Float> = 0f..1f,
    steps: Int = 0,
    onValueChangeFinished: (() -> Unit)? = null
) {
    if (!isHuichol) return PlainSlider(value, onValueChange, modifier, enabled, valueRange, steps, onValueChangeFinished)
    PlainSlider(
        value, onValueChange, modifier, enabled, onValueChangeFinished,
        steps = steps,
        valueRange = valueRange,
        thumb = {
            Box(
                Modifier
                    .then(if (enabled) Modifier.glow(Beads.Turquoise, 20.dp) else Modifier)
                    .size(22.dp)
                    .background(Color.White, CircleShape)
                    .border(3.dp, if (enabled) Beads.Peyote else Color(0xFF4B5563), CircleShape)
            )
        },
        track = { state ->
            val span = state.valueRange.endInclusive - state.valueRange.start
            val fraction = if (span == 0f) 0f else ((state.value - state.valueRange.start) / span).coerceIn(0f, 1f)
            Box(
                Modifier.fillMaxWidth().height(8.dp).alpha(if (enabled) 1f else DISABLED).drawBehind {
                    val y = size.height / 2
                    val colors = Brush.horizontalGradient(listOf(Beads.Cobalt, Beads.Turquoise, Beads.Sun, Beads.Peyote))
                    val from = Offset(y, y)
                    drawLine(Color(0xFF34254A), from, Offset(size.width - y, y), size.height, StrokeCap.Round)
                    if (fraction > 0f) drawLine(colors, from, Offset((size.width * fraction).coerceIn(y, size.width - y), y), size.height, StrokeCap.Round)
                }
            )
        }
    )
}

@Composable
fun AlertDialog(
    onDismissRequest: () -> Unit,
    confirmButton: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    dismissButton: @Composable (() -> Unit)? = null,
    icon: @Composable (() -> Unit)? = null,
    title: @Composable (() -> Unit)? = null,
    text: @Composable (() -> Unit)? = null
) {
    if (!isHuichol) return PlainAlertDialog(onDismissRequest, confirmButton, modifier, dismissButton, icon, title, text)
    PlainAlertDialog(
        onDismissRequest = onDismissRequest,
        confirmButton = { CompositionLocalProvider(LocalTextButtonColor provides Beads.Green, content = confirmButton) },
        modifier = modifier.border(beadBorder(), PanelShape),
        dismissButton = dismissButton?.let { { CompositionLocalProvider(LocalTextButtonColor provides Color(0xFFD1D5DB), content = it) } },
        icon = icon,
        title = title,
        text = text?.let { { CompositionLocalProvider(LocalTextButtonColor provides Color.Unspecified, content = it) } },
        shape = PanelShape,
        containerColor = Beads.Panel,
        iconContentColor = Beads.Turquoise,
        titleContentColor = Beads.Sun,
        textContentColor = Color(0xFFD1D5DB)
    )
}

@Composable
fun ModalBottomSheet(
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    sheetState: SheetState = rememberModalBottomSheetState(),
    content: @Composable ColumnScope.() -> Unit
) {
    if (!isHuichol) return PlainModalBottomSheet(onDismissRequest, modifier, sheetState, content = content)
    val beads = rememberBeadBrush()
    PlainModalBottomSheet(
        onDismissRequest, modifier, sheetState,
        containerColor = Beads.Panel,
        contentColor = Color.White,
        scrimColor = Color(0xD105020A),
        dragHandle = {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.fillMaxWidth().height(4.dp).background(beads))
                Row(Modifier.padding(vertical = 14.dp), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    Beads.Row.forEach { Box(Modifier.size(7.dp).background(it, CircleShape)) }
                }
            }
        },
        content = content
    )
}

@Composable
fun FilterChip(
    selected: Boolean,
    onClick: () -> Unit,
    label: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    colors: SelectableChipColors? = null
) {
    if (!isHuichol) return PlainFilterChip(selected, onClick, label, modifier, enabled, colors = colors ?: FilterChipDefaults.filterChipColors())
    PlainFilterChip(
        selected, onClick, label, modifier, enabled,
        shape = CircleShape,
        colors = FilterChipDefaults.filterChipColors(
            containerColor = Beads.Panel.copy(alpha = 0.88f), labelColor = Color.White,
            selectedContainerColor = Color(0xFF3A2F06), selectedLabelColor = Beads.Sun, selectedLeadingIconColor = Beads.Sun
        ),
        border = BorderStroke(if (selected) 2.dp else 1.dp, if (selected) Beads.Sun else Color.White.copy(alpha = 0.3f))
    )
}

@Composable
fun Card(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    if (!isHuichol) return PlainCard(modifier, content = content)
    PlainCard(
        modifier, PanelShape, CardDefaults.cardColors(containerColor = Beads.Panel.copy(alpha = 0.88f), contentColor = Color.White),
        border = cardBorder(null, isSmall = true), content = content
    )
}

/** Over what is behind the screens. Red is what goes back. */
@Composable
private fun huicholBar() = TopAppBarDefaults.topAppBarColors(
    containerColor = Color.Transparent, scrolledContainerColor = Beads.Panel, navigationIconContentColor = Beads.CrimsonText,
    titleContentColor = Color.White, actionIconContentColor = Beads.Turquoise
)

@Composable
fun TopAppBar(title: @Composable () -> Unit, navigationIcon: @Composable () -> Unit = {}, actions: @Composable RowScope.() -> Unit = {}) {
    if (!isHuichol) return PlainTopAppBar(title, navigationIcon = navigationIcon, actions = actions)
    PlainTopAppBar({ Box(Modifier.yarn()) { title() } }, navigationIcon = navigationIcon, actions = actions, colors = huicholBar())
}

@Composable
fun CenterAlignedTopAppBar(title: @Composable () -> Unit, colors: TopAppBarColors) =
    PlainCenterAlignedTopAppBar(title, colors = if (isHuichol) huicholBar() else colors)

@Composable
fun DropdownMenu(expanded: Boolean, onDismissRequest: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    if (!isHuichol) return PlainDropdownMenu(expanded, onDismissRequest, content = content)
    PlainDropdownMenu(expanded, onDismissRequest, shape = FieldShape, border = BorderStroke(1.5.dp, Beads.Turquoise.copy(alpha = 0.7f)), content = content)
}

/** With the Huichol theme, a row of tiny golden beads. */
@Composable
fun HorizontalDivider(modifier: Modifier = Modifier, thickness: Dp = DividerDefaults.Thickness, color: Color = DividerDefaults.color) {
    if (!isHuichol) return PlainHorizontalDivider(modifier, thickness, color)
    Box(
        modifier.fillMaxWidth().height(2.dp).drawBehind {
            drawLine(
                Beads.Sun.copy(alpha = 0.45f), Offset(0f, center.y), Offset(size.width, center.y), 2.dp.toPx(), StrokeCap.Round,
                PathEffect.dashPathEffect(floatArrayOf(0.1f, 6.dp.toPx()))
            )
        }
    )
}

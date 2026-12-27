package com.eveningoutpost.dexdrip.modernhome.alerts

import com.eveningoutpost.dexdrip.modernhome.shakeOn
import com.eveningoutpost.dexdrip.glucomate.ui.anim.rememberHaptics
import com.eveningoutpost.dexdrip.glucomate.ui.anim.pressClickable
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TimePickerDefaults
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eveningoutpost.dexdrip.glucomate.ui.components.GMToggle
import com.eveningoutpost.dexdrip.glucomate.ui.components.Mono
import com.eveningoutpost.dexdrip.glucomate.ui.theme.GlucoMateTheme
import com.eveningoutpost.dexdrip.glucomate.ui.theme.Radius
import com.eveningoutpost.dexdrip.glucomate.ui.theme.Space
import com.eveningoutpost.dexdrip.glucomate.ui.theme.Touch
import com.eveningoutpost.dexdrip.glucomate.ui.theme.Type

/*
 * Fork: building blocks shared by the snooze, alert list and alert editor screens, in the
 * same style as the new home screen (its header, cards and toggles).
 */

/** A full screen with the home screen's header and a back arrow, and a scrolling column of cards. */
@Composable
fun AlertScreenFrame(title: String, onBack: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    val c = GlucoMateTheme.colors
    val density = LocalDensity.current
    val top = with(density) { WindowInsets.statusBars.getTop(this).toDp() }
    val bottom = with(density) { WindowInsets.navigationBars.getBottom(this).toDp() }
    BackHandler(onBack = onBack)
    Column(Modifier.fillMaxSize().background(c.background).imePadding()) {
        Spacer(Modifier.height(top))
        Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(horizontal = Space.lg), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(48.dp).clip(RoundedCornerShape(Radius.pill)).pressClickable(onClick = onBack)
                .semantics { role = Role.Button; contentDescription = "Back" }, contentAlignment = Alignment.Center) {
                Text("‹", fontSize = 28.sp, color = c.textPrimary)
            }
            Spacer(Modifier.width(Space.xs))
            Column {
                Text("GLUCOMATE", fontSize = 9.sp, color = c.textDim, letterSpacing = 2.5.sp, fontWeight = FontWeight.SemiBold)
                Text(title, fontSize = 22.sp, fontWeight = FontWeight.SemiBold, color = c.textPrimary,
                    maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.semantics { heading() })
            }
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = Space.lg)
            .padding(top = Space.sm, bottom = bottom + Space.xxl), verticalArrangement = Arrangement.spacedBy(Space.md)) {
            content()
        }
    }
}

/** A thin line between rows inside a card. */
@Composable
fun RowLine() {
    Box(Modifier.padding(horizontal = Space.lg).fillMaxWidth().height(1.dp).background(GlucoMateTheme.colors.border))
}

/** Plain explanatory text inside a card. */
@Composable
fun CardNote(text: String, color: Color? = null) {
    Text(text, fontSize = Type.bodySm, color = color ?: GlucoMateTheme.colors.textSecondary, lineHeight = 18.sp,
        modifier = Modifier.padding(horizontal = Space.lg, vertical = Space.sm))
}

/** A setting that is on or off: the whole row toggles. */
@Composable
fun SwitchRow(label: String, detail: String? = null, checked: Boolean, enabled: Boolean = true, onChange: (Boolean) -> Unit) {
    val c = GlucoMateTheme.colors
    val haptics = rememberHaptics()
    Row(Modifier.fillMaxWidth().heightIn(min = Touch.row)
        .then(if (enabled) Modifier.pressClickable(pressedScale = 0.99f) { haptics.tick(); onChange(!checked) } else Modifier)
        .semantics(mergeDescendants = true) { role = Role.Switch; contentDescription = label + if (checked) ", on" else ", off" }
        .alpha(if (enabled) 1f else 0.45f)
        .padding(horizontal = Space.lg, vertical = Space.sm), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = Space.md)) {
            Text(label, fontSize = Type.body, fontWeight = FontWeight.Medium, color = c.textPrimary)
            if (detail != null) Text(detail, fontSize = Type.caption, color = c.textSecondary)
        }
        GMToggle(checked = checked, onColor = c.inRange) { if (enabled) { haptics.tick(); onChange(it) } }
    }
}

/** A setting with a current value on the right; tap to change it. */
@Composable
fun ValueRow(label: String, value: String, detail: String? = null, enabled: Boolean = true, valueColor: Color? = null, onClick: () -> Unit) {
    val c = GlucoMateTheme.colors
    Row(Modifier.fillMaxWidth().heightIn(min = Touch.row)
        .then(if (enabled) Modifier.pressClickable(pressedScale = 0.99f, onClick = onClick) else Modifier)
        .semantics(mergeDescendants = true) { role = Role.Button }
        .alpha(if (enabled) 1f else 0.45f)
        .padding(horizontal = Space.lg, vertical = Space.sm), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = Space.md)) {
            Text(label, fontSize = Type.body, fontWeight = FontWeight.Medium, color = c.textPrimary)
            if (detail != null) Text(detail, fontSize = Type.caption, color = c.textSecondary)
        }
        Text(value, fontSize = Type.body, color = valueColor ?: c.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false))
        if (enabled) Text("›", fontSize = 22.sp, color = c.textDim, modifier = Modifier.padding(start = Space.sm))
    }
}

/** A labelled text box, optionally with a unit after it. */
@Composable
fun FieldRow(label: String, value: String, onChange: (String) -> Unit, suffix: String? = null, numeric: Boolean = false,
             enabled: Boolean = true, placeholder: String? = null) {
    val c = GlucoMateTheme.colors
    Column(Modifier.fillMaxWidth().padding(horizontal = Space.lg, vertical = Space.sm)) {
        Text(label, fontSize = Type.caption, fontWeight = FontWeight.SemiBold, color = c.textSecondary)
        Spacer(Modifier.height(Space.xs))
        TextField(
            value = value, onValueChange = onChange, enabled = enabled, singleLine = true,
            modifier = Modifier.fillMaxWidth(),
            textStyle = androidx.compose.ui.text.TextStyle(fontSize = 17.sp, fontFamily = if (numeric) Mono else null),
            placeholder = if (placeholder != null) ({ Text(placeholder, color = c.textDim) }) else null,
            suffix = if (suffix != null) ({ Text(suffix, color = c.textSecondary, fontSize = Type.body) }) else null,
            keyboardOptions = if (numeric) KeyboardOptions(keyboardType = KeyboardType.Decimal) else KeyboardOptions.Default,
            shape = RoundedCornerShape(Radius.sm),
            colors = TextFieldDefaults.colors(
                focusedContainerColor = c.elevated, unfocusedContainerColor = c.elevated, disabledContainerColor = c.elevated,
                focusedTextColor = c.textPrimary, unfocusedTextColor = c.textPrimary, disabledTextColor = c.textSecondary,
                cursorColor = c.inRange, focusedIndicatorColor = c.inRange, unfocusedIndicatorColor = Color.Transparent,
                disabledIndicatorColor = Color.Transparent),
        )
    }
}

/** A large button for a screen's main actions. Shakes when [shake] goes up (an action that was refused). */
@Composable
fun WideButton(label: String, color: Color, dim: Color, modifier: Modifier = Modifier, shake: Int = 0, onClick: () -> Unit) {
    Box(modifier.fillMaxWidth().shakeOn(shake).heightIn(min = Touch.row).clip(RoundedCornerShape(Radius.md)).background(dim)
        .border(1.dp, color.copy(alpha = 0.35f), RoundedCornerShape(Radius.md))
        .pressClickable(onClick = onClick).semantics { role = Role.Button }
        .padding(horizontal = Space.md, vertical = Space.sm), contentAlignment = Alignment.Center) {
        Text(label, fontSize = Type.body, fontWeight = FontWeight.SemiBold, color = color, maxLines = 2)
    }
}

/** A small pill button for use inside a row. */
@Composable
fun PillButton(label: String, color: Color, onClick: () -> Unit) {
    Box(Modifier.heightIn(min = Touch.min).clip(RoundedCornerShape(Radius.pill)).pressClickable(onClick = onClick)
        .semantics { role = Role.Button }, contentAlignment = Alignment.Center) {
        Text(label, fontSize = Type.caption, fontWeight = FontWeight.SemiBold, color = color,
            modifier = Modifier.clip(RoundedCornerShape(Radius.pill)).background(color.copy(alpha = 0.12f))
                .padding(horizontal = Space.md, vertical = Space.xs + 2.dp))
    }
}

/** Pick one of a list (snooze lengths, sound types). [initial] is the index shown selected. */
@Composable
fun ChoiceDialog(title: String, options: List<String>, initial: Int, confirmLabel: String = "OK",
                 onPick: (Int) -> Unit, onDismiss: () -> Unit) {
    val c = GlucoMateTheme.colors
    var selected by remember { mutableIntStateOf(initial.coerceIn(0, (options.size - 1).coerceAtLeast(0))) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.card, titleContentColor = c.textPrimary, textContentColor = c.textPrimary,
        title = { Text(title, fontSize = 18.sp, fontWeight = FontWeight.SemiBold) },
        text = {
            Column(Modifier.heightIn(max = 380.dp).verticalScroll(rememberScrollState())) {
                options.forEachIndexed { i, option ->
                    Row(Modifier.fillMaxWidth().heightIn(min = Touch.min).clip(RoundedCornerShape(Radius.sm))
                        .selectable(selected = i == selected, role = Role.RadioButton) { selected = i },
                        verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected = i == selected, onClick = null,
                            colors = RadioButtonDefaults.colors(selectedColor = c.inRange, unselectedColor = c.textDim))
                        Spacer(Modifier.width(Space.md))
                        Text(option, fontSize = Type.body, color = c.textPrimary)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onPick(selected) }) { Text(confirmLabel, color = c.inRange, fontWeight = FontWeight.SemiBold) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel", color = c.textSecondary) } },
    )
}

/** A yes/no question. */
@Composable
fun ConfirmDialog(title: String, message: String, confirmLabel: String, confirmColor: Color? = null,
                  dismissLabel: String = "Cancel", onConfirm: () -> Unit, onDismiss: () -> Unit) {
    val c = GlucoMateTheme.colors
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.card, titleContentColor = c.textPrimary, textContentColor = c.textSecondary,
        title = { Text(title, fontSize = 18.sp, fontWeight = FontWeight.SemiBold) },
        text = { Text(message, fontSize = Type.body, lineHeight = 20.sp) },
        confirmButton = { TextButton(onClick = onConfirm) { Text(confirmLabel, color = confirmColor ?: c.inRange, fontWeight = FontWeight.SemiBold) } },
        dismissButton = if (dismissLabel.isEmpty()) null else ({ TextButton(onClick = onDismiss) { Text(dismissLabel, color = c.textSecondary) } }),
    )
}

/** A clock face for picking a time of day. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimeDialog(title: String, hour: Int, minute: Int, is24h: Boolean, onPick: (Int, Int) -> Unit, onDismiss: () -> Unit) {
    val c = GlucoMateTheme.colors
    val state = rememberTimePickerState(initialHour = hour.coerceIn(0, 23), initialMinute = minute.coerceIn(0, 59), is24Hour = is24h)
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.card, titleContentColor = c.textPrimary,
        title = { Text(title, fontSize = 18.sp, fontWeight = FontWeight.SemiBold) },
        text = {
            TimePicker(state = state, colors = TimePickerDefaults.colors(
                clockDialColor = c.elevated, clockDialSelectedContentColor = c.background, clockDialUnselectedContentColor = c.textPrimary,
                selectorColor = c.inRange, containerColor = c.card,
                periodSelectorBorderColor = c.border, periodSelectorSelectedContainerColor = c.inRange.copy(alpha = 0.25f),
                periodSelectorUnselectedContainerColor = c.card, periodSelectorSelectedContentColor = c.textPrimary,
                periodSelectorUnselectedContentColor = c.textSecondary,
                timeSelectorSelectedContainerColor = c.inRange.copy(alpha = 0.25f), timeSelectorUnselectedContainerColor = c.elevated,
                timeSelectorSelectedContentColor = c.textPrimary, timeSelectorUnselectedContentColor = c.textPrimary))
        },
        confirmButton = { TextButton(onClick = { onPick(state.hour, state.minute) }) { Text("OK", color = c.inRange, fontWeight = FontWeight.SemiBold) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel", color = c.textSecondary) } },
    )
}

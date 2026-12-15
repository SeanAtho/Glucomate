package com.eveningoutpost.dexdrip.modernhome.alerts

import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.animation.fadeOut
import androidx.compose.animation.fadeIn
import androidx.compose.animation.AnimatedVisibility
import com.eveningoutpost.dexdrip.glucomate.ui.anim.rememberHaptics
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import android.text.format.DateFormat
import com.eveningoutpost.dexdrip.EditAlertActivity
import com.eveningoutpost.dexdrip.R
import com.eveningoutpost.dexdrip.SnoozeActivity
import com.eveningoutpost.dexdrip.glucomate.ui.theme.GlucoMateTheme
import com.eveningoutpost.dexdrip.glucomate.ui.theme.Space
import com.eveningoutpost.dexdrip.modernhome.GlanceFormat
import com.eveningoutpost.dexdrip.modernhome.HomeCard

/** Which sound source the person picked in the sound dialog (R.array.alertType order). */
enum class SoundSource { SYSTEM, FILE, XDRIP_DEFAULT }

/** Fork: the glucose alert editor in the new home screen's style. Saving and testing are EditAlertActivity's. */
@Composable
fun AlertEditorScreen(
    form: EditorForm,
    unit: String,
    soundName: String,
    onChange: (EditorForm) -> Unit,
    onBack: () -> Unit,
    onSave: () -> Boolean,
    onTest: () -> Unit,
    onDelete: () -> Unit,
    onPreSnooze: (Int) -> Unit,
    onPickSound: (SoundSource) -> Unit,
) {
    val c = GlucoMateTheme.colors
    val ctx = LocalContext.current
    val is24h = DateFormat.is24HourFormat(ctx)
    var pickTime by remember { mutableStateOf<Boolean?>(null) } // true = start, false = end
    var pickSnooze by remember { mutableStateOf(false) }
    var pickPreSnooze by remember { mutableStateOf(false) }
    var pickSound by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var refused by remember { mutableIntStateOf(0) }
    val haptics = rememberHaptics()
    val kind = if (form.above) "high" else "low"
    val tint = if (form.above) c.high else c.low
    val locked = form.locked

    AlertScreenFrame(if (form.isNew) "New $kind alert" else "Edit $kind alert", onBack) {
        if (locked) {
            HomeCard("Built-in alert", tint) {
                CardNote("This is xDrip's built-in urgent low alert. You can turn it on or off, change its snooze length, test it or snooze it. Its level and sound are fixed.")
            }
        }

        HomeCard("Alert", tint) {
            FieldRow("Name", form.name, { onChange(form.copy(name = it)) }, enabled = !locked,
                placeholder = if (form.above) "e.g. High" else "e.g. Low")
            FieldRow(if (form.above) "Alert when glucose is above" else "Alert when glucose is below", form.threshold,
                { onChange(form.copy(threshold = it)) }, suffix = unit, numeric = true, enabled = !locked,
                placeholder = if (unit == "mmol/L") (if (form.above) "e.g. 13.0" else "e.g. 4.0") else (if (form.above) "e.g. 234" else "e.g. 72"))
            SwitchRow("Alert is on", if (form.disabled) "Off: this alert won't sound" else null, checked = !form.disabled) {
                onChange(form.copy(disabled = !it))
            }
        }

        HomeCard("When") {
            SwitchRow("All day", checked = form.allDay, enabled = !locked) { onChange(form.copy(allDay = it)) }
            // the card resizes smoothly; the rows fade as they come and go
            AnimatedVisibility(!form.allDay, enter = fadeIn(), exit = fadeOut()) {
                Column {
                    RowLine()
                    ValueRow("From", EditAlertActivity.timeFormatString(ctx, form.startHour, form.startMinute)) { pickTime = true }
                    RowLine()
                    ValueRow("To", EditAlertActivity.timeFormatString(ctx, form.endHour, form.endMinute)) { pickTime = false }
                }
            }
        }

        HomeCard("Repeat and snooze") {
            FieldRow("If not snoozed, sound again every", form.reraise, { onChange(form.copy(reraise = it)) },
                suffix = "min", numeric = true, enabled = !locked)
            ValueRow("Snooze length", GlanceFormat.snoozeLabel(form.defaultSnooze),
                detail = "How long a snooze from the alert lasts") { pickSnooze = true }
        }

        HomeCard("Sound") {
            ValueRow("Sound", soundName, enabled = !locked) { pickSound = true }
            RowLine()
            SwitchRow("Vibrate", checked = form.vibrate, enabled = !locked) { onChange(form.copy(vibrate = it)) }
            RowLine()
            SwitchRow(ctx.getString(R.string.override_silent_mode), "Sound even when the phone is on silent",
                checked = form.overrideSilent, enabled = !locked) { onChange(form.copy(overrideSilent = it)) }
            RowLine()
            SwitchRow("Use the phone speaker", "Play through the speaker even with headphones connected",
                checked = form.forceSpeaker, enabled = !locked) { onChange(form.copy(forceSpeaker = it)) }
        }

        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
            WideButton("Save", c.inRange, c.inRangeDim, shake = refused) {
                if (onSave()) haptics.confirm() else { haptics.warn(); refused++ }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                WideButton("Test alert", c.food, c.foodDim, Modifier.weight(1f), onClick = onTest)
                if (!form.isNew) WideButton("Snooze this alert", c.textPrimary, c.elevated, Modifier.weight(1f)) { pickPreSnooze = true }
            }
            if (!form.isNew) WideButton("Delete alert", c.low, c.lowDim) { confirmDelete = true }
        }
    }

    pickTime?.let { start ->
        TimeDialog(if (start) "From" else "To",
            if (start) form.startHour else form.endHour, if (start) form.startMinute else form.endMinute, is24h,
            onPick = { h, m ->
                pickTime = null
                onChange(if (start) form.copy(startHour = h, startMinute = m) else form.copy(endHour = h, endMinute = m))
            },
            onDismiss = { pickTime = null })
    }
    if (pickSnooze) {
        val values = SnoozeActivity.snoozeValues
        ChoiceDialog("Snooze length", values.map { GlanceFormat.snoozeLabel(it) }, SnoozeActivity.getSnoozeLocation(form.defaultSnooze),
            onPick = { pickSnooze = false; onChange(form.copy(defaultSnooze = values[it])) }, onDismiss = { pickSnooze = false })
    }
    if (pickPreSnooze) {
        val values = SnoozeActivity.snoozeValues
        ChoiceDialog("Snooze this alert for", values.map { GlanceFormat.snoozeLabel(it) }, SnoozeActivity.getSnoozeLocation(form.defaultSnooze),
            confirmLabel = "Snooze", onPick = { pickPreSnooze = false; onPreSnooze(values[it]) }, onDismiss = { pickPreSnooze = false })
    }
    if (pickSound) {
        val options = ctx.resources.getStringArray(R.array.alertType).toList()
        val current = if (form.audioPath.isEmpty()) 2 else 0
        ChoiceDialog(ctx.getString(R.string.what_type_of_alert), options, current, confirmLabel = "Choose",
            onPick = { pickSound = false; onPickSound(SoundSource.entries[it.coerceIn(0, 2)]) }, onDismiss = { pickSound = false })
    }
    if (confirmDelete) {
        ConfirmDialog(ctx.getString(R.string.are_you_sure), ctx.getString(R.string.you_cannot_undo_delete_alert),
            confirmLabel = "Delete", confirmColor = c.low,
            onConfirm = { confirmDelete = false; haptics.confirm(); onDelete() }, onDismiss = { confirmDelete = false })
    }
}

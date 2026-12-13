package com.eveningoutpost.dexdrip.modernhome.alerts

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eveningoutpost.dexdrip.R
import com.eveningoutpost.dexdrip.SnoozeActivity
import com.eveningoutpost.dexdrip.SnoozeActivity.SnoozeType
import com.eveningoutpost.dexdrip.glucomate.ui.components.Mono
import com.eveningoutpost.dexdrip.glucomate.ui.theme.GlucoMateTheme
import com.eveningoutpost.dexdrip.glucomate.ui.theme.Radius
import com.eveningoutpost.dexdrip.glucomate.ui.theme.Space
import com.eveningoutpost.dexdrip.glucomate.ui.theme.Touch
import com.eveningoutpost.dexdrip.glucomate.ui.theme.Type
import com.eveningoutpost.dexdrip.modernhome.GlanceFormat
import com.eveningoutpost.dexdrip.modernhome.HomeCard
import java.text.DateFormat
import java.util.Date

/** Fork: the snooze screen in the new home screen's style. The actions are SnoozeActivity's. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SnoozeScreen(
    state: SnoozeState,
    onBack: () -> Unit,
    onSnooze: (Int) -> Unit,
    onTurnOff: (SnoozeType, Long) -> Unit,
    onTurnOn: (SnoozeType) -> Unit,
    onRemoteSnooze: () -> Unit,
) {
    val c = GlucoMateTheme.colors
    val ctx = LocalContext.current
    var offFor by remember { mutableStateOf<SnoozeType?>(null) }
    var confirmForever by remember { mutableStateOf<SnoozeType?>(null) }

    AlertScreenFrame("Snooze", onBack) {
        val active = state.active
        if (active != null && !state.allOff) {
            val color = if (active.above) c.high else c.low
            val heading = when {
                active.readyToAlarm -> "Sounding now"
                active.isSnoozed -> "Snoozed"
                else -> "Waiting to sound again"
            }
            HomeCard(heading, color) {
                Text(active.name.ifBlank { if (active.above) "High alert" else "Low alert" }, fontSize = 20.sp,
                    fontWeight = FontWeight.SemiBold, color = c.textPrimary, modifier = Modifier.padding(horizontal = Space.lg))
                if (!active.readyToAlarm) {
                    val time = DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(active.nextAlertAt))
                    val mins = ((active.nextAlertAt - state.now) / 60000).coerceAtLeast(0)
                    CardNote((if (active.isSnoozed) "Quiet until " else "Sounds again at ") + "$time ($mins min)")
                } else {
                    CardNote("Not snoozed yet.")
                }
            }

            // the classic screen's snooze picker started at this alert's own default snooze
            val values = SnoozeActivity.snoozeValues
            var chosen by rememberSaveable(active.name, active.defaultSnooze) {
                mutableIntStateOf(values[SnoozeActivity.getSnoozeLocation(active.defaultSnooze)])
            }
            HomeCard("Snooze for") {
                FlowRow(Modifier.fillMaxWidth().padding(horizontal = Space.lg, vertical = Space.xs),
                    horizontalArrangement = Arrangement.spacedBy(Space.sm), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
                    values.forEach { m -> SnoozeChip(GlanceFormat.snoozeLabel(m), m == chosen) { chosen = m } }
                }
                Box(Modifier.padding(horizontal = Space.lg, vertical = Space.sm)) {
                    WideButton("Snooze for ${GlanceFormat.snoozeLabel(chosen)}", c.inRange, c.inRangeDim) { onSnooze(chosen) }
                }
            }
        } else if (!state.allOff && !(state.lowOff && state.highOff)) {
            HomeCard("Status") {
                CardNote("No alert is sounding right now.")
            }
        }

        if (state.showRemoteSnooze) {
            WideButton(ctx.getString(R.string.send_remote_snooze), c.food, c.foodDim, onClick = onRemoteSnooze)
        }

        HomeCard("Turn alerts off", if (state.allOff || state.lowOff || state.highOff) c.high else null) {
            if (state.allOff) {
                OffRow("All alerts", offText(state.allUntil, state.now), onOff = {}, onOn = { onTurnOn(SnoozeType.ALL_ALERTS) })
            } else {
                OffRow("All alerts", null, onOff = { offFor = SnoozeType.ALL_ALERTS }, onOn = {})
                RowLine()
                OffRow("Low alerts", if (state.lowOff) offText(state.lowUntil, state.now) else null,
                    onOff = { offFor = SnoozeType.LOW_ALERTS }, onOn = { onTurnOn(SnoozeType.LOW_ALERTS) })
                RowLine()
                OffRow("High alerts", if (state.highOff) offText(state.highUntil, state.now) else null,
                    onOff = { offFor = SnoozeType.HIGH_ALERTS }, onOn = { onTurnOn(SnoozeType.HIGH_ALERTS) })
            }
            CardNote("Turned-off alerts stay silent, including a sounding one, and come back on by themselves at the time shown.")
        }
    }

    offFor?.let { type ->
        val values = SnoozeActivity.snoozeValues
        val labels = values.map { GlanceFormat.snoozeLabel(it) } + ctx.getString(R.string.until_you_reenable)
        ChoiceDialog(
            title = when (type) {
                SnoozeType.ALL_ALERTS -> "Turn all alerts off for"
                SnoozeType.LOW_ALERTS -> "Turn low alerts off for"
                SnoozeType.HIGH_ALERTS -> "Turn high alerts off for"
            },
            options = labels, initial = SnoozeActivity.getSnoozeLocation(60), confirmLabel = "Turn off",
            onPick = { i ->
                offFor = null
                if (i == values.size) confirmForever = type
                else onTurnOff(type, values[i].toLong())
            },
            onDismiss = { offFor = null })
    }
    confirmForever?.let { type ->
        ConfirmDialog(ctx.getString(R.string.not_recommended), ctx.getString(R.string.confirm_indefinite_snooze_message),
            confirmLabel = "Turn off", confirmColor = c.low,
            onConfirm = { confirmForever = null; onTurnOff(type, SnoozeActivity.infiniteSnoozeValueInMinutes) },
            onDismiss = { confirmForever = null })
    }
}

private fun offText(until: Long, now: Long): String =
    if (SnoozeModel.isIndefinite(until, now)) "Off until you turn them back on"
    else "Off until " + DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(until))

/** One kind of alert: on (tap to turn off for a while) or off until a time (with a Turn on button). */
@Composable
private fun OffRow(label: String, offText: String?, onOff: () -> Unit, onOn: () -> Unit) {
    val c = GlucoMateTheme.colors
    if (offText == null) {
        ValueRow(label, "On", valueColor = c.inRange, onClick = onOff)
        return
    }
    Row(Modifier.fillMaxWidth().heightIn(min = Touch.row).padding(horizontal = Space.lg, vertical = Space.sm),
        verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = Space.md)) {
            Text(label, fontSize = Type.body, fontWeight = FontWeight.Medium, color = c.textPrimary)
            Text(offText, fontSize = Type.caption, color = c.high)
        }
        PillButton("Turn on", c.inRange, onOn)
    }
}

@Composable
private fun SnoozeChip(label: String, selected: Boolean, onClick: () -> Unit) {
    val c = GlucoMateTheme.colors
    Box(Modifier.heightIn(min = Touch.min).clip(RoundedCornerShape(Radius.pill))
        .background(if (selected) c.inRangeDim else c.elevated)
        .border(1.dp, if (selected) c.inRange else c.border, RoundedCornerShape(Radius.pill))
        .clickable(onClick = onClick)
        .semantics { role = Role.RadioButton; contentDescription = label + if (selected) ", selected" else "" }
        .padding(horizontal = Space.md), contentAlignment = Alignment.Center) {
        Text(label, fontSize = Type.bodySm, fontFamily = Mono, fontWeight = FontWeight.SemiBold,
            color = if (selected) c.inRange else c.textPrimary)
    }
}

package com.eveningoutpost.dexdrip.modernhome.alerts

import androidx.compose.animation.fadeOut
import androidx.compose.animation.fadeIn
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.expandVertically
import androidx.compose.animation.AnimatedVisibility
import com.eveningoutpost.dexdrip.modernhome.enterOnce
import com.eveningoutpost.dexdrip.glucomate.ui.anim.pressClickable
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eveningoutpost.dexdrip.R
import com.eveningoutpost.dexdrip.glucomate.ui.components.Mono
import com.eveningoutpost.dexdrip.glucomate.ui.theme.GlucoMateTheme
import com.eveningoutpost.dexdrip.glucomate.ui.theme.Radius
import com.eveningoutpost.dexdrip.glucomate.ui.theme.Space
import com.eveningoutpost.dexdrip.glucomate.ui.theme.Touch
import com.eveningoutpost.dexdrip.glucomate.ui.theme.Type
import com.eveningoutpost.dexdrip.modernhome.HomeCard
import com.eveningoutpost.dexdrip.modernhome.StatusDot

/** Fork: the glucose alert list in the new home screen's style. Tap an alert to change it. */
@Composable
fun AlertListScreen(
    lows: List<AlertRow>,
    highs: List<AlertRow>,
    unit: String,
    noActiveLow: Boolean,
    onBack: () -> Unit,
    onEdit: (String) -> Unit,
    onAdd: (Boolean) -> Unit,
) {
    val c = GlucoMateTheme.colors
    val ctx = LocalContext.current
    AlertScreenFrame("Glucose alerts", onBack) {
        AnimatedVisibility(noActiveLow, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(Radius.lg)).background(c.lowDim)
                .border(1.dp, c.low.copy(alpha = 0.5f), RoundedCornerShape(Radius.lg)).padding(Space.lg)) {
                Text("No low alert is on", fontSize = Type.body, fontWeight = FontWeight.SemiBold, color = c.low)
                Spacer(Modifier.heightIn(min = Space.xs))
                Text(ctx.getString(R.string.no_active_low_alert_warning), fontSize = Type.bodySm, color = c.textPrimary, lineHeight = 18.sp)
            }
        }
        HomeCard("Low alerts", c.low, Modifier.enterOnce(1)) {
            if (lows.isEmpty()) CardNote("No low alerts yet.")
            lows.forEachIndexed { i, row ->
                if (i > 0) RowLine()
                AlertItem(row, unit, c.low) { onEdit(row.uuid) }
            }
            RowLine()
            AddRow("Add a low alert", c.low) { onAdd(false) }
        }
        HomeCard("High alerts", c.high, Modifier.enterOnce(2)) {
            if (highs.isEmpty()) CardNote("No high alerts yet.")
            highs.forEachIndexed { i, row ->
                if (i > 0) RowLine()
                AlertItem(row, unit, c.high) { onEdit(row.uuid) }
            }
            RowLine()
            AddRow("Add a high alert", c.high) { onAdd(true) }
        }
        Text("Tap an alert to change, test, snooze or delete it. Alerts that are off are shown struck through.",
            fontSize = Type.caption, color = c.textDim, modifier = Modifier.padding(horizontal = Space.xs))
    }
}

@Composable
private fun AlertItem(row: AlertRow, unit: String, color: androidx.compose.ui.graphics.Color, onClick: () -> Unit) {
    val c = GlucoMateTheme.colors
    val off = !row.active
    val details = listOf(row.time.replaceFirstChar { it.uppercase() }, row.sound.ifBlank { null }, row.silentMode)
        .filterNotNull().filter { it.isNotBlank() }
    Row(Modifier.fillMaxWidth().heightIn(min = Touch.row).pressClickable(pressedScale = 0.985f, onClick = onClick)
        .semantics(mergeDescendants = true) {
            role = Role.Button
            contentDescription = "${row.name}, ${row.threshold} $unit, " + (if (off) "off, " else "") + details.joinToString(", ")
        }
        .padding(horizontal = Space.lg, vertical = Space.md), verticalAlignment = Alignment.CenterVertically) {
        StatusDot(if (off) c.textDim else color, 10)
        Spacer(Modifier.width(Space.md))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.Bottom) {
                Text(row.threshold, fontSize = 20.sp, fontFamily = Mono, fontWeight = FontWeight.SemiBold,
                    color = if (off) c.textDim else c.textPrimary,
                    textDecoration = if (off) TextDecoration.LineThrough else null)
                Text(" $unit", fontSize = Type.caption, color = c.textSecondary, modifier = Modifier.padding(bottom = 3.dp))
                Spacer(Modifier.width(Space.md))
                Text(row.name, fontSize = Type.body, fontWeight = FontWeight.Medium,
                    color = if (off) c.textDim else c.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    textDecoration = if (off) TextDecoration.LineThrough else null, modifier = Modifier.padding(bottom = 2.dp))
            }
            Text((if (off) "Off · " else "") + details.joinToString(" · "), fontSize = Type.caption, color = c.textSecondary,
                maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (row.locked) Text("xDrip's built-in urgent low", fontSize = Type.captionSm, color = c.textDim)
        }
        Text("›", fontSize = 22.sp, color = c.textDim, modifier = Modifier.padding(start = Space.sm))
    }
}

@Composable
private fun AddRow(label: String, color: androidx.compose.ui.graphics.Color, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = Touch.row).pressClickable(pressedScale = 0.985f, onClick = onClick).semantics { role = Role.Button }
        .padding(horizontal = Space.lg), verticalAlignment = Alignment.CenterVertically) {
        Text("+", fontSize = 22.sp, color = color, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.width(Space.md))
        Text(label, fontSize = Type.body, fontWeight = FontWeight.SemiBold, color = color)
    }
}

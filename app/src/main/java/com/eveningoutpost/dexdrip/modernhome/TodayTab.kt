package com.eveningoutpost.dexdrip.modernhome

import androidx.compose.ui.graphics.Brush
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import android.content.Intent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eveningoutpost.dexdrip.glucomate.data.model.Injection
import com.eveningoutpost.dexdrip.glucomate.ui.anim.reduceMotion
import com.eveningoutpost.dexdrip.glucomate.ui.components.Mono
import com.eveningoutpost.dexdrip.glucomate.ui.theme.GlucoMateTheme
import com.eveningoutpost.dexdrip.glucomate.ui.theme.Radius
import com.eveningoutpost.dexdrip.glucomate.ui.theme.Space
import com.eveningoutpost.dexdrip.glucomate.ui.theme.Type

/**
 * Fork: Today, the glance-first home tab. Current glucose, trend and freshness come first and
 * are readable in under two seconds; then what's on board, the sensor, the recent curve, and
 * the day's main actions near the bottom where a thumb reaches.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TodayTab(
    snapshot: HomeSnapshot?,
    iob: Double,
    treatments: List<Injection>,
    hypoTimerSeconds: Int?,
    onLog: () -> Unit,
    onSensor: () -> Unit,
    onOpen: (Intent) -> Unit,
    onSnooze: () -> Unit,
    onStartHypoTimer: () -> Unit,
    onCancelHypoTimer: () -> Unit,
    onFix: (HomeFormat.SetupItem) -> Unit = {},
) {
    val c = GlucoMateTheme.colors
    if (snapshot == null) {
        Text("Loading…", color = c.textSecondary, fontSize = Type.body, modifier = Modifier.padding(Space.xl))
        return
    }
    val now = snapshot.loadedAt
    var hours by rememberSaveable { mutableIntStateOf(6) }

    Column(verticalArrangement = Arrangement.spacedBy(Space.md)) {
        // Glucose and alarms appear at once; only the secondary cards below settle into place.
        val sounding = rememberLast(snapshot.alertSounding)
        AnimatedVisibility(snapshot.alertSounding != null, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
            AlertBanner(sounding ?: "", onSnooze)
        }

        SetupCard(snapshot, onFix)

        HeroCard(snapshot, onSensor)

        // What's on board, and the sensor
        val lastCarbs = treatments.filter { it.carbsWithBolus > 0 }.maxByOrNull { it.timestamp }
        Row(Modifier.enterOnce(1), horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
            Tile("On board", String.format(java.util.Locale.getDefault(), "%.1f u", iob), c.insulin,
                sub = "insulin", modifier = Modifier.weight(1f), onClick = onLog)
            Tile("Last carbs", lastCarbs?.let { "${it.carbsWithBolus.toInt()} g" } ?: "—", c.food,
                sub = lastCarbs?.let { HomeFormat.ago(now - it.timestamp) } ?: "none today",
                modifier = Modifier.weight(1f), onClick = onLog)
            val life = snapshot.sensor
            val (sensorValue, sensorSub) = when {
                life.known -> HomeFormat.duration(life.remainingMs) to "left"
                life.startedAt > 0 -> HomeFormat.duration(now - life.startedAt) to "since start"
                else -> "—" to "no session"
            }
            Tile("Sensor", sensorValue, if (life.known && life.remainingMs < 12 * 3_600_000L) c.high else c.textPrimary,
                sub = sensorSub, modifier = Modifier.weight(1f), onClick = onSensor)
        }

        // Treating a low: a 15-minute re-check timer (GlucoMate's)
        val range = snapshot.glucose?.let { HomeFormat.range(it.mgdl, snapshot.lowMgdl, snapshot.highMgdl) }
        if (hypoTimerSeconds != null) {
            HomeCard("Treating a low", c.low) {
                Row(Modifier.fillMaxWidth().padding(horizontal = Space.lg, vertical = Space.sm), verticalAlignment = Alignment.CenterVertically) {
                    CountdownRing(hypoTimerSeconds, HYPO_SECONDS, c.low)
                    Spacer(Modifier.width(Space.md))
                    Text(if (hypoTimerSeconds > 0) "Re-check glucose in ${hypoTimerSeconds / 60}:${(hypoTimerSeconds % 60).toString().padStart(2, '0')}"
                        else "Re-check your glucose now", fontSize = Type.body, fontWeight = FontWeight.SemiBold, color = c.textPrimary,
                        modifier = Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite })
                    ActionButton("Done", c.textSecondary, c.elevated, Modifier.width(96.dp), onCancelHypoTimer)
                }
            }
        } else if (range == HomeFormat.Range.LOW || range == HomeFormat.Range.URGENT_LOW) {
            ActionButton("Treated a low? Start 15-minute re-check", c.low, c.lowDim, Modifier.fillMaxWidth().enterOnce(2), onStartHypoTimer)
        }

        // Recent curve
        HomeCard(modifier = Modifier.enterOnce(3)) {
            Row(Modifier.fillMaxWidth().padding(start = Space.lg, end = Space.sm), verticalAlignment = Alignment.CenterVertically) {
                // the chips show the span, so the label stays short and on one line
                Text("HISTORY", fontSize = Type.eyebrow, fontWeight = FontWeight.SemiBold, letterSpacing = 1.5.sp, color = c.textDim,
                    maxLines = 1, softWrap = false,
                    modifier = Modifier.weight(1f).semantics { heading(); contentDescription = "Glucose history, last $hours hours" })
                ChipRow(listOf(3, 6, 12, 24), hours, { "${it}h" }) { hours = it }
            }
            GlucoseChart(snapshot.chart, treatments, hours, snapshot, Modifier.padding(horizontal = Space.sm))
            val tir = HomeFormat.timeInRangePercent(snapshot.chart.map { it.mgdl }, snapshot.lowMgdl, snapshot.highMgdl)
            // two parts that each stay on one line; on a narrow screen the target moves under the percentage
            FlowRow(Modifier.fillMaxWidth().padding(horizontal = Space.lg, vertical = Space.xs),
                horizontalArrangement = Arrangement.SpaceBetween, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                if (tir != null) {
                    Text("$tir% in range (24 h)", fontSize = Type.caption, color = c.textSecondary, maxLines = 1, softWrap = false)
                }
                Text(HomeFormat.targetText(snapshot.format(snapshot.lowMgdl), snapshot.format(snapshot.highMgdl), snapshot.unitLabel),
                    fontSize = Type.caption, color = c.textSecondary, maxLines = 1, softWrap = false)
            }
        }
    }
}

/**
 * Today's main actions, kept just above the tab bar so they're always within reach without
 * scrolling. Short one-line labels; Calibrate only when the sensor can take one now.
 */
@Composable
fun TodayQuickActions(snapshot: HomeSnapshot, onLog: () -> Unit, onOpen: (Intent) -> Unit, onSnooze: () -> Unit,
                      modifier: Modifier = Modifier) {
    val c = GlucoMateTheme.colors
    // fades the content scrolling underneath into the background instead of a hard edge
    Row(modifier.fillMaxWidth()
        .background(Brush.verticalGradient(0f to c.background.copy(alpha = 0f), 0.35f to c.background, 1f to c.background))
        .padding(start = Space.lg, end = Space.lg, top = Space.lg, bottom = Space.xs),
        horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
        ActionButton("Log food", c.food, c.foodDim, Modifier.weight(1f), maxLines = 1, onClick = onLog)
        val calibrate = snapshot.sensorActions.firstOrNull { it.enabled && HomeFormat.isCalibration(it.targetClass) }
        if (calibrate != null) {
            ActionButton("Calibrate", c.sync, c.syncDim, Modifier.weight(1f), maxLines = 1) { onOpen(calibrate.intent!!) }
        }
        ActionButton("Snooze", c.high, c.highDim, Modifier.weight(1f), maxLines = 1, onClick = onSnooze)
    }
}

@Composable
private fun AlertBanner(name: String, onSnooze: () -> Unit) {
    val c = GlucoMateTheme.colors
    val pulse = rememberPulse(true)
    Row(Modifier.fillMaxWidth().pulseGlow(c.low, pulse, Radius.lg).clip(RoundedCornerShape(Radius.lg)).background(c.lowDim)
        .border(1.dp, c.low.copy(alpha = 0.5f), RoundedCornerShape(Radius.lg)).padding(Space.md)
        .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Assertive }, verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text("ALERT SOUNDING", fontSize = Type.eyebrow, fontWeight = FontWeight.SemiBold, letterSpacing = 1.5.sp, color = c.low)
            Text(name, fontSize = Type.title, fontWeight = FontWeight.SemiBold, color = c.textPrimary)
        }
        ActionButton("Snooze", c.low, c.card, Modifier.width(110.dp), onSnooze)
    }
}

@Composable
private fun HeroCard(snapshot: HomeSnapshot, onSensor: () -> Unit) {
    val c = GlucoMateTheme.colors
    val g = snapshot.glucose
    val age = g?.let { snapshot.loadedAt - it.timestamp }
    val fresh = HomeFormat.freshness(age)
    val range = g?.let { HomeFormat.range(it.mgdl, snapshot.lowMgdl, snapshot.highMgdl) }
    val stale = g != null && (fresh == HomeFormat.Freshness.STALE || g.stale)
    // An urgent low gets a slow breathing outline; nothing else on this card repeats.
    val pulse = rememberPulse(g != null && !stale && range == HomeFormat.Range.URGENT_LOW)
    val glow = when {
        g == null || range == null -> null
        stale -> c.textDim
        else -> rangeColor(range, c)
    }
    HomeCard(modifier = Modifier.pulseGlow(c.urgentLow, pulse, Radius.lg), glow = glow) {
        Column(Modifier.padding(horizontal = Space.lg, vertical = Space.xs)) {
            // Source and freshness; the dot sends out one ring when a new reading arrives
            Row(verticalAlignment = Alignment.CenterVertically) {
                PingDot(animatedColour(freshnessColor(fresh, c)), key = g?.timestamp)
                Spacer(Modifier.width(Space.sm))
                Text(listOf(snapshot.collector.ifBlank { "No data source" }, age?.let { HomeFormat.ago(it) }).filterNotNull().joinToString("  ·  "),
                    fontSize = Type.caption, color = c.textSecondary)
            }
            if (g == null || range == null) {
                Spacer(Modifier.height(Space.md))
                Text("Waiting for your first reading", fontSize = 26.sp, fontWeight = FontWeight.SemiBold, color = c.textPrimary)
                Text("Choose your data source, then start your sensor. Readings appear here.", fontSize = Type.body, color = c.textSecondary)
                Spacer(Modifier.height(Space.md))
                ActionButton("Set up sensor", c.sync, c.syncDim, Modifier.fillMaxWidth(), onSensor)
                return@Column
            }
            val valueColor = animatedColour(if (stale) c.textDim else rangeColor(range, c))
            val spoken = "Glucose ${g.text} ${snapshot.unitLabel}, ${g.trendName}, change ${g.delta}, ${age?.let { HomeFormat.ago(it) } ?: ""}, " +
                    if (stale) "reading is out of date" else HomeFormat.rangeLabel(range)
            Row(Modifier.fillMaxWidth().semantics(mergeDescendants = true) { contentDescription = spoken; liveRegion = LiveRegionMode.Polite },
                verticalAlignment = Alignment.Bottom) {
                // The new number replaces the old one, sliding the way glucose moved. No counting.
                ReadingNumber(ReadingFace(g.text, g.mgdl)) { text ->
                    Text(text, fontSize = 76.sp, fontWeight = FontWeight.Bold, fontFamily = Mono, color = valueColor,
                        textDecoration = if (stale) TextDecoration.LineThrough else null, letterSpacing = (-2).sp)
                }
                Spacer(Modifier.width(Space.sm))
                Column(Modifier.padding(bottom = Space.md)) {
                    if (stale) Text("", fontSize = 40.sp) else TrendArrow(g.arrow, valueColor, TextStyle(fontSize = 40.sp))
                    Text(if (stale) "" else "${g.delta} ${snapshot.unitLabel}", fontSize = Type.body, fontFamily = Mono, color = c.textSecondary)
                }
            }
            // Range, or a clear warning when readings have stopped
            val (pillText, pillColor, pillDim) = if (stale)
                Triple("No new reading for ${HomeFormat.ago(age ?: 0).removeSuffix(" ago")} – check sensor", c.low, c.lowDim)
            else Triple(HomeFormat.rangeLabel(range), rangeColor(range, c), rangeDim(range, c))
            Text(pillText, fontSize = Type.caption, fontWeight = FontWeight.SemiBold, color = animatedColour(pillColor),
                modifier = Modifier.padding(top = Space.xs, bottom = Space.sm).clip(RoundedCornerShape(Radius.pill)).background(animatedColour(pillDim))
                    .padding(horizontal = Space.md, vertical = Space.xs))
        }
    }
}

private const val HYPO_SECONDS = 15 * 60

/** The hypo re-check timer as a ring that empties smoothly as the 15 minutes run down. */
@Composable
private fun CountdownRing(remaining: Int, total: Int, color: Color) {
    val c = GlucoMateTheme.colors
    val rm = reduceMotion()
    val target = (remaining.toFloat() / total).coerceIn(0f, 1f)
    // each step lasts as long as the timer's one-second tick, so the ring moves continuously
    val p by animateFloatAsState(target, motionSpec(rm, tween(1000, easing = LinearEasing)), label = "hypoRing")
    Canvas(Modifier.size(40.dp)) {
        val w = 4.dp.toPx()
        val inset = w / 2f
        val arcSize = Size(size.width - w, size.height - w)
        drawArc(c.elevated, 0f, 360f, false, Offset(inset, inset), arcSize, style = Stroke(w))
        drawArc(color, -90f, 360f * p, false, Offset(inset, inset), arcSize, style = Stroke(w, cap = StrokeCap.Round))
    }
}

/** The last non-null value, so something animating out can still show what it was. */
@Composable
private fun <T : Any> rememberLast(value: T?): T? {
    val last = remember { arrayOfNulls<Any>(1) }
    if (value != null) last[0] = value
    @Suppress("UNCHECKED_CAST")
    return last[0] as T?
}

/**
 * Fork: what this phone still needs for reliable readings and alarms, most urgent first. Only
 * shown when something's missing. Waiting for a first reading is handled by the reading card.
 */
@Composable
private fun SetupCard(snapshot: HomeSnapshot, onFix: (HomeFormat.SetupItem) -> Unit) {
    val c = GlucoMateTheme.colors
    val s = snapshot.setup
    val items = HomeFormat.setupItems(s.usesBluetooth, snapshot.link.bluetoothOn, s.bluetoothPermission,
        s.backgroundAllowed, snapshot.glucose != null).filter { it != HomeFormat.SetupItem.FIRST_READING }
    val shown = rememberLast(items.ifEmpty { null }) ?: return
    AnimatedVisibility(items.isNotEmpty(), enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
    HomeCard("Finish setting up", titleColor = c.high) {
        shown.forEach { item ->
            when (item) {
                HomeFormat.SetupItem.BLUETOOTH_OFF -> NavRow("Turn on Bluetooth",
                    detail = "Your sensor can't send readings while it's off.", accent = c.urgentLow) { onFix(item) }
                HomeFormat.SetupItem.BLUETOOTH_PERMISSION -> NavRow("Allow location for Bluetooth",
                    detail = "Android needs it before xDrip can find your sensor.", accent = c.high) { onFix(item) }
                HomeFormat.SetupItem.BACKGROUND -> NavRow("Let xDrip run in the background",
                    detail = "Without this, Android can pause readings and alarms.", accent = c.high) { onFix(item) }
                HomeFormat.SetupItem.FIRST_READING -> {}
            }
        }
    }
}
}

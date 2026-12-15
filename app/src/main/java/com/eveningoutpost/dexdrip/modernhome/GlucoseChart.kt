package com.eveningoutpost.dexdrip.modernhome

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eveningoutpost.dexdrip.glucomate.data.model.Injection
import com.eveningoutpost.dexdrip.glucomate.ui.anim.reduceMotion
import com.eveningoutpost.dexdrip.glucomate.ui.anim.rememberHaptics
import com.eveningoutpost.dexdrip.glucomate.ui.theme.GlucoMateTheme
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Fork: the new home screen's glucose chart. Draws the user's target range as a band, each
 * reading as a dot coloured by range, and insulin (purple, top) and carbs (blue, bottom) as
 * markers, so a glance shows where glucose has been and why.
 *
 * Motion: readings sweep in from the left when the chart opens or its time span changes; the
 * newest reading has a halo and sends out one ring when it arrives. Tap or slide a finger
 * across the chart to read any earlier reading and its time.
 */
@Composable
fun GlucoseChart(
    points: List<ChartPoint>,
    treatments: List<Injection>,
    hours: Int,
    snapshot: HomeSnapshot,
    modifier: Modifier = Modifier,
) {
    val c = GlucoMateTheme.colors
    val rm = reduceMotion()
    val haptics = rememberHaptics()
    val measurer = rememberTextMeasurer()
    val now = snapshot.loadedAt
    val start = now - hours * 3_600_000L
    val shown = remember(points, hours, now) { points.filter { it.t >= start } }
    val inWindow = remember(treatments, hours, now) { treatments.filter { it.timestamp in start..now } }
    val yMin = 40.0
    val yMax = maxOf(250.0, snapshot.highMgdl + 30, (shown.maxOfOrNull { it.mgdl } ?: 0.0) + 20).coerceAtMost(420.0)
    val labelStyle = TextStyle(fontSize = 10.sp, color = c.textDim)
    val context = LocalContext.current
    val is24h = android.text.format.DateFormat.is24HourFormat(context)
    val timeFormat = remember(is24h) { SimpleDateFormat(if (is24h) "HH:mm" else "h a", Locale.getDefault()) }
    val cursorTimeFormat = remember(is24h) { SimpleDateFormat(if (is24h) "HH:mm" else "h:mm a", Locale.getDefault()) }

    val description = if (shown.isEmpty()) "Glucose chart: no readings in the last $hours hours"
    else "Glucose chart for the last $hours hours: lowest ${snapshot.format(shown.minOf { it.mgdl })}, " +
            "highest ${snapshot.format(shown.maxOf { it.mgdl })} ${snapshot.unitLabel}. Tap or slide across it to read earlier values."

    // Sweep the readings in from the left on first show and when the time span changes
    val reveal = remember { Animatable(if (rm) 1f else 0f) }
    LaunchedEffect(hours, rm) {
        if (rm) { reveal.snapTo(1f); return@LaunchedEffect }
        reveal.snapTo(0f)
        reveal.animateTo(1f, tween(HomeMotion.CHART_SWEEP, easing = FastOutSlowInEasing))
    }

    // One ring from the newest reading when it arrives (not on first show)
    val newest = shown.lastOrNull()
    val ping = remember { Animatable(1f) }
    val firstNewest = remember { booleanArrayOf(true) }
    LaunchedEffect(newest?.t) {
        if (firstNewest[0]) { firstNewest[0] = false; return@LaunchedEffect }
        if (rm || newest == null) return@LaunchedEffect
        ping.snapTo(0f)
        ping.animateTo(1f, tween(HomeMotion.PING, easing = LinearOutSlowInEasing))
    }

    // Touch to read: the reading nearest the finger, with a tick as it moves to the next one
    val density = LocalDensity.current
    val leftPx = with(density) { 34.dp.toPx() }
    val rightInsetPx = with(density) { 6.dp.toPx() }
    var widthPx by remember { mutableIntStateOf(0) }
    var touchX by remember { mutableStateOf<Float?>(null) }
    var dragging by remember { mutableStateOf(false) }
    var hideRequest by remember { mutableIntStateOf(0) }
    val times = remember(shown) { shown.map { it.t } }
    val picked: Int? = touchX?.let { tx ->
        val r = widthPx - rightInsetPx
        if (r <= leftPx) null
        else HomeFormat.nearestIndex(times, start + ((tx.coerceIn(leftPx, r) - leftPx) / (r - leftPx) * (now - start)).toLong())
    }
    val lastPicked = remember { intArrayOf(-1) }
    if (picked != null) lastPicked[0] = picked
    LaunchedEffect(picked) { if (picked != null) haptics.tick() }
    LaunchedEffect(hideRequest) {
        if (hideRequest == 0) return@LaunchedEffect
        delay(1800)
        if (!dragging) touchX = null
    }
    val cursorAlpha by animateFloatAsState(if (picked != null) 1f else 0f, motionSpec(rm, tween(150)), label = "chartCursor")

    Canvas(modifier.fillMaxWidth().height(200.dp)
        .onSizeChanged { widthPx = it.width }
        .pointerInput(Unit) { detectTapGestures(onTap = { touchX = it.x; hideRequest++ }) }
        .pointerInput(Unit) {
            detectHorizontalDragGestures(
                onDragStart = { dragging = true; touchX = it.x },
                onDragEnd = { dragging = false; hideRequest++ },
                onDragCancel = { dragging = false; hideRequest++ },
                onHorizontalDrag = { change, _ -> change.consume(); touchX = change.position.x },
            )
        }
        .semantics { contentDescription = description }) {
        val left = 34.dp.toPx(); val right = size.width - 6.dp.toPx()
        val top = 14.dp.toPx(); val bottom = size.height - 22.dp.toPx()
        fun x(t: Long) = left + (right - left) * ((t - start).toFloat() / (now - start).toFloat())
        fun y(mgdl: Double) = (bottom - (bottom - top) * ((mgdl.coerceIn(yMin, yMax) - yMin) / (yMax - yMin))).toFloat()

        // Target band and its edges
        val bandTop = y(snapshot.highMgdl); val bandBottom = y(snapshot.lowMgdl)
        drawRect(c.inRangeDim, topLeft = Offset(left, bandTop), size = Size(right - left, bandBottom - bandTop))
        val dash = PathEffect.dashPathEffect(floatArrayOf(6f, 6f))
        for (mark in listOf(snapshot.lowMgdl, snapshot.highMgdl)) {
            drawLine(c.inRange.copy(alpha = 0.5f), Offset(left, y(mark)), Offset(right, y(mark)), strokeWidth = 1.dp.toPx(), pathEffect = dash)
            val text = measurer.measure(snapshot.format(mark), labelStyle)
            drawText(text, topLeft = Offset(left - text.size.width - 4.dp.toPx(), y(mark) - text.size.height / 2f))
        }

        // Time grid and labels
        val step = when { hours <= 3 -> 1; hours <= 6 -> 2; hours <= 12 -> 3; else -> 6 } * 3_600_000L
        var tick = (start / step + 1) * step
        while (tick < now) {
            val tx = x(tick)
            drawLine(c.border, Offset(tx, top), Offset(tx, bottom), strokeWidth = 1f)
            val text = measurer.measure(timeFormat.format(Date(tick)), labelStyle)
            drawText(text, topLeft = Offset(tx - text.size.width / 2f, bottom + 4.dp.toPx()))
            tick += step
        }
        drawLine(c.textDim, Offset(right, top), Offset(right, bottom), strokeWidth = 1.dp.toPx()) // now

        val radius = if (hours <= 6) 3.dp.toPx() else 2.dp.toPx()
        val sweep = left + (right - left) * reveal.value
        clipRect(left = 0f, top = 0f, right = sweep + radius * 2f, bottom = size.height) {
            // Readings
            for (p in shown) {
                val color = rangeColor(HomeFormat.range(p.mgdl, snapshot.lowMgdl, snapshot.highMgdl), c)
                drawCircle(color, radius, Offset(x(p.t), y(p.mgdl)))
            }

            // Treatments: insulin as a downward triangle at the top, carbs as a dot at the bottom
            for (t in inWindow) {
                val tx = x(t.timestamp)
                if (t.units > 0) {
                    val s = 5.dp.toPx()
                    val path = Path().apply { moveTo(tx - s, top - s); lineTo(tx + s, top - s); lineTo(tx, top + s * 0.6f); close() }
                    drawPath(path, c.insulin)
                }
                if (t.carbsWithBolus > 0) {
                    drawCircle(c.food, 4.dp.toPx(), Offset(tx, bottom - 4.dp.toPx()))
                }
            }
        }

        // The newest reading: a halo, and one ring when it has just arrived
        if (newest != null && reveal.value >= 1f) {
            val color = rangeColor(HomeFormat.range(newest.mgdl, snapshot.lowMgdl, snapshot.highMgdl), c)
            val o = Offset(x(newest.t), y(newest.mgdl))
            drawCircle(color.copy(alpha = 0.22f), radius * 2.6f, o)
            val q = ping.value
            if (q < 1f) drawCircle(color.copy(alpha = 0.6f * (1f - q)), radius * (2.6f + 5f * q), o, style = Stroke(1.5.dp.toPx()))
        }

        // The reading under the finger
        val idx = lastPicked[0]
        if (cursorAlpha > 0f && idx in shown.indices) {
            val p = shown[idx]
            val px = x(p.t); val py = y(p.mgdl)
            val color = rangeColor(HomeFormat.range(p.mgdl, snapshot.lowMgdl, snapshot.highMgdl), c)
            drawLine(c.textSecondary.copy(alpha = 0.6f * cursorAlpha), Offset(px, top), Offset(px, bottom), strokeWidth = 1.dp.toPx())
            drawCircle(color.copy(alpha = cursorAlpha), radius * 2f, Offset(px, py))
            drawCircle(Color.White.copy(alpha = cursorAlpha), radius * 2f, Offset(px, py), style = Stroke(1.5.dp.toPx()))

            val value = measurer.measure("${snapshot.format(p.mgdl)} ${snapshot.unitLabel}",
                TextStyle(fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = c.textPrimary))
            val time = measurer.measure(cursorTimeFormat.format(Date(p.t)), TextStyle(fontSize = 10.sp, color = c.textSecondary))
            val pad = 6.dp.toPx()
            val bw = maxOf(value.size.width, time.size.width) + pad * 2
            val bh = value.size.height + time.size.height + pad * 2
            val bx = (px - bw / 2f).coerceIn(left, (right - bw).coerceAtLeast(left))
            val above = py - bh - 10.dp.toPx()
            val by = if (above >= 0f) above else py + 10.dp.toPx()
            drawRoundRect(c.elevated.copy(alpha = cursorAlpha), Offset(bx, by), Size(bw, bh), CornerRadius(8.dp.toPx()))
            drawRoundRect(c.border.copy(alpha = cursorAlpha), Offset(bx, by), Size(bw, bh), CornerRadius(8.dp.toPx()), style = Stroke(1.dp.toPx()))
            drawText(value, topLeft = Offset(bx + pad, by + pad), alpha = cursorAlpha)
            drawText(time, topLeft = Offset(bx + pad, by + pad + value.size.height), alpha = cursorAlpha)
        }
    }
}

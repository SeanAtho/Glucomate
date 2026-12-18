package com.eveningoutpost.dexdrip.glucomate.ui.components
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eveningoutpost.dexdrip.glucomate.data.model.*
import com.eveningoutpost.dexdrip.glucomate.ui.anim.Motion
import com.eveningoutpost.dexdrip.glucomate.ui.anim.reduceMotion
import com.eveningoutpost.dexdrip.glucomate.ui.anim.rememberHaptics
import com.eveningoutpost.dexdrip.glucomate.ui.theme.GlucoMateTheme
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

val Mono = FontFamily.Monospace

@Composable
fun GMCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val c = GlucoMateTheme.colors
    Column(modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(c.card)
        .border(1.dp, c.border, RoundedCornerShape(14.dp)).padding(14.dp), content = content)
}

@Composable
fun SectionLabel(text: String, color: Color? = null) {
    Text(text, fontSize = 10.sp, fontWeight = FontWeight.SemiBold, color = color ?: GlucoMateTheme.colors.textDim,
        letterSpacing = 1.5.sp, modifier = Modifier.padding(bottom = 8.dp))
}

/**
 * iOS-style toggle with an animated sliding thumb and cross-fading track colour.
 * Replaces the ad-hoc toggles that snapped (and read as "not moving"): the thumb
 * position and track colour are both animated. Honours reduce-motion. The whole control
 * is one tap target with an on/off content description for accessibility.
 */
@Composable
fun GMToggle(
    checked: Boolean,
    onColor: Color,
    modifier: Modifier = Modifier,
    onCheckedChange: (Boolean) -> Unit,
) {
    val c = GlucoMateTheme.colors
    val rm = reduceMotion()
    val trackW = 48.dp; val trackH = 28.dp; val thumb = 22.dp; val pad = 3.dp
    val travel = trackW - thumb - pad * 2  // 20.dp
    val offset by androidx.compose.animation.core.animateDpAsState(
        targetValue = if (checked) travel else 0.dp,
        animationSpec = if (rm) androidx.compose.animation.core.snap()
            else androidx.compose.animation.core.spring(dampingRatio = 0.72f, stiffness = androidx.compose.animation.core.Spring.StiffnessMediumLow),
        label = "toggleThumb"
    )
    val track by androidx.compose.animation.animateColorAsState(
        targetValue = if (checked) onColor else c.elevated,
        animationSpec = androidx.compose.animation.core.tween(if (rm) 0 else Motion.MEDIUM),
        label = "toggleTrack"
    )
    val interaction = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    Box(
        modifier
            .width(trackW).height(trackH)
            .clip(RoundedCornerShape(trackH / 2))
            .background(track)
            .clickable(interactionSource = interaction, indication = null) { onCheckedChange(!checked) }
            .semantics { contentDescription = if (checked) "On" else "Off" }
            .padding(pad)
    ) {
        Box(Modifier.offset(x = offset).size(thumb).clip(CircleShape).background(Color.White))
    }
}

@Composable
fun BreakdownRow(label: String, value: String, subtitle: String? = null, color: Color? = null, isWarning: Boolean = false) {
    val c = GlucoMateTheme.colors
    Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(label, fontSize = 12.sp, fontWeight = FontWeight.Medium, color = c.textPrimary)
            if (subtitle != null) Text(subtitle, fontSize = 10.sp, color = if (isWarning) c.veryHigh else c.textDim, modifier = Modifier.padding(top = 1.dp))
        }
        Text(value, fontSize = 14.sp, fontFamily = Mono, fontWeight = FontWeight.SemiBold, color = color ?: c.textPrimary)
    }
}

@Composable
fun GMDivider() { Box(Modifier.fillMaxWidth().height(1.dp).background(GlucoMateTheme.colors.border)); Spacer(Modifier.height(10.dp)) }

@Composable
fun SyncBadge(synced: Boolean, label: String? = null) {
    val c = GlucoMateTheme.colors; val bg = if (synced) c.syncDim else c.orangeDim; val fg = if (synced) c.sync else c.veryHigh
    Row(Modifier.clip(RoundedCornerShape(8.dp)).background(bg).border(1.dp, fg.copy(alpha = 0.15f), RoundedCornerShape(8.dp)).padding(horizontal = 10.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(Modifier.size(5.dp).clip(CircleShape).background(fg))
        Text(label ?: if (synced) "Saved" else "Not saved", fontSize = 10.sp, fontWeight = FontWeight.SemiBold, color = fg)
    }
}

@Composable
fun StatCard(label: String, value: String, color: Color, modifier: Modifier = Modifier) {
    val c = GlucoMateTheme.colors
    Column(modifier.clip(RoundedCornerShape(10.dp)).background(c.card).border(1.dp, c.border, RoundedCornerShape(10.dp)).padding(horizontal = 4.dp, vertical = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, fontSize = 9.sp, fontWeight = FontWeight.SemiBold, color = c.textDim, letterSpacing = 1.sp)
        Spacer(Modifier.height(4.dp))
        Text(value, fontSize = 16.sp, fontFamily = Mono, fontWeight = FontWeight.SemiBold, color = color)
    }
}

@Composable
fun RangeBar(low: Int, mid: Int, high: Int) {
    val c = GlucoMateTheme.colors; val mx = high * 1.2f
    Row(Modifier.fillMaxWidth().padding(top = 5.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f).height(5.dp).clip(RoundedCornerShape(3.dp)).background(c.elevated)) {
            Box(Modifier.fillMaxHeight().fillMaxWidth(fraction = (high - low) / mx).offset(x = ((low / mx) * 200).dp).clip(RoundedCornerShape(3.dp)).background(c.high.copy(alpha = 0.25f)))
        }
        Text("${low}–${high}g", fontSize = 9.sp, color = c.textDim)
    }
}

/**
 * Slide-to-confirm control for safety-critical actions (recording an injection,
 * confirming a large dose). A deliberate horizontal gesture that cannot be triggered
 * by an accidental tap — simultaneously more satisfying and safer than a tap button.
 *
 * Under reduce-motion the thumb still requires a drag (the safety property is the gesture,
 * not the animation); only the snap-back/settle animations shorten.
 */
@Composable
fun SlideToConfirm(
    label: String,
    trackColor: Color,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onConfirm: () -> Unit,
) {
    val c = GlucoMateTheme.colors
    val haptics = rememberHaptics()
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    var confirmed by remember { mutableStateOf(false) }
    val trackH = 56.dp
    val thumbPad = 4.dp
    val thumb = trackH - thumbPad * 2

    BoxWithConstraints(
        modifier
            .fillMaxWidth()
            .height(trackH)
            .clip(RoundedCornerShape(28.dp))
            .background(if (enabled) trackColor.copy(alpha = 0.15f) else c.elevated)
            .border(1.dp, trackColor.copy(alpha = 0.4f), RoundedCornerShape(28.dp))
            .semantics { contentDescription = "$label. Slide right to confirm." }
    ) {
        val trackPx = with(density) { maxWidth.toPx() }
        val thumbPx = with(density) { thumb.toPx() }
        val padPx = with(density) { thumbPad.toPx() }
        val maxOffset = (trackPx - thumbPx - padPx * 2).coerceAtLeast(1f)
        val offsetX = remember { Animatable(0f) }
        val rm = reduceMotion()

        // Label fades out as the thumb advances; swaps to a confirmed tick when done.
        val labelAlpha = (1f - offsetX.value / maxOffset).coerceIn(0f, 1f)
        Text(
            if (confirmed) "Confirmed" else label,
            fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
            color = if (confirmed) c.inRange else trackColor.copy(alpha = if (confirmed) 1f else labelAlpha),
            modifier = Modifier.align(Alignment.Center)
        )

        Box(
            Modifier
                .offset { IntOffset(offsetX.value.roundToInt() + padPx.roundToInt(), 0) }
                .align(Alignment.CenterStart)
                .padding(vertical = thumbPad)
                .size(thumb)
                .clip(CircleShape)
                .background(if (enabled) trackColor else c.border)
                .pointerInput(enabled, maxOffset) {
                    if (!enabled) return@pointerInput
                    detectHorizontalDragGestures(
                        onDragEnd = {
                            val commit = com.eveningoutpost.dexdrip.glucomate.domain.SlideToConfirmLogic.shouldConfirm(offsetX.value, maxOffset)
                            val rest = com.eveningoutpost.dexdrip.glucomate.domain.SlideToConfirmLogic.restingOffset(offsetX.value, maxOffset)
                            if (commit) {
                                confirmed = true
                                haptics.confirm()
                                scope.launch { offsetX.animateTo(rest, tween(if (rm) 0 else Motion.FAST)) }
                                onConfirm()
                            } else {
                                scope.launch { offsetX.animateTo(rest, tween(if (rm) 0 else Motion.MEDIUM)) }
                            }
                        },
                        onHorizontalDrag = { _, drag ->
                            if (confirmed) return@detectHorizontalDragGestures
                            scope.launch {
                                offsetX.snapTo(com.eveningoutpost.dexdrip.glucomate.domain.SlideToConfirmLogic.clampOffset(offsetX.value + drag, maxOffset))
                            }
                        }
                    )
                },
            contentAlignment = Alignment.Center
        ) {
            Text(if (confirmed) "✓" else "→", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Color.White)
        }
    }
}

/**
 * Checkmark that draws itself in on first composition — a small "done" moment to close
 * out the meal -> dose -> record journey. No-op instant under reduce-motion.
 */
@Composable
fun AnimatedCheck(color: Color, modifier: Modifier = Modifier, sizeDp: Int = 28) {
    val rm = reduceMotion()
    val progress = remember { Animatable(if (rm) 1f else 0f) }
    LaunchedEffect(Unit) { if (!rm) progress.animateTo(1f, tween(Motion.MEDIUM)) }
    Canvas(modifier.size(sizeDp.dp)) {
        val w = size.width; val h = size.height
        // Two segments: down-stroke then up-stroke. First half of progress draws seg1.
        val p1 = Offset(w * 0.2f, h * 0.52f)
        val p2 = Offset(w * 0.43f, h * 0.72f)
        val p3 = Offset(w * 0.8f, h * 0.28f)
        val pr = progress.value
        val seg1 = (pr / 0.5f).coerceIn(0f, 1f)
        val seg2 = ((pr - 0.5f) / 0.5f).coerceIn(0f, 1f)
        val stroke = Stroke(width = w * 0.11f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        if (seg1 > 0f) {
            val mid = Offset(p1.x + (p2.x - p1.x) * seg1, p1.y + (p2.y - p1.y) * seg1)
            drawPath(Path().apply { moveTo(p1.x, p1.y); lineTo(mid.x, mid.y) }, color, style = stroke)
        }
        if (seg2 > 0f) {
            val end = Offset(p2.x + (p3.x - p2.x) * seg2, p2.y + (p3.y - p2.y) * seg2)
            drawPath(Path().apply { moveTo(p2.x, p2.y); lineTo(end.x, end.y) }, color, style = stroke)
        }
    }
}

@Composable
fun IOBChart(injections: List<Injection>, diaHours: Double, modifier: Modifier = Modifier) {
    val c = GlucoMateTheme.colors; val now = System.currentTimeMillis(); val diaMs = (diaHours * 3600000).toLong()
    val active = injections.filter { now - it.timestamp in 0 until diaMs }
    if (active.isEmpty()) { Text("No active insulin. IOB is 0.0u.", fontSize = 12.sp, color = c.textDim, modifier = modifier.padding(vertical = 12.dp)); return }
    // Trace the curve left-to-right on first appearance so the data feels generated, not printed.
    val rm = reduceMotion()
    val progress = remember { Animatable(if (rm) 1f else 0f) }
    LaunchedEffect(Unit) { if (!rm) progress.animateTo(1f, tween(Motion.SLOW)) }
    Canvas(modifier.fillMaxWidth().height(55.dp)) {
        val w = size.width; val h = size.height; val steps = 50
        val latestEnd = active.maxOf { it.timestamp + diaMs }; val totalMin = ((latestEnd - now) / 60000.0).coerceAtLeast(60.0)
        val iobVals = (0..steps).map { i ->
            val ft = now + (i.toDouble() / steps) * totalMin * 60000; var iob = 0.0
            for (inj in active) { val m = (ft - inj.timestamp) / 60000.0; if (m in 0.0..(diaHours * 60)) { val x = m / (diaHours * 60); iob += inj.units * (1.0 - x * x * (3.0 - 2.0 * x)).coerceIn(0.0, 1.0) } }; iob
        }
        val maxIOB = iobVals.max().coerceAtLeast(0.001)
        val allPts = iobVals.mapIndexed { i, iob -> (8f + (i.toFloat() / steps) * (w - 16f)) to ((h - 8f) - (iob / (maxIOB * 1.15)).toFloat() * (h - 16f)) }
        // Reveal only the fraction of points dictated by the animation progress.
        val shown = (allPts.size * progress.value).toInt().coerceIn(2, allPts.size)
        val pts = allPts.take(shown)
        drawPath(Path().apply { moveTo(pts.first().first, h - 8f); pts.forEach { lineTo(it.first, it.second) }; lineTo(pts.last().first, h - 8f); close() }, c.insulin.copy(alpha = 0.15f))
        drawPath(Path().apply { pts.forEachIndexed { i, p -> if (i == 0) moveTo(p.first, p.second) else lineTo(p.first, p.second) } }, c.insulin, style = Stroke(width = 4f, join = StrokeJoin.Round))
        drawCircle(c.insulin, 6f, Offset(pts.first().first, pts.first().second))
    }
}

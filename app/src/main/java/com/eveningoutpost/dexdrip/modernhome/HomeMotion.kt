package com.eveningoutpost.dexdrip.modernhome

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.eveningoutpost.dexdrip.glucomate.ui.anim.reduceMotion
import kotlinx.coroutines.delay

/*
 * Fork: motion for the new home screen and the screens built in its style.
 *
 * Glucose comes first, so:
 *  - a reading is never animated through in-between values: the new number replaces the old
 *    one, sliding in the direction glucose moved, and is fully readable within a quarter second;
 *  - nothing that shows glucose waits for an entrance animation;
 *  - the only animations that repeat are for an urgent low or a sounding alarm, and they stop
 *    as soon as that's over;
 *  - with Android's "Remove animations" (or animation scale off) everything is instant.
 */
object HomeMotion {
    const val VALUE_IN = 220
    const val VALUE_OUT = 90
    const val COLOUR = 400
    const val TAB_IN = 210
    const val TAB_OUT = 90
    const val CHART_SWEEP = 550
    const val PING = 900
    const val PULSE = 1400
    const val ENTER = 220
    const val STAGGER = 35L
}

/** A spec that is instant when animations are off. */
fun <T> motionSpec(reduce: Boolean, spec: AnimationSpec<T>): AnimationSpec<T> = if (reduce) snap() else spec

/** Smoothly blends to a new colour (range changes, selection), or switches at once if animations are off. */
@Composable
fun animatedColour(target: Color, durationMs: Int = HomeMotion.COLOUR): Color {
    val rm = reduceMotion()
    val c by animateColorAsState(target, motionSpec(rm, tween(durationMs)), label = "colour")
    return c
}

/** What the reading shows; the number only animates when its text changes. */
data class ReadingFace(val text: String, val mgdl: Double)

/**
 * The glucose number. A new value slides up into place when glucose rose and down when it
 * fell; the old one leaves quickly. Never counts through intermediate values.
 */
@Composable
fun ReadingNumber(face: ReadingFace, content: @Composable (String) -> Unit) {
    val rm = reduceMotion()
    AnimatedContent(
        targetState = face,
        contentKey = { it.text },
        transitionSpec = { readingTransition(rm, initialState, targetState) },
        label = "reading",
    ) { content(it.text) }
}

private fun readingTransition(rm: Boolean, from: ReadingFace, to: ReadingFace): ContentTransform {
    if (rm || from.text == to.text) return ContentTransform(EnterTransition.None, ExitTransition.None, sizeTransform = SizeTransform(clip = false))
    val dir = HomeFormat.direction(from.mgdl, to.mgdl)
    val enter = slideInVertically(tween(HomeMotion.VALUE_IN, easing = FastOutSlowInEasing)) { h -> dir * h / 3 } +
        fadeIn(tween(HomeMotion.VALUE_IN - 60))
    val exit = slideOutVertically(tween(HomeMotion.VALUE_OUT + 60)) { h -> -dir * h / 3 } + fadeOut(tween(HomeMotion.VALUE_OUT))
    return ContentTransform(enter, exit, sizeTransform = SizeTransform(clip = false))
}

/** The trend arrow: one arrow that turns to the new direction rather than swapping glyphs. */
@Composable
fun TrendArrow(arrow: String, color: Color, style: TextStyle) {
    val rm = reduceMotion()
    val turn = HomeFormat.arrowTurn(arrow)
    if (turn == null) {
        Text(arrow, style = style, color = color)
        return
    }
    val angle by animateFloatAsState(turn.degrees,
        motionSpec(rm, spring(dampingRatio = 0.68f, stiffness = Spring.StiffnessLow)), label = "trendAngle")
    AnimatedContent(targetState = turn.glyph, transitionSpec = {
        if (rm) EnterTransition.None togetherWith ExitTransition.None
        else fadeIn(tween(160)) togetherWith fadeOut(tween(100))
    }, label = "trendGlyph") { glyph ->
        Text(glyph, style = style, color = color, modifier = Modifier.graphicsLayer { rotationZ = angle })
    }
}

/**
 * A status dot that sends out one ring each time [key] changes, e.g. when a new reading
 * arrives. Not on first show, and never repeating on its own.
 */
@Composable
fun PingDot(color: Color, key: Any?, size: Dp = 8.dp) {
    val rm = reduceMotion()
    val ring = remember { Animatable(1f) }
    val first = remember { mutableStateOf(true) }
    LaunchedEffect(key) {
        if (first.value) { first.value = false; return@LaunchedEffect }
        if (rm) return@LaunchedEffect
        ring.snapTo(0f)
        ring.animateTo(1f, tween(HomeMotion.PING, easing = LinearOutSlowInEasing))
    }
    val tint by rememberUpdatedState(color)
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(size)) {
            val p = ring.value
            if (p < 1f) {
                drawCircle(tint.copy(alpha = 0.55f * (1f - p)), radius = this.size.minDimension / 2f * (1f + 2.2f * p),
                    style = Stroke(width = 1.5.dp.toPx()))
            }
            drawCircle(tint)
        }
    }
}

/**
 * 0..1..0 breathing value while [active] (an urgent low, a sounding alarm); a constant 0
 * otherwise, or when animations are off. Read it in a draw phase to avoid recomposing.
 */
@Composable
fun rememberPulse(active: Boolean, periodMs: Int = HomeMotion.PULSE): State<Float> {
    val rm = reduceMotion()
    if (!active || rm) return remember { mutableStateOf(0f) }
    val t = rememberInfiniteTransition(label = "pulse")
    return t.animateFloat(0f, 1f, infiniteRepeatable(tween(periodMs, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "pulse")
}

/** A soft glowing outline that breathes with [pulse]; drawn just outside the element. */
fun Modifier.pulseGlow(color: Color, pulse: State<Float>, corner: Dp): Modifier = drawBehind {
    val p = pulse.value
    if (p <= 0f) return@drawBehind
    val grow = (2.dp + 4.dp * p).toPx()
    drawRoundRect(
        color = color.copy(alpha = 0.18f + 0.32f * p),
        topLeft = Offset(-grow / 2f, -grow / 2f),
        size = Size(size.width + grow, size.height + grow),
        cornerRadius = CornerRadius(corner.toPx() + grow / 2f),
        style = Stroke(width = grow),
    )
}

/**
 * Fades and lifts an element into place the first time it's shown. [index] staggers a group.
 * Only for secondary content: never for anything showing glucose.
 */
fun Modifier.enterOnce(index: Int): Modifier = composed {
    val rm = reduceMotion()
    val a = remember { Animatable(if (rm) 1f else 0f) }
    LaunchedEffect(Unit) {
        if (a.value < 1f) {
            delay(index * HomeMotion.STAGGER)
            a.animateTo(1f, tween(HomeMotion.ENTER, easing = LinearOutSlowInEasing))
        }
    }
    graphicsLayer {
        alpha = a.value
        translationY = (1f - a.value) * 10.dp.toPx()
    }
}

/** Shakes sideways each time [trigger] goes up, e.g. a Save that was refused. */
fun Modifier.shakeOn(trigger: Int): Modifier = composed {
    val rm = reduceMotion()
    val x = remember { Animatable(0f) }
    LaunchedEffect(trigger) {
        if (trigger == 0 || rm) return@LaunchedEffect
        x.animateTo(0f, keyframes {
            durationMillis = 360
            -10f at 50; 10f at 110; -7f at 170; 7f at 230; -3f at 290; 0f at 360
        })
    }
    graphicsLayer { translationX = x.value * density }
}

/** A small pop when something becomes selected (not on first show). */
fun Modifier.popWhen(selected: Boolean): Modifier = composed {
    val rm = reduceMotion()
    val scale = remember { Animatable(1f) }
    val first = remember { mutableStateOf(true) }
    LaunchedEffect(selected) {
        if (first.value) { first.value = false; return@LaunchedEffect }
        if (!selected || rm) return@LaunchedEffect
        scale.snapTo(0.82f)
        scale.animateTo(1f, spring(dampingRatio = 0.45f, stiffness = 500f))
    }
    graphicsLayer { scaleX = scale.value; scaleY = scale.value }
}

/**
 * Moving between pages at the same level (tabs, the Log tab's Food and Dose): the new page fades
 * in drifting from the side it lies on ([dir] 1 = to the right, -1 = to the left); the old one
 * fades out quickly. Instant when animations are off.
 */
fun slideThrough(rm: Boolean, dir: Int): ContentTransform {
    if (rm || dir == 0) return ContentTransform(EnterTransition.None, ExitTransition.None, sizeTransform = SizeTransform(clip = false))
    val enter = fadeIn(tween(HomeMotion.TAB_IN, delayMillis = 40, easing = FastOutSlowInEasing)) +
        slideInHorizontally(tween(HomeMotion.TAB_IN + 40, easing = FastOutSlowInEasing)) { w -> dir * w / 14 }
    val exit = fadeOut(tween(HomeMotion.TAB_OUT)) + slideOutHorizontally(tween(HomeMotion.TAB_OUT)) { w -> -dir * w / 28 }
    return ContentTransform(enter, exit, sizeTransform = SizeTransform(clip = false))
}

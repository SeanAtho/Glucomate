package com.eveningoutpost.dexdrip.modernhome

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eveningoutpost.dexdrip.glucomate.ui.anim.pressClickable
import com.eveningoutpost.dexdrip.glucomate.ui.anim.reduceMotion
import com.eveningoutpost.dexdrip.glucomate.ui.anim.rememberHaptics
import com.eveningoutpost.dexdrip.glucomate.ui.components.Mono
import com.eveningoutpost.dexdrip.glucomate.ui.theme.GlucoMateColors
import com.eveningoutpost.dexdrip.glucomate.ui.theme.GlucoMateTheme
import com.eveningoutpost.dexdrip.glucomate.ui.theme.Radius
import com.eveningoutpost.dexdrip.glucomate.ui.theme.Space
import com.eveningoutpost.dexdrip.glucomate.ui.theme.Touch
import com.eveningoutpost.dexdrip.glucomate.ui.theme.Type

/** Fork: shared building blocks for the new home screen, in GlucoMate's design system. */

fun rangeColor(range: HomeFormat.Range, c: GlucoMateColors): Color = when (range) {
    HomeFormat.Range.URGENT_LOW -> c.urgentLow
    HomeFormat.Range.LOW -> c.low
    HomeFormat.Range.IN_RANGE -> c.inRange
    HomeFormat.Range.HIGH -> c.high
    HomeFormat.Range.VERY_HIGH -> c.veryHigh
}

fun rangeDim(range: HomeFormat.Range, c: GlucoMateColors): Color = when (range) {
    HomeFormat.Range.URGENT_LOW, HomeFormat.Range.LOW -> c.lowDim
    HomeFormat.Range.IN_RANGE -> c.inRangeDim
    HomeFormat.Range.HIGH -> c.highDim
    HomeFormat.Range.VERY_HIGH -> c.orangeDim
}

fun freshnessColor(f: HomeFormat.Freshness, c: GlucoMateColors): Color = when (f) {
    HomeFormat.Freshness.FRESH -> c.inRange
    HomeFormat.Freshness.LATE -> c.high
    HomeFormat.Freshness.STALE, HomeFormat.Freshness.NONE -> c.low
}

fun levelColor(level: HomeFormat.Level, c: GlucoMateColors): Color = when (level) {
    HomeFormat.Level.GOOD -> c.inRange
    HomeFormat.Level.NORMAL -> c.textDim
    HomeFormat.Level.NOTICE -> c.high
    HomeFormat.Level.BAD -> c.low
    HomeFormat.Level.CRITICAL -> c.urgentLow
}

private fun levelWord(level: HomeFormat.Level): String? = when (level) {
    HomeFormat.Level.GOOD -> "good"
    HomeFormat.Level.NOTICE -> "needs attention"
    HomeFormat.Level.BAD, HomeFormat.Level.CRITICAL -> "problem"
    HomeFormat.Level.NORMAL -> null
}

/** A read-only status line: coloured dot, name, value. Values may run to several lines. */
@Composable
fun StatusRow(label: String, value: String, level: HomeFormat.Level) {
    val c = GlucoMateTheme.colors
    val spoken = listOfNotNull(label, value, levelWord(level)).joinToString(", ")
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(horizontal = Space.lg, vertical = Space.xs)
        .semantics(mergeDescendants = true) { contentDescription = spoken },
        verticalAlignment = Alignment.CenterVertically) {
        StatusDot(levelColor(level, c)); Spacer(Modifier.width(Space.md))
        Text(label, fontSize = Type.body, color = c.textSecondary, modifier = Modifier.weight(0.45f))
        Text(value, fontSize = Type.body, fontWeight = FontWeight.Medium,
            color = if (level >= HomeFormat.Level.BAD) levelColor(level, c) else c.textPrimary,
            modifier = Modifier.weight(0.55f), maxLines = 4, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
fun StatusDot(color: Color, size: Int = 8) {
    Box(Modifier.size(size.dp).clip(CircleShape).background(color))
}

/**
 * A titled group of rows or content, with an eyebrow label. Resizes smoothly when its content
 * changes. [glow] tints the card faintly from the top left (the reading card uses its range colour).
 */
@Composable
fun HomeCard(title: String? = null, titleColor: Color? = null, modifier: Modifier = Modifier, glow: Color? = null,
             content: @Composable () -> Unit) {
    val c = GlucoMateTheme.colors
    val rm = reduceMotion()
    val tint = animatedColour(glow ?: Color.Transparent)
    val resize: FiniteAnimationSpec<IntSize> = if (rm) snap() else spring(stiffness = Spring.StiffnessMediumLow)
    Column(modifier.fillMaxWidth().clip(RoundedCornerShape(Radius.lg)).background(c.card)
        .then(if (glow == null && tint.alpha == 0f) Modifier else Modifier.drawBehind {
            drawRect(Brush.radialGradient(listOf(tint.copy(alpha = tint.alpha * 0.16f), Color.Transparent),
                center = Offset(size.width * 0.18f, size.height * 0.3f), radius = size.width * 0.8f))
        })
        .border(1.dp, c.border, RoundedCornerShape(Radius.lg))
        .animateContentSize(resize)
        .padding(vertical = Space.sm)) {
        if (title != null) {
            Text(title.uppercase(), fontSize = Type.eyebrow, fontWeight = FontWeight.SemiBold, letterSpacing = 1.5.sp,
                color = titleColor ?: c.textDim, modifier = Modifier.padding(horizontal = Space.lg, vertical = Space.sm))
        }
        content()
    }
}

/**
 * A full-width, 56dp tappable row: label, optional detail, chevron. Disabled rows show their
 * label dimmed with no chevron (for example "Cannot calibrate right now").
 */
@Composable
fun NavRow(label: String, detail: String? = null, enabled: Boolean = true, accent: Color? = null, onClick: () -> Unit = {}) {
    val c = GlucoMateTheme.colors; val haptics = rememberHaptics()
    Row(Modifier.fillMaxWidth().heightIn(min = Touch.row)
        .pressClickable(enabled = enabled) { haptics.tick(); onClick() }
        .semantics { role = Role.Button }
        .padding(horizontal = Space.lg), verticalAlignment = Alignment.CenterVertically) {
        if (accent != null) { StatusDot(accent); Spacer(Modifier.width(Space.md)) }
        Column(Modifier.weight(1f).padding(vertical = Space.sm)) {
            Text(label, fontSize = Type.body, fontWeight = FontWeight.Medium, color = if (enabled) c.textPrimary else c.textDim,
                maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (detail != null) Text(detail, fontSize = Type.caption, color = c.textSecondary, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        if (enabled) Text("›", fontSize = 22.sp, color = c.textDim, modifier = Modifier.padding(start = Space.sm))
    }
}

/** A small stat: eyebrow label, value, optional sub-line. */
@Composable
fun Tile(label: String, value: String, color: Color, sub: String? = null, modifier: Modifier = Modifier, onClick: (() -> Unit)? = null) {
    val c = GlucoMateTheme.colors; val haptics = rememberHaptics()
    val base = modifier.clip(RoundedCornerShape(Radius.md)).background(c.card).border(1.dp, c.border, RoundedCornerShape(Radius.md))
    val clickable = if (onClick != null) base.pressClickable { haptics.tick(); onClick() } else base
    Column(clickable.heightIn(min = 76.dp).padding(horizontal = Space.md, vertical = Space.md)
        .semantics(mergeDescendants = true) { contentDescription = listOfNotNull(label, value, sub).joinToString(", ") }) {
        Text(label.uppercase(), fontSize = Type.captionSm, fontWeight = FontWeight.SemiBold, letterSpacing = 1.sp, color = c.textDim, maxLines = 1)
        Spacer(Modifier.size(Space.xs))
        val rm = reduceMotion()
        val tone = animatedColour(color)
        AnimatedContent(value, transitionSpec = {
            if (rm) fadeIn(snap()) togetherWith fadeOut(snap()) else fadeIn(tween(180)) togetherWith fadeOut(tween(90))
        }, label = "tile") { v ->
            Text(v, fontSize = Type.value, fontFamily = Mono, fontWeight = FontWeight.SemiBold, color = tone, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (sub != null) Text(sub, fontSize = Type.captionSm, color = c.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** A large pill button for the main actions, sized for one-handed use. */
@Composable
fun ActionButton(label: String, color: Color, dim: Color, modifier: Modifier = Modifier, onClick: () -> Unit) =
    ActionButtonLines(label, color, dim, modifier, 2, onClick)

/** As [ActionButton], with a one-line label (the docked quick actions). */
@Composable
fun QuickActionButton(label: String, color: Color, dim: Color, modifier: Modifier = Modifier, onClick: () -> Unit) =
    ActionButtonLines(label, color, dim, modifier, 1, onClick)

@Composable
private fun ActionButtonLines(label: String, color: Color, dim: Color, modifier: Modifier, maxLines: Int, onClick: () -> Unit) {
    val haptics = rememberHaptics()
    Box(modifier.heightIn(min = Touch.row).clip(RoundedCornerShape(Radius.md)).background(dim)
        .border(1.dp, color.copy(alpha = 0.35f), RoundedCornerShape(Radius.md))
        .pressClickable { haptics.tick(); onClick() }.semantics { role = Role.Button }
        .padding(horizontal = Space.md, vertical = Space.sm), contentAlignment = Alignment.Center) {
        Text(label, fontSize = Type.body, fontWeight = FontWeight.SemiBold, color = color, maxLines = maxLines,
            overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
    }
}

/** A row of small selectable chips, e.g. the chart's 3h / 6h / 12h / 24h choice. */
@Composable
fun <T> ChipRow(options: List<T>, selected: T, label: (T) -> String, onSelect: (T) -> Unit) {
    val c = GlucoMateTheme.colors; val haptics = rememberHaptics()
    Row(horizontalArrangement = Arrangement.spacedBy(Space.xs)) {
        options.forEach { option ->
            val active = option == selected
            val fill = animatedColour(if (active) c.elevated else c.elevated.copy(alpha = 0f), 220)
            val ink = animatedColour(if (active) c.textPrimary else c.textDim, 220)
            Box(Modifier.heightIn(min = Touch.min).clip(RoundedCornerShape(Radius.pill))
                .pressClickable { if (!active) haptics.tick(); onSelect(option) }
                .semantics { role = Role.Tab; contentDescription = label(option) + if (active) ", selected" else "" }
                .padding(horizontal = Space.xs), contentAlignment = Alignment.Center) {
                Text(label(option), fontSize = Type.caption, fontWeight = FontWeight.SemiBold, fontFamily = Mono,
                    color = ink,
                    modifier = Modifier.popWhen(active).clip(RoundedCornerShape(Radius.pill)).background(fill)
                        .padding(horizontal = Space.md, vertical = Space.xs))
            }
        }
    }
}

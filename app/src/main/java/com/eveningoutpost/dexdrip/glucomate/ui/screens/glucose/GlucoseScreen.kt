package com.eveningoutpost.dexdrip.glucomate.ui.screens.glucose
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eveningoutpost.dexdrip.glucomate.data.model.*
import com.eveningoutpost.dexdrip.glucomate.ui.anim.Motion
import com.eveningoutpost.dexdrip.glucomate.ui.anim.pressClickable
import com.eveningoutpost.dexdrip.glucomate.ui.anim.reduceMotion
import com.eveningoutpost.dexdrip.glucomate.ui.anim.rememberCountUp
import com.eveningoutpost.dexdrip.glucomate.ui.anim.rememberHaptics
import com.eveningoutpost.dexdrip.glucomate.ui.components.*
import com.eveningoutpost.dexdrip.glucomate.ui.theme.GlucoMateTheme
import com.eveningoutpost.dexdrip.glucomate.ui.theme.Space
import java.text.SimpleDateFormat
import java.util.*

@Composable
fun GlucoseScreen(latestReading: GlucoseReading?, readings: List<GlucoseReading>, injections: List<Injection>, meals: List<MealEntry>, iob: Double, tir: Double, diaHours: Double, hypoTimerRemaining: Int?, icr: Double = 10.0, isf: Double = 2.8, targetBG: Double = 6.0, onStartHypoTimer: () -> Unit, onCancelHypoTimer: () -> Unit, onCorrectHigh: () -> Unit, onQuickInject: (Double) -> Unit, onAddFood: () -> Unit = {}) {
    val c = GlucoMateTheme.colors; val scroll = rememberScrollState(); val timeFmt = remember { SimpleDateFormat("h:mm a", Locale("en", "AU")) }
    val bg = latestReading?.valueMmol ?: 0.0; val status = GlucoseStatus.fromMmol(bg); val slopeName = latestReading?.let { SlopeName.fromString(it.slopeName) } ?: SlopeName.Flat
    val bgColor by animateColorAsState(if (bg > 0) c.forGlucose(bg) else c.textDim, label = "bgc"); val isLow = bg > 0 && bg < 3.9; val isHigh = bg > 0 && bg > 10.0; val hasData = latestReading != null

    Column(Modifier.fillMaxSize().verticalScroll(scroll).padding(horizontal = Space.xl).padding(bottom = 90.dp)) {
        Spacer(Modifier.height(8.dp))
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            val bgAnim = rememberCountUp(bg.toFloat())
            Text(if (hasData) "%.1f".format(bgAnim) else "--", fontSize = 48.sp, fontFamily = Mono, fontWeight = FontWeight.Bold, color = bgColor, letterSpacing = (-2).sp)
            Text("mmol/L", fontSize = 14.sp, color = c.textSecondary, modifier = Modifier.padding(top = 4.dp))
        }
        Spacer(Modifier.height(12.dp))
        if (!hasData) {
            GMCard { Text("Waiting for a sensor reading…", fontSize = 14.sp, fontWeight = FontWeight.Medium, color = c.textSecondary); Spacer(Modifier.height(8.dp))
                Text("• Broadcast Locally = ON\n• Compatible Broadcast = ON\n• Identify receiver = your package name", fontSize = 12.sp, color = c.textDim, lineHeight = 20.sp)
                Spacer(Modifier.height(8.dp)); Text("Use the Dose tab for manual entry.", fontSize = 11.sp, color = c.inRange) }
        } else {
            Row(Modifier.align(Alignment.CenterHorizontally).clip(RoundedCornerShape(24.dp)).background(c.forGlucoseDim(bg)).border(1.dp, bgColor.copy(alpha = 0.15f), RoundedCornerShape(24.dp)).padding(horizontal = 20.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(slopeName.arrow, fontSize = 18.sp, color = bgColor); Text(status.label, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = bgColor)
                Box(Modifier.width(1.dp).height(14.dp).background(c.border)); Text(slopeName.label, fontSize = 12.sp, color = c.textSecondary)
            }
        }
        // Low BG carb correction suggestion
        if (hasData && bg < 3.9 && bg > 0) {
            Spacer(Modifier.height(10.dp))
            val deficit = targetBG - bg
            // Precise: carbs needed = (target - current) × ICR / ISF
            val preciseCarbsNeeded = if (isf > 0) (deficit * icr / isf) else 15.0
            // IOB will continue dropping BG — need extra carbs to offset
            val iobCarbsNeeded = if (isf > 0) (iob * icr) else 0.0
            val totalCarbsNeeded = (preciseCarbsNeeded + iobCarbsNeeded).toInt().coerceIn(10, 60)
            val isUrgent = bg < 3.0
            val cardColor = if (isUrgent) c.urgentLow else c.low
            val cardBg = if (isUrgent) c.urgentLow.copy(alpha = 0.12f) else c.lowDim
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(cardBg)
                .border(1.dp, cardColor.copy(alpha = 0.3f), RoundedCornerShape(14.dp)).padding(14.dp)) {
                Text(if (isUrgent) "⚠ URGENT — TREAT NOW" else "LOW — SUGGESTED CARBS",
                    fontSize = 10.sp, fontWeight = FontWeight.SemiBold, color = cardColor, letterSpacing = 1.sp)
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("${totalCarbsNeeded}g", fontSize = 28.sp, fontFamily = Mono, fontWeight = FontWeight.Bold, color = cardColor)
                    Text("fast carbs", fontSize = 13.sp, color = c.textSecondary, modifier = Modifier.padding(bottom = 4.dp))
                }
                Spacer(Modifier.height(6.dp))
                Text("To raise from %.1f → %.1f mmol/L".format(bg, targetBG), fontSize = 11.sp, color = c.textSecondary)
                if (iob > 0.5) Text("Includes ${iobCarbsNeeded.toInt()}g extra for %.1fu active IOB".format(iob), fontSize = 11.sp, color = cardColor.copy(alpha = 0.8f))
                Spacer(Modifier.height(8.dp))
                val examples = when {
                    totalCarbsNeeded <= 15 -> "≈ 4 jelly beans · 150mL juice · 3 glucose tabs"
                    totalCarbsNeeded <= 25 -> "≈ 6 jelly beans · 250mL juice · 5 glucose tabs"
                    totalCarbsNeeded <= 40 -> "≈ 10 jelly beans · 375mL juice · 1 can soft drink"
                    else -> "≈ 375mL juice + glucose tabs · treat in stages"
                }
                Text(examples, fontSize = 10.sp, color = c.textDim, lineHeight = 15.sp)
            }
        }
        // Hypo timer
        if (hypoTimerRemaining != null) { Spacer(Modifier.height(12.dp)); val done = hypoTimerRemaining <= 0
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(if (done) c.inRangeDim else c.lowDim).border(1.dp, (if (done) c.inRange else c.low).copy(alpha = 0.3f), RoundedCornerShape(14.dp)).padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                if (done) { Text("Time to recheck BG", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = c.inRange); Spacer(Modifier.height(4.dp)); Text("15 minutes since hypo treatment", fontSize = 12.sp, color = c.textSecondary); Spacer(Modifier.height(12.dp)); Box(Modifier.clip(RoundedCornerShape(10.dp)).background(c.inRange).pressClickable { onCancelHypoTimer() }.padding(horizontal = 24.dp, vertical = 10.dp)) { Text("Dismiss", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Color.White) }
                } else {
                    Text("HYPO TREATMENT TIMER", fontSize = 10.sp, fontWeight = FontWeight.SemiBold, color = c.low, letterSpacing = 1.5.sp); Spacer(Modifier.height(10.dp))
                    // Draining progress ring behind the countdown — easier to read at a glance during a low.
                    val totalSec = 15 * 60f
                    val rmG = reduceMotion()
                    val frac by animateFloatAsState((hypoTimerRemaining / totalSec).coerceIn(0f, 1f), tween(if (rmG) 0 else Motion.SLOW), label = "hypoRing")
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.size(96.dp)) {
                        CircularProgressIndicator(progress = { 1f }, modifier = Modifier.fillMaxSize(), color = c.low.copy(alpha = 0.15f), strokeWidth = 6.dp)
                        CircularProgressIndicator(progress = { frac }, modifier = Modifier.fillMaxSize(), color = c.low, strokeWidth = 6.dp)
                        Text("%d:%02d".format(hypoTimerRemaining / 60, hypoTimerRemaining % 60), fontSize = 22.sp, fontFamily = Mono, fontWeight = FontWeight.Bold, color = c.low)
                    }
                    Spacer(Modifier.height(10.dp)); Text("Recheck BG when timer ends", fontSize = 12.sp, color = c.textSecondary); Spacer(Modifier.height(10.dp)); Text("Cancel", fontSize = 12.sp, color = c.textDim, modifier = Modifier.pressClickable { onCancelHypoTimer() })
                }
            }
        }
        // Action bar
        if (hasData) { Spacer(Modifier.height(14.dp)); Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (isLow && hypoTimerRemaining == null) ActionBtn("Treated low", "Start 15min timer", c.low, Modifier.weight(1f), onStartHypoTimer)
            if (isHigh) ActionBtn("Correct high", "No food, just correction", c.veryHigh, Modifier.weight(1f), onCorrectHigh)
            if (!isLow && !isHigh) ActionBtn("Add food", "Search or estimate carbs", c.food, Modifier.weight(1f), onAddFood)
            QuickInjectBtn(Modifier.weight(1f), c.insulin, onQuickInject)
        } }
        // Stats row
        if (readings.isNotEmpty()) { Spacer(Modifier.height(14.dp))
            val avg = readings.map { it.valueMmol }.average(); val lo = readings.minOf { it.valueMmol }; val hi = readings.maxOf { it.valueMmol }; val tirI = tir.toInt()
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) { StatCard("AVG", "%.1f".format(avg), c.forGlucose(avg), Modifier.weight(1f)); StatCard("LOW", "%.1f".format(lo), c.forGlucose(lo), Modifier.weight(1f)); StatCard("HIGH", "%.1f".format(hi), c.forGlucose(hi), Modifier.weight(1f)); StatCard("TIR", "${tirI}%", if (tirI >= 70) c.inRange else c.high, Modifier.weight(1f)) }
        }
        if (iob > 0) { Spacer(Modifier.height(10.dp)); GMCard { SectionLabel("ACTIVE INSULIN (IOB)"); Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(6.dp)) { Text("%.1f".format(iob), fontSize = 22.sp, fontFamily = Mono, fontWeight = FontWeight.Bold, color = c.insulin); Text("units active", fontSize = 12.sp, color = c.textSecondary, modifier = Modifier.padding(bottom = 2.dp)) }; Spacer(Modifier.height(6.dp)); IOBChart(injections, diaHours) } }
        Spacer(Modifier.height(16.dp))
    }
}
@Composable private fun ActionBtn(label: String, sub: String, color: Color, modifier: Modifier, onClick: () -> Unit) { val c = GlucoMateTheme.colors; val haptics = rememberHaptics(); Column(modifier.clip(RoundedCornerShape(12.dp)).background(color.copy(alpha = 0.1f)).border(1.dp, color.copy(alpha = 0.25f), RoundedCornerShape(12.dp)).pressClickable { haptics.tick(); onClick() }.padding(14.dp), horizontalAlignment = Alignment.CenterHorizontally) { Text(label, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = color); Text(sub, fontSize = 9.sp, color = c.textDim, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 2.dp)) } }
@Composable private fun QuickInjectBtn(modifier: Modifier, color: Color, onInject: (Double) -> Unit) {
    val c = GlucoMateTheme.colors; val haptics = rememberHaptics(); var exp by remember { mutableStateOf(false) }; var units by remember { mutableStateOf(1f) }; var logged by remember { mutableStateOf(false) }
    Column(modifier.clip(RoundedCornerShape(12.dp)).background(color.copy(alpha = 0.1f)).border(1.dp, color.copy(alpha = 0.25f), RoundedCornerShape(12.dp)).clickable { exp = !exp; logged = false }.padding(14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        if (!exp) { Text("Quick inject", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = color); Text("Log without meal", fontSize = 9.sp, color = c.textDim, modifier = Modifier.padding(top = 2.dp)) }
        else if (logged) { Text("✓ ${units}u logged", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = c.inRange) }
        else { Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(Modifier.size(44.dp).clip(CircleShape).background(c.elevated).clickable { if (units > 0.5f) { units -= 0.5f; haptics.tick() } }.semantics { contentDescription = "Decrease dose by 0.5 units" }, contentAlignment = Alignment.Center) { Text("−", fontSize = 18.sp, color = c.textPrimary) }
            Text("%.1f".format(units), fontSize = 18.sp, fontFamily = Mono, fontWeight = FontWeight.Bold, color = color)
            Box(Modifier.size(44.dp).clip(CircleShape).background(c.elevated).clickable { if (units < 30f) { units += 0.5f; haptics.tick() } }.semantics { contentDescription = "Increase dose by 0.5 units" }, contentAlignment = Alignment.Center) { Text("+", fontSize = 18.sp, color = c.textPrimary) }
        }; Text("units", fontSize = 10.sp, color = c.textDim); Spacer(Modifier.height(8.dp))
        Box(Modifier.clip(RoundedCornerShape(8.dp)).background(color).clickable { haptics.confirm(); onInject(units.toDouble()); logged = true }.padding(horizontal = 20.dp, vertical = 8.dp)) { Text("Log injection", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Color.White) } }
    }
}

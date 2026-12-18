package com.eveningoutpost.dexdrip.glucomate.ui.screens.dose
import androidx.compose.material3.TextButton
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.core.tween
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eveningoutpost.dexdrip.glucomate.data.model.*
import com.eveningoutpost.dexdrip.glucomate.domain.*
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
fun DoseScreen(latestReading: GlucoseReading?, doseResult: DoseCalculator.DoseResult?, injections: List<Injection>, iob: Double, totalCarbs: Int, mealItemCount: Int, manualBG: String, doseConfirmed: Boolean, doseLogged: Boolean, correctionOnly: Boolean = false, settings: UserSettings, onManualBGChange: (String) -> Unit, onConfirmDose: () -> Unit, onRecordInjection: (Double, Int, String) -> Unit, onClearCorrectionOnly: () -> Unit = {}, onNavigateToFood: () -> Unit = {}, onStartNewMeal: () -> Unit = {},
               manualConfirmed: Boolean = false, onConfirmManual: () -> Unit = {}) {
    val c = GlucoMateTheme.colors; val haptics = rememberHaptics(); val scroll = rememberScrollState(); val timeFmt = remember { SimpleDateFormat("h:mm a", Locale("en", "AU")) }
    val freshSensor = com.eveningoutpost.dexdrip.glucomate.domain.ManualBg.freshSensor(latestReading?.valueMmol, latestReading?.timestamp)
    val manualBGValue = com.eveningoutpost.dexdrip.glucomate.domain.ManualBg.parse(manualBG, freshSensor, manualConfirmed); val bg = manualBGValue ?: latestReading?.valueMmol ?: 0.0
    val bgColor = if (bg > 0) c.forGlucose(bg) else c.textDim; val slopeName = latestReading?.let { SlopeName.fromString(it.slopeName) } ?: SlopeName.Flat
    val isManualEntry = manualBGValue != null; val safety = doseResult?.safety; val rm = reduceMotion()

    Column(Modifier.fillMaxSize().verticalScroll(scroll).padding(horizontal = Space.xl).padding(bottom = 90.dp)) {
        Spacer(Modifier.height(6.dp))
        // Correction-only header
        if (correctionOnly) {
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(c.orangeDim).border(1.dp, c.veryHigh.copy(alpha = 0.2f), RoundedCornerShape(12.dp)).padding(14.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                Column { Text("Correction only", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = c.veryHigh); Text("No food — correcting high BG", fontSize = 11.sp, color = c.textSecondary) }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Text("Add food", fontSize = 12.sp, color = c.food, fontWeight = FontWeight.Medium, modifier = Modifier.clickable { onNavigateToFood() }); Text("×", fontSize = 16.sp, color = c.textDim, modifier = Modifier.clickable { onClearCorrectionOnly() }) }
            }; Spacer(Modifier.height(12.dp))
        }
        // BG display
        SectionLabel("CURRENT GLUCOSE"); Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(verticalAlignment = Alignment.Bottom) {
                Text(if (bg > 0) "%.1f".format(bg) else "--", fontSize = 28.sp, fontFamily = Mono, fontWeight = FontWeight.Bold, color = bgColor, letterSpacing = (-1).sp)
                Text(" mmol/L", fontSize = 14.sp, color = c.textSecondary, modifier = Modifier.padding(bottom = 6.dp, start = 4.dp))
                if (!isManualEntry && latestReading != null) Text(" ${slopeName.arrow}", fontSize = 18.sp, color = bgColor, modifier = Modifier.padding(bottom = 5.dp, start = 6.dp))
            }
            if (isManualEntry) Text("Manual entry", fontSize = 11.sp, color = c.high, modifier = Modifier.padding(top = 4.dp))
            else if (latestReading == null) Text("No sensor reading — enter BG below", fontSize = 11.sp, color = c.veryHigh, modifier = Modifier.padding(top = 4.dp))
        }
        // Manual BG override
        Spacer(Modifier.height(12.dp)); GMCard {
            Text("Manual BG override", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = c.textDim, letterSpacing = 1.sp)
            Spacer(Modifier.height(8.dp))
            TextField(value = manualBG, onValueChange = onManualBGChange, placeholder = { Text("e.g. 8.5", color = c.textDim) }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                colors = TextFieldDefaults.colors(focusedContainerColor = c.elevated, unfocusedContainerColor = c.elevated, focusedTextColor = c.textPrimary, cursorColor = c.high, focusedIndicatorColor = c.high, unfocusedIndicatorColor = c.border))
            // Fork (SEC-008): say why a typed value isn't used, instead of dosing from it
            when (val check = com.eveningoutpost.dexdrip.glucomate.domain.ManualBg.check(manualBG, freshSensor)) {
                is com.eveningoutpost.dexdrip.glucomate.domain.ManualBg.Check.Refused ->
                    Text(check.reason, fontSize = 11.sp, color = c.veryHigh, modifier = Modifier.padding(top = 4.dp))
                is com.eveningoutpost.dexdrip.glucomate.domain.ManualBg.Check.Confirm -> if (!manualConfirmed) {
                    Text(check.reason, fontSize = 11.sp, color = c.veryHigh, modifier = Modifier.padding(top = 4.dp))
                    TextButton(onClick = { haptics.tick(); onConfirmManual() }) {
                        Text("Use ${"%.1f".format(check.mmol)} anyway", color = c.high, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    }
                } else {
                    Text("Using ${"%.1f".format(check.mmol)} as you confirmed", fontSize = 11.sp, color = c.high, modifier = Modifier.padding(top = 4.dp))
                }
                else -> {}
            }
        }
        // Safety alerts.
        // BLOCKS are safety-critical — they appear instantly (fade only, no expand delay).
        // WARNINGS/INFO get the smoother expand-in since they're advisory.
        if (safety != null) { Spacer(Modifier.height(12.dp))
            safety.blocks.forEach { a ->
                AnimatedVisibility(visible = true, enter = fadeIn(tween(if (rm) 0 else Motion.FAST))) {
                    GMCard(Modifier.padding(bottom = 8.dp).border(2.dp, c.low, RoundedCornerShape(14.dp))) { Text("⛔ ${a.title}", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = c.low); Spacer(Modifier.height(4.dp)); Text(a.message, fontSize = 12.sp, color = c.textSecondary) }
                }
            }
            safety.warnings.forEach { a -> val col = if (a.severity == AlertSeverity.WARNING) c.high else c.textSecondary
                AnimatedVisibility(visible = true,
                    enter = fadeIn(tween(if (rm) 0 else Motion.MEDIUM)) + expandVertically(tween(if (rm) 0 else Motion.MEDIUM)),
                    exit = fadeOut(tween(if (rm) 0 else Motion.FAST)) + shrinkVertically(tween(if (rm) 0 else Motion.FAST))) {
                    GMCard(Modifier.padding(bottom = 8.dp).border(1.dp, col.copy(alpha = 0.3f), RoundedCornerShape(14.dp))) { Text("⚠ ${a.title}", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = col); Spacer(Modifier.height(2.dp)); Text(a.message, fontSize = 11.sp, color = c.textSecondary) }
                }
            }
        }
        // Calculation breakdown
        if (doseResult != null && bg > 0) { Spacer(Modifier.height(12.dp)); val sf = doseResult.safety; val bgForCalc = doseResult.currentBG; val predicted = doseResult.predictedBG; val hasPrediction = doseResult.usedPrediction && kotlin.math.abs(predicted - bgForCalc) > 0.1
            GMCard { SectionLabel("CALCULATION BREAKDOWN")
                BreakdownRow("Current BG", "%.1f mmol/L".format(bgForCalc), if (isManualEntry) "Manual entry" else if (latestReading != null) "Sensor · ${slopeName.label}" else "No data", bgColor)
                if (hasPrediction) {
                    val trendDir = if (predicted > bgForCalc) "↗" else "↘"
                    val predColor = c.forGlucose(predicted)
                    BreakdownRow("Predicted BG", "$trendDir %.1f mmol/L".format(predicted), "In ~15min · used for correction", predColor)
                }
                BreakdownRow("Target BG", "%.1f mmol/L".format(settings.targetBG), color = c.inRange)
                BreakdownRow("Net carbs", "${totalCarbs}g", if (correctionOnly) "Correction only — no food" else if (mealItemCount > 0) "$mealItemCount item${if (mealItemCount > 1) "s" else ""}" else "Add food in Food tab", c.food)
                GMDivider()
                val activeICR = settings.activeICR(); val activeISF = settings.activeISF()
                val profileLabel = if (settings.profilesEnabled) " (${settings.activeProfile().name})" else ""
                BreakdownRow("Carb dose", "%.1fu".format(sf.adjustedCarbDose), "${totalCarbs}g ÷ %.1f ICR%s".format(activeICR, profileLabel), c.food)
                BreakdownRow("Correction", "%.1fu".format(sf.adjustedCorrDose),
                    if (sf.adjustedCorrDose > 0 && hasPrediction) "Predicted %.1f − %.1f ÷ %.1f ISF%s".format(predicted, settings.targetBG, activeISF, profileLabel)
                    else if (sf.adjustedCorrDose > 0) "%.1f − %.1f ÷ %.1f ISF%s".format(bgForCalc, settings.targetBG, activeISF, profileLabel)
                    else if (hasPrediction && predicted <= settings.targetBG) "Trend → predicted %.1f at target".format(predicted)
                    else if (bgForCalc <= settings.targetBG) "At target — no correction"
                    else "Reduced by safety rules", c.veryHigh)
                if (sf.iobUsed > 0) BreakdownRow("IOB applied", "−%.1fu".format(sf.iobUsed), "Offsets correction first, then ≤50%% of carbs · %.1fu active".format(iob), c.insulin)
                GMDivider()
                // TOTAL
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(if (sf.isBlocked) c.lowDim else c.insulinDim).padding(14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("SUGGESTED DOSE", fontSize = 10.sp, fontWeight = FontWeight.SemiBold, color = c.textDim, letterSpacing = 1.5.sp)
                    val doseAnim = rememberCountUp(sf.totalDose.toFloat())
                    Text("%.1f".format(doseAnim), fontSize = 36.sp, fontFamily = Mono, fontWeight = FontWeight.Bold, letterSpacing = (-2).sp, color = if (sf.isBlocked) c.low else c.insulin, modifier = Modifier.padding(top = 4.dp))
                    Text("u", fontSize = 14.sp, color = c.textSecondary)
                    Text("%.1fu carb + %.1fu correction".format(sf.adjustedCarbDose, sf.adjustedCorrDose) + (if (sf.iobUsed > 0) " − %.1fu IOB".format(sf.iobUsed) else "") + (if (sf.isCapped) " (capped)" else ""), fontSize = 11.sp, color = c.textSecondary, modifier = Modifier.padding(top = 8.dp))
                    // Confirm large dose — slide gesture (deliberate, can't be triggered by an accidental tap)
                    if (sf.requiresConfirmation && !doseConfirmed) { Spacer(Modifier.height(16.dp)); Text("Large dose (${SafetyEngine.CONFIRMATION_THRESHOLD.toInt()}u+) — confirm", fontSize = 12.sp, color = c.high); Spacer(Modifier.height(10.dp)); SlideToConfirm("Slide to confirm %.1fu".format(sf.totalDose), c.high) { onConfirmDose() } }
                    // Record
                    if ((doseConfirmed || !sf.requiresConfirmation) && !doseLogged) {
                        if (sf.totalDose > 0) {
                            Spacer(Modifier.height(16.dp)); Text("Did you inject?", fontSize = 12.sp, color = c.textSecondary, textAlign = TextAlign.Center); Spacer(Modifier.height(10.dp))
                            SlideToConfirm("Slide to record %.1fu".format(sf.totalDose), c.insulin) { onRecordInjection(sf.totalDose, totalCarbs, if (correctionOnly) "Correction only" else "${totalCarbs}g carbs + correction") }
                            if (settings.syncToXdrip) { Spacer(Modifier.height(8.dp)); Text("↔ Will be saved as a treatment", fontSize = 10.sp, color = c.textDim) }
                        } else if (totalCarbs > 0) {
                            Spacer(Modifier.height(16.dp)); Text("No insulin needed (IOB covers it)", fontSize = 12.sp, color = c.textSecondary, textAlign = TextAlign.Center); Spacer(Modifier.height(10.dp))
                            Row(Modifier.clip(RoundedCornerShape(12.dp)).background(c.food).pressClickable { haptics.tick(); onRecordInjection(0.0, totalCarbs, "Carbs only — no insulin") }.padding(horizontal = 28.dp, vertical = 13.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text("Log ${totalCarbs}g carbs (0u)", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
                            }
                        }
                    }
                    // Logged
                    if (doseLogged) { Spacer(Modifier.height(14.dp)); Column(Modifier.clip(RoundedCornerShape(12.dp)).background(c.inRangeDim).padding(12.dp).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                        AnimatedCheck(c.inRange, sizeDp = 32); Spacer(Modifier.height(6.dp))
                        if (sf.totalDose > 0) Text("%.1fu logged at %s".format(sf.totalDose, timeFmt.format(Date())), fontSize = 13.sp, fontWeight = FontWeight.Medium, color = c.inRange)
                        if (totalCarbs > 0) Text("${totalCarbs}g carbs recorded", fontSize = 13.sp, fontWeight = FontWeight.Medium, color = c.inRange, modifier = Modifier.padding(top = if (sf.totalDose > 0) 2.dp else 0.dp))
                        if (sf.totalDose == 0.0 && totalCarbs > 0) Text("No insulin — carbs only", fontSize = 11.sp, color = c.textDim, modifier = Modifier.padding(top = 2.dp))
                    }; if (settings.syncToXdrip) { Spacer(Modifier.height(8.dp)); SyncBadge(true, "Saved as a treatment") }
                        // Start new meal button
                        Spacer(Modifier.height(16.dp))
                        Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(c.food.copy(alpha = 0.1f)).border(1.dp, c.food.copy(alpha = 0.25f), RoundedCornerShape(10.dp)).clickable { onStartNewMeal() }.padding(vertical = 12.dp), contentAlignment = Alignment.Center) {
                            Text("Start new meal →", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = c.food)
                        }
                    }
                }
            }
        }
        // IOB curve
        if (iob > 0) { Spacer(Modifier.height(12.dp)); GMCard { SectionLabel("IOB DECAY CURVE"); IOBChart(injections, settings.diaHours) } }
        // Recent injections
        val recent = injections.take(5); if (recent.isNotEmpty()) { Spacer(Modifier.height(12.dp)); GMCard { SectionLabel("RECENT INJECTIONS")
            recent.forEach { inj -> Row(Modifier.fillMaxWidth().padding(bottom = 6.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                Column { Text("%.1fu".format(inj.units), fontSize = 13.sp, fontFamily = Mono, fontWeight = FontWeight.SemiBold, color = c.insulin); Text(timeFmt.format(Date(inj.timestamp)), fontSize = 10.sp, color = c.textDim) }
                Column(horizontalAlignment = Alignment.End) { Text(inj.note, fontSize = 11.sp, color = c.textSecondary, maxLines = 1); if (inj.syncedToXdrip) SyncBadge(true) }
            } }
        } }
        Spacer(Modifier.height(16.dp))
    }
}

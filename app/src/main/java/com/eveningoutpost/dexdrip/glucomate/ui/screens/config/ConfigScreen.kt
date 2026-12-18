package com.eveningoutpost.dexdrip.glucomate.ui.screens.config
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eveningoutpost.dexdrip.glucomate.data.FoodsTransfer
import com.eveningoutpost.dexdrip.glucomate.data.model.UserSettings
import com.eveningoutpost.dexdrip.glucomate.data.model.TimeProfile
import com.eveningoutpost.dexdrip.glucomate.ui.anim.pressClickable
import com.eveningoutpost.dexdrip.glucomate.ui.anim.rememberHaptics
import com.eveningoutpost.dexdrip.glucomate.ui.components.*
import com.eveningoutpost.dexdrip.glucomate.ui.theme.GlucoMateTheme
import com.eveningoutpost.dexdrip.glucomate.ui.theme.Radius
import com.eveningoutpost.dexdrip.glucomate.ui.theme.Space
import com.eveningoutpost.dexdrip.glucomate.ui.theme.Touch
import com.eveningoutpost.dexdrip.glucomate.ui.theme.Type

@Composable
fun ConfigScreen(settings: UserSettings, onUpdateSettings: ((UserSettings) -> UserSettings) -> Unit, packageName: String = "", latestReadingTime: Long? = null, readingCount: Int = 0, onTestTreatment: () -> Unit = {}, onTestReading: () -> Unit = {}, onExportCSV: () -> Unit = {}, exportPath: String? = null, onExportFoods: (android.net.Uri) -> Unit = {}, onImportFoods: (android.net.Uri) -> Unit = {}, foodsMessage: String? = null) {
    val c = GlucoMateTheme.colors; val scroll = rememberScrollState(); val haptics = rememberHaptics()
    // Fork: Android's file picker, for saving and opening "My Foods" files
    val exportFoodsLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(FoodsTransfer.MIME_TYPE)) { uri -> if (uri != null) onExportFoods(uri) }
    val importFoodsLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> if (uri != null) onImportFoods(uri) }
    Column(Modifier.fillMaxSize().verticalScroll(scroll).padding(horizontal = Space.xl).padding(bottom = 90.dp)) {
        Spacer(Modifier.height(Space.sm))
        // Fork: GlucoMate runs inside xDrip, so there is no app link to set up or test, and xDrip
        // looks after its own background running.
        GMCard { SectionLabel("DATA", c.inRange)
            Text("Part of GlucoMate. Readings come straight from your sensor data, and every dose or carb entry you record here is saved as a treatment. Insulin on board counts every treatment, wherever it was logged.", fontSize = 12.sp, color = c.textSecondary, lineHeight = 18.sp); Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), Arrangement.SpaceBetween) { Text("Recent readings:", fontSize = 12.sp, color = c.textSecondary); Text("$readingCount", fontSize = 14.sp, fontFamily = Mono, fontWeight = FontWeight.SemiBold, color = if (readingCount > 0) c.inRange else c.veryHigh) }
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) { Text("Last reading:", fontSize = 12.sp, color = c.textSecondary); Text(if (latestReadingTime != null) "${((System.currentTimeMillis() - latestReadingTime) / 60000)}min ago" else "Never", fontSize = 14.sp, fontFamily = Mono, fontWeight = FontWeight.SemiBold, color = if (latestReadingTime != null) c.inRange else c.veryHigh) }
        }; Spacer(Modifier.height(12.dp))
        // Insulin parameters
        GMCard { SectionLabel("INSULIN PARAMETERS")
            SettingSlider("ICR (Insulin-to-Carb Ratio)", "1 unit covers this many grams", settings.icr.toFloat(), 1f, 30f, 0.5f, c.food) { v -> onUpdateSettings { it.copy(icr = v.toDouble()) } }
            SettingSlider("ISF (Insulin Sensitivity Factor)", "1 unit drops BG by this many mmol/L", settings.isf.toFloat(), 0.5f, 10f, 0.1f, c.veryHigh) { v -> onUpdateSettings { it.copy(isf = v.toDouble()) } }
            SettingSlider("Target BG", "Aim for this reading (mmol/L)", settings.targetBG.toFloat(), 4.0f, 8.0f, 0.1f, c.inRange) { v -> onUpdateSettings { it.copy(targetBG = v.toDouble()) } }
            SettingSlider("DIA (Duration of Insulin Action)", "Hours until insulin is fully absorbed", settings.diaHours.toFloat(), 2f, 8f, 0.5f, c.insulin) { v -> onUpdateSettings { it.copy(diaHours = v.toDouble()) } }
        }; Spacer(Modifier.height(12.dp))
        // Time-of-day profiles
        GMCard { SectionLabel("TIME-OF-DAY PROFILES", c.insulin)
            Text("Different ICR and ISF for different times of day. When enabled, the dose calculator automatically uses the profile matching the current time.", fontSize = 11.sp, color = c.textDim, lineHeight = 16.sp)
            Spacer(Modifier.height(10.dp))
            // Toggle
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) { Text("Use time profiles", fontSize = 13.sp, fontWeight = FontWeight.Medium, color = c.textPrimary); Text(if (settings.profilesEnabled) "Active — using ${settings.activeProfile().name} profile now" else "Off — using single ICR/ISF above", fontSize = 10.sp, color = if (settings.profilesEnabled) c.insulin else c.textDim) }
                GMToggle(checked = settings.profilesEnabled, onColor = c.insulin) { onUpdateSettings { it.copy(profilesEnabled = !it.profilesEnabled) } }
            }
            if (settings.profilesEnabled) {
                Spacer(Modifier.height(12.dp))
                // Visual timeline bar
                val hours = (0..23).toList()
                val profiles = settings.profiles.sortedBy { it.startHour }
                val profileColors = listOf(Color(0xFF2196F3), Color(0xFF4CAF50), Color(0xFFFF9800), Color(0xFF9C27B0), Color(0xFFE91E63), Color(0xFF00BCD4))
                Row(Modifier.fillMaxWidth().height(28.dp).clip(RoundedCornerShape(8.dp))) {
                    profiles.forEachIndexed { idx, profile ->
                        val nextStart = if (idx + 1 < profiles.size) profiles[idx + 1].startHour else 24
                        val span = nextStart - profile.startHour
                        val fraction = span / 24f
                        val pColor = profileColors[idx % profileColors.size]
                        val currentHour = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)
                        val isActive = settings.activeProfile(currentHour) == profile
                        Box(Modifier.weight(fraction).fillMaxHeight().background(if (isActive) pColor else pColor.copy(alpha = 0.35f)), contentAlignment = Alignment.Center) {
                            Text(profile.name, fontSize = 8.sp, fontWeight = if (isActive) FontWeight.Bold else FontWeight.Normal, color = Color.White, maxLines = 1)
                        }
                    }
                }
                Row(Modifier.fillMaxWidth().padding(top = 2.dp), Arrangement.SpaceBetween) {
                    Text("12am", fontSize = 8.sp, color = c.textDim)
                    Text("6am", fontSize = 8.sp, color = c.textDim)
                    Text("12pm", fontSize = 8.sp, color = c.textDim)
                    Text("6pm", fontSize = 8.sp, color = c.textDim)
                    Text("12am", fontSize = 8.sp, color = c.textDim)
                }
                Spacer(Modifier.height(12.dp))
                // Profile cards
                var editingIdx by remember { mutableIntStateOf(-1) }
                profiles.forEachIndexed { idx, profile ->
                    val pColor = profileColors[idx % profileColors.size]
                    val currentHour = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)
                    val isActive = settings.activeProfile(currentHour) == profile
                    val isEditing = editingIdx == idx
                    Column(Modifier.fillMaxWidth().padding(bottom = 8.dp).clip(RoundedCornerShape(10.dp))
                        .background(if (isActive) pColor.copy(alpha = 0.1f) else c.elevated)
                        .border(1.dp, if (isActive) pColor.copy(alpha = 0.4f) else c.border, RoundedCornerShape(10.dp))
                        .clickable { editingIdx = if (isEditing) -1 else idx }
                        .padding(12.dp)) {
                        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Box(Modifier.size(10.dp).clip(CircleShape).background(pColor))
                                Column {
                                    Text(profile.name, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = c.textPrimary)
                                    Text("From ${"%02d".format(profile.startHour)}:00", fontSize = 10.sp, color = c.textDim)
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                Column(horizontalAlignment = Alignment.End) {
                                    Text("ICR", fontSize = 9.sp, color = c.textDim)
                                    Text("%.1f".format(profile.icr), fontSize = 14.sp, fontFamily = Mono, fontWeight = FontWeight.Bold, color = c.food)
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text("ISF", fontSize = 9.sp, color = c.textDim)
                                    Text("%.1f".format(profile.isf), fontSize = 14.sp, fontFamily = Mono, fontWeight = FontWeight.Bold, color = c.veryHigh)
                                }
                            }
                        }
                        if (isActive) { Spacer(Modifier.height(4.dp)); Text("▸ Active now", fontSize = 10.sp, fontWeight = FontWeight.SemiBold, color = pColor) }
                        // Expanded editor
                        if (isEditing) {
                            Spacer(Modifier.height(10.dp))
                            Box(Modifier.fillMaxWidth().height(1.dp).background(c.border))
                            Spacer(Modifier.height(10.dp))
                            SettingSlider("ICR", "1u covers this many grams", profile.icr.toFloat(), 1f, 30f, 0.5f, c.food) { v ->
                                onUpdateSettings { s -> s.copy(profiles = s.profiles.toMutableList().also { it[idx] = profile.copy(icr = v.toDouble()) }) }
                            }
                            SettingSlider("ISF", "1u drops BG by mmol/L", profile.isf.toFloat(), 0.5f, 10f, 0.1f, c.veryHigh) { v ->
                                onUpdateSettings { s -> s.copy(profiles = s.profiles.toMutableList().also { it[idx] = profile.copy(isf = v.toDouble()) }) }
                            }
                            if (profiles.size > 2) {
                                Text("Remove this profile", fontSize = 11.sp, color = c.low, modifier = Modifier.clickable {
                                    editingIdx = -1
                                    onUpdateSettings { s -> s.copy(profiles = s.profiles.toMutableList().also { it.removeAt(idx) }) }
                                }.padding(top = 4.dp))
                            }
                        }
                    }
                }
                // Add profile button (max 6)
                if (profiles.size < 6) {
                    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(c.elevated)
                        .border(1.dp, c.insulin.copy(alpha = 0.3f), RoundedCornerShape(10.dp))
                        .clickable {
                            val names = listOf("Early Morning", "Morning", "Late Morning", "Midday", "Afternoon", "Evening", "Night", "Late Night")
                            val usedNames = profiles.map { it.name }.toSet()
                            val newName = names.firstOrNull { it !in usedNames } ?: "Block ${profiles.size + 1}"
                            val usedHours = profiles.map { it.startHour }.toSet()
                            val newHour = (0..23).firstOrNull { it !in usedHours && (it + 1) !in usedHours } ?: 12
                            onUpdateSettings { s -> s.copy(profiles = s.profiles + com.eveningoutpost.dexdrip.glucomate.data.model.TimeProfile(newName, newHour, s.icr, s.isf)) }
                        }
                        .padding(12.dp), contentAlignment = Alignment.Center) {
                        Text("+ Add time block", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = c.insulin)
                    }
                }
            }
        }; Spacer(Modifier.height(12.dp))
        // Safety limits
        GMCard { SectionLabel("SAFETY LIMITS", c.low)
            SettingSlider("Max single bolus", "Absolute cap per injection (units)", settings.maxBolus.toFloat(), 5f, 50f, 1f, c.low) { v -> onUpdateSettings { it.copy(maxBolus = v.toDouble()) } }
            SettingSlider("Max correction", "Max correction dose (units)", settings.maxCorrection.toFloat(), 2f, 20f, 0.5f, c.veryHigh) { v -> onUpdateSettings { it.copy(maxCorrection = v.toDouble()) } }
        }; Spacer(Modifier.height(12.dp))
        // CSV export
        GMCard { SectionLabel("EXPORT FOR ENDO", c.sync)
            Text("Export 90 days of readings, injections, and meals for your endocrinologist.", fontSize = 12.sp, color = c.textSecondary, lineHeight = 18.sp); Spacer(Modifier.height(12.dp))
            if (exportPath != null) Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(c.inRangeDim).padding(12.dp)) {
                Text("✓ Exported", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = c.inRange)
                Text(exportPath, fontSize = 10.sp, color = c.textDim, modifier = Modifier.padding(top = 4.dp))
                Text("Share via Files app → find glucomate_ file", fontSize = 10.sp, color = c.textSecondary, modifier = Modifier.padding(top = 4.dp))
                Spacer(Modifier.height(8.dp))
                Text("Export again", fontSize = 12.sp, color = c.sync, fontWeight = FontWeight.Medium, modifier = Modifier.clickable { onExportCSV() })
            }
            else Box(Modifier.fillMaxWidth().heightIn(min = Touch.row).clip(RoundedCornerShape(Radius.md)).background(c.syncDim).border(1.dp, c.sync.copy(alpha = 0.3f), RoundedCornerShape(Radius.md)).pressClickable { haptics.tick(); onExportCSV() }.padding(Space.lg), contentAlignment = Alignment.Center) { Column(horizontalAlignment = Alignment.CenterHorizontally) { Text("Export CSV", fontSize = Type.body, fontWeight = FontWeight.SemiBold, color = c.sync); Text("90 days · readings + injections", fontSize = Type.captionSm, color = c.textDim) } }
        }
        Spacer(Modifier.height(12.dp))

        // Fork: My Foods export and import, to bring saved foods over from the standalone app
        GMCard { SectionLabel("MY FOODS", c.sync)
            Text("Save your foods to a file as a backup, or import a file exported from the standalone GlucoMate app. Foods you already have are not added twice.", fontSize = 12.sp, color = c.textSecondary, lineHeight = 18.sp); Spacer(Modifier.height(12.dp))
            if (foodsMessage != null) Text(foodsMessage, fontSize = 12.sp, fontWeight = FontWeight.Medium, color = if (foodsMessage.startsWith("✓")) c.inRange else c.veryHigh, modifier = Modifier.padding(bottom = 10.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                FoodsFileButton("Export", Modifier.weight(1f)) { exportFoodsLauncher.launch(FoodsTransfer.suggestedFileName()) }
                FoodsFileButton("Import", Modifier.weight(1f)) { importFoodsLauncher.launch(arrayOf("*/*")) }
            }
        }
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun SettingSlider(label: String, description: String, value: Float, min: Float, max: Float, step: Float, color: Color, onValueChange: (Float) -> Unit) {
    val c = GlucoMateTheme.colors
    Column(Modifier.padding(bottom = Space.lg)) {
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) { Text(label, fontSize = Type.caption, fontWeight = FontWeight.Medium, color = c.textPrimary); Text("%.1f".format(value).removeSuffix(".0"), fontSize = Type.bodySm, fontFamily = Mono, fontWeight = FontWeight.SemiBold, color = color) }
        Text(description, fontSize = Type.captionSm, color = c.textDim, modifier = Modifier.padding(bottom = Space.sm))
        Slider(value = value, onValueChange = onValueChange, valueRange = min..max, steps = ((max - min) / step).toInt() - 1, colors = SliderDefaults.colors(thumbColor = color, activeTrackColor = color, inactiveTrackColor = c.border))
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) { Text("$min".removeSuffix(".0"), fontSize = 9.sp, color = c.textDim); Text("$max".removeSuffix(".0"), fontSize = 9.sp, color = c.textDim) }
    }
}

/** Fork: a button in the My Foods card, styled like the CSV export button. */
@Composable
private fun FoodsFileButton(label: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val c = GlucoMateTheme.colors; val haptics = rememberHaptics()
    Box(modifier.heightIn(min = Touch.row).clip(RoundedCornerShape(Radius.md)).background(c.syncDim).border(1.dp, c.sync.copy(alpha = 0.3f), RoundedCornerShape(Radius.md)).pressClickable { haptics.tick(); onClick() }.padding(Space.lg), contentAlignment = Alignment.Center) {
        Text(label, fontSize = Type.body, fontWeight = FontWeight.SemiBold, color = c.sync)
    }
}

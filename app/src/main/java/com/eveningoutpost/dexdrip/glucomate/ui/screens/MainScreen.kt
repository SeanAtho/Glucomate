package com.eveningoutpost.dexdrip.glucomate.ui.screens
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.eveningoutpost.dexdrip.glucomate.ui.anim.Motion
import com.eveningoutpost.dexdrip.glucomate.ui.anim.reduceMotion
import com.eveningoutpost.dexdrip.glucomate.ui.anim.rememberHaptics
import com.eveningoutpost.dexdrip.glucomate.ui.components.Mono
import com.eveningoutpost.dexdrip.glucomate.ui.screens.config.ConfigScreen
import com.eveningoutpost.dexdrip.glucomate.ui.screens.dose.DoseScreen
import com.eveningoutpost.dexdrip.glucomate.ui.screens.food.FoodScreen
import com.eveningoutpost.dexdrip.glucomate.ui.screens.glucose.GlucoseScreen
import com.eveningoutpost.dexdrip.glucomate.ui.theme.GlucoMateTheme
import com.eveningoutpost.dexdrip.glucomate.viewmodel.GlucoMateViewModel

enum class Tab(val icon: String, val label: String) {
    GLUCOSE("\uD83D\uDCCA", "Glucose"), FOOD("\uD83C\uDF7D", "Food"),
    DOSE("\uD83D\uDC89", "Dose"), CONFIG("⚙", "Config")
}

@Composable
fun MainScreen(vm: GlucoMateViewModel = viewModel()) {
    val c = GlucoMateTheme.colors; var tab by rememberSaveable { mutableStateOf(Tab.GLUCOSE) }
    val rm = reduceMotion(); val haptics = rememberHaptics()
    val latestReading by vm.latestReading.collectAsState()
    val readings by vm.recentReadings.collectAsState()
    val injections by vm.injections.collectAsState()
    val meals by vm.meals.collectAsState()
    val iob by vm.iob.collectAsState()
    val tir by vm.tir.collectAsState()
    val settings by vm.settings.collectAsState()
    val mealItems by vm.currentMealItems.collectAsState()
    val totalCarbs by vm.currentMealCarbs.collectAsState()
    val searchQuery by vm.searchQuery.collectAsState()
    val searchResults by vm.searchResults.collectAsState()
    val isSearching by vm.isSearching.collectAsState()
    val searchError by vm.searchError.collectAsState()
    val customFoods by vm.customFoods.collectAsState()
    val doseResult by vm.doseResult.collectAsState()
    val manualBG by vm.manualBG.collectAsState()
    val manualBGConfirmed by vm.manualBGConfirmed.collectAsState()
    val doseConfirmed by vm.doseConfirmed.collectAsState()
    val doseLogged by vm.doseLogged.collectAsState()
    val hypoTimer by vm.hypoTimerRemaining.collectAsState()
    val correctionOnly by vm.correctionOnly.collectAsState()
    val exportPath by vm.exportPath.collectAsState()
    val foodsMessage by vm.foodsMessage.collectAsState() // Fork

    // ═══ System insets — Galaxy S25: status bar ~30dp, nav bar ~48dp ═══
    val statusBarInsets = WindowInsets.statusBars
    val navBarInsets = WindowInsets.navigationBars
    val topPadding = with(LocalDensity.current) { statusBarInsets.getTop(this).toDp() }
    val bottomPadding = with(LocalDensity.current) { navBarInsets.getBottom(this).toDp() }

    Box(Modifier.fillMaxSize().background(c.background)) {
        Column(Modifier.fillMaxSize()) {
            // ═══ HEADER — below status bar ═══
            Spacer(Modifier.height(topPadding))
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                Column {
                    Text("GLUCOMATE", fontSize = 9.sp, color = c.textDim, letterSpacing = 2.5.sp, fontWeight = FontWeight.SemiBold)
                    // Show last dose time if recent, otherwise app subtitle
                    val lastInj = injections.maxByOrNull { it.timestamp }
                    if (lastInj != null) {
                        val agoMin = ((System.currentTimeMillis() - lastInj.timestamp) / 60000).toInt()
                        val agoText = when {
                            agoMin < 1 -> "just now"
                            agoMin < 60 -> "${agoMin}min ago"
                            agoMin < 1440 -> "${agoMin / 60}h ${agoMin % 60}min ago"
                            else -> "${agoMin / 1440}d ago"
                        }
                        val doseText = if (lastInj.units > 0) "%.1fu".format(lastInj.units) else "${lastInj.carbsWithBolus.toInt()}g"
                        Text("Last: $doseText · $agoText", fontSize = 11.sp, color = c.insulin.copy(alpha = 0.7f), fontFamily = Mono, letterSpacing = (-0.3).sp)
                    } else {
                        Text("Diabetes Manager", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = c.textPrimary, letterSpacing = (-0.3).sp)
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (iob > 0) Row(Modifier.clip(RoundedCornerShape(16.dp)).background(c.insulinDim).padding(horizontal = 10.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("%.1fu".format(iob), fontSize = 11.sp, fontWeight = FontWeight.SemiBold, fontFamily = Mono, color = c.insulin) }
                    Row(Modifier.clip(RoundedCornerShape(20.dp)).background(if (settings.syncToXdrip) c.syncDim else c.inRangeDim).padding(horizontal = 10.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Box(Modifier.size(5.dp).clip(CircleShape).background(if (settings.syncToXdrip) c.sync else c.inRange))
                        Text(if (settings.syncToXdrip) "Synced" else "Read only", fontSize = 9.sp, fontWeight = FontWeight.SemiBold, color = if (settings.syncToXdrip) c.sync else c.inRange) }
                }
            }
            // ═══ CONTENT — fills remaining space ═══
            Box(Modifier.weight(1f)) {
                AnimatedContent(
                    targetState = tab,
                    transitionSpec = {
                        val forward = targetState.ordinal > initialState.ordinal
                        val d = if (rm) 0 else Motion.MEDIUM
                        (fadeIn(tween(d)) + slideInHorizontally(tween(d)) { w -> if (forward) w / 6 else -w / 6 }) togetherWith
                            fadeOut(tween(d))
                    },
                    label = "tabContent"
                ) { t ->
                    when (t) {
                        Tab.GLUCOSE -> GlucoseScreen(latestReading, readings, injections, meals, iob, tir, settings.diaHours, hypoTimer, settings.activeICR(), settings.activeISF(), settings.targetBG, vm::startHypoTimer, vm::cancelHypoTimer, { vm.startCorrectionOnly(); tab = Tab.DOSE }, vm::quickLogInjection, onAddFood = { vm.startNewMeal(); tab = Tab.FOOD })
                        Tab.FOOD -> FoodScreen(mealItems, totalCarbs, searchQuery, searchResults, isSearching, searchError, customFoods, ausnutSearch = vm::ausnutSearch, onQueryChange = vm::updateSearchQuery, onClearSearch = vm::clearSearch, onAddMealItem = vm::addMealItem, onRemoveMealItem = vm::removeMealItem, onDeleteCustomFood = vm::deleteCustomFood, onSaveFood = vm::saveFood, onLogCarbsOnly = vm::logCarbsOnly, onNavigateToDose = { tab = Tab.DOSE })
                        Tab.DOSE -> DoseScreen(latestReading, doseResult, injections, iob, totalCarbs, mealItems.size, manualBG, doseConfirmed, doseLogged, correctionOnly, settings, vm::setManualBG, vm::confirmDose, vm::recordInjection, vm::clearCorrectionOnly, onNavigateToFood = { vm.clearCorrectionOnly(); tab = Tab.FOOD }, onStartNewMeal = { vm.startNewMeal(); tab = Tab.FOOD }, manualConfirmed = manualBGConfirmed, onConfirmManual = vm::confirmManualBG)
                        Tab.CONFIG -> ConfigScreen(settings, vm::updateSettings, vm.appPackageName, latestReading?.timestamp, readings.size, onExportCSV = vm::exportCSV, exportPath = exportPath, onExportFoods = vm::exportFoodsTo, onImportFoods = vm::importFoodsFrom, foodsMessage = foodsMessage)
                    }
                }
            }
        }
        // ═══ BOTTOM NAV — above system nav bar ═══
        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(c.background)
            .padding(horizontal = 16.dp).padding(top = 6.dp, bottom = bottomPadding + 6.dp)) {
            Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(c.card)
                .border(1.dp, c.border, RoundedCornerShape(16.dp)).padding(vertical = 5.dp, horizontal = 4.dp)) {
                BoxWithConstraints(Modifier.fillMaxWidth().height(52.dp)) {
                    val n = Tab.entries.size
                    val cellW = maxWidth / n
                    val targetX = cellW * tab.ordinal
                    // Sliding highlight pill that glides between tabs.
                    val indX by animateDpAsState(targetX, spring(dampingRatio = 0.82f, stiffness = Spring.StiffnessMediumLow), label = "navIndicator")
                    Box(Modifier.offset(x = if (rm) targetX else indX).width(cellW).fillMaxHeight()
                        .clip(RoundedCornerShape(12.dp)).background(c.elevated))
                    Row(Modifier.fillMaxSize()) {
                        Tab.entries.forEach { t ->
                            val a = tab == t; val tc = when (t) { Tab.GLUCOSE -> c.inRange; Tab.FOOD -> c.food; Tab.DOSE -> c.insulin; Tab.CONFIG -> c.textSecondary }
                            val iconAlpha by animateFloatAsState(if (a) 1f else 0.4f, tween(if (rm) 0 else Motion.FAST), label = "navIcon")
                            Column(Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(12.dp))
                                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { if (t != tab) haptics.tick(); tab = t },
                                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                                Text(t.icon, fontSize = 15.sp, color = Color.White.copy(alpha = iconAlpha))
                                Spacer(Modifier.height(2.dp))
                                Text(t.label, fontSize = 9.sp, fontWeight = FontWeight.SemiBold, color = if (a) tc else c.textDim)
                            }
                        }
                    }
                }
            }
        }
    }
}

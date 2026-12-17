package com.eveningoutpost.dexdrip.modernhome

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.eveningoutpost.dexdrip.glucomate.ui.anim.pressClickable
import com.eveningoutpost.dexdrip.glucomate.ui.anim.reduceMotion
import com.eveningoutpost.dexdrip.glucomate.ui.anim.rememberHaptics
import com.eveningoutpost.dexdrip.glucomate.ui.screens.dose.DoseScreen
import com.eveningoutpost.dexdrip.glucomate.ui.screens.food.FoodScreen
import com.eveningoutpost.dexdrip.glucomate.ui.theme.GlucoMateTheme
import com.eveningoutpost.dexdrip.glucomate.ui.theme.Radius
import com.eveningoutpost.dexdrip.glucomate.ui.theme.Space
import com.eveningoutpost.dexdrip.glucomate.ui.theme.Touch
import com.eveningoutpost.dexdrip.glucomate.ui.theme.Type
import com.eveningoutpost.dexdrip.glucomate.viewmodel.GlucoMateViewModel

enum class LogPage(val label: String) { FOOD("Food"), DOSE("Dose") }

/**
 * Fork: Log, GlucoMate's food and dose flow, wired exactly as GlucoMate's own main screen wires
 * it (same view model, same callbacks), with a quick-entry button for xDrip's keypad.
 */
@Composable
fun LogTab(vm: GlucoMateViewModel, page: LogPage, onPage: (LogPage) -> Unit, onQuickEntry: () -> Unit) {
    val c = GlucoMateTheme.colors
    val latestReading by vm.latestReading.collectAsState()
    val injections by vm.injections.collectAsState()
    val iob by vm.iob.collectAsState()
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
    val correctionOnly by vm.correctionOnly.collectAsState()

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = Space.lg, vertical = Space.sm), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
            Segmented(page, onPage, Modifier.weight(1f))
            QuickEntryButton(onQuickEntry)
        }
        Box(Modifier.weight(1f)) {
            val rm = reduceMotion()
            // Food and Dose slide in from the side they sit on in the switcher above
            AnimatedContent(page, transitionSpec = { slideThrough(rm, targetState.ordinal - initialState.ordinal) },
                label = "logPage") { shownPage ->
            when (shownPage) {
                LogPage.FOOD -> FoodScreen(mealItems, totalCarbs, searchQuery, searchResults, isSearching, searchError, customFoods,
                    ausnutSearch = vm::ausnutSearch, onQueryChange = vm::updateSearchQuery, onClearSearch = vm::clearSearch,
                    onAddMealItem = vm::addMealItem, onRemoveMealItem = vm::removeMealItem, onDeleteCustomFood = vm::deleteCustomFood,
                    onSaveFood = vm::saveFood, onLogCarbsOnly = vm::logCarbsOnly, onNavigateToDose = { onPage(LogPage.DOSE) })
                LogPage.DOSE -> DoseScreen(latestReading, doseResult, injections, iob, totalCarbs, mealItems.size, manualBG, doseConfirmed,
                    doseLogged, correctionOnly, settings, vm::setManualBG, vm::confirmDose, vm::recordInjection, vm::clearCorrectionOnly,
                    onNavigateToFood = { vm.clearCorrectionOnly(); onPage(LogPage.FOOD) },
                    onStartNewMeal = { vm.startNewMeal(); onPage(LogPage.FOOD) },
                    manualConfirmed = manualBGConfirmed, onConfirmManual = vm::confirmManualBG)
            }
            }
        }
    }
}

@Composable
private fun Segmented(page: LogPage, onPage: (LogPage) -> Unit, modifier: Modifier) {
    val c = GlucoMateTheme.colors; val haptics = rememberHaptics()
    val rm = reduceMotion()
    // the highlight glides to the chosen page
    val at by animateFloatAsState(page.ordinal.toFloat(),
        motionSpec(rm, spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessMediumLow)), label = "logSegment")
    val pill = c.elevated
    Row(modifier.clip(RoundedCornerShape(Radius.md)).background(c.card).border(1.dp, c.border, RoundedCornerShape(Radius.md)).padding(3.dp)
        .drawBehind {
            val w = size.width / LogPage.entries.size
            drawRoundRect(pill, topLeft = Offset(w * at, 0f), size = Size(w, size.height), cornerRadius = CornerRadius(Radius.sm.toPx()))
        }) {
        LogPage.entries.forEach { p ->
            val active = p == page
            val accent = if (p == LogPage.FOOD) c.food else c.insulin
            Box(Modifier.weight(1f).heightIn(min = Touch.min).clip(RoundedCornerShape(Radius.sm))
                .pressClickable { if (!active) haptics.tick(); onPage(p) }
                .semantics { role = Role.Tab; contentDescription = p.label + if (active) ", selected" else "" },
                contentAlignment = Alignment.Center) {
                Text(p.label, fontSize = Type.body, fontWeight = FontWeight.SemiBold, color = animatedColour(if (active) accent else c.textDim, 220))
            }
        }
    }
}

@Composable
private fun QuickEntryButton(onClick: () -> Unit) {
    val c = GlucoMateTheme.colors; val haptics = rememberHaptics()
    Box(Modifier.width(112.dp).heightIn(min = Touch.min + 6.dp).clip(RoundedCornerShape(Radius.md)).background(c.card)
        .border(1.dp, c.border, RoundedCornerShape(Radius.md)).pressClickable { haptics.tick(); onClick() }
        .semantics { role = Role.Button; contentDescription = "Quick entry: xDrip keypad for insulin and carbs" },
        contentAlignment = Alignment.Center) {
        Text("Quick entry", fontSize = Type.bodySm, fontWeight = FontWeight.SemiBold, color = c.textSecondary)
    }
}

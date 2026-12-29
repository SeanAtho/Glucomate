package com.eveningoutpost.dexdrip.modernhome

import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eveningoutpost.dexdrip.glucomate.ui.anim.reduceMotion
import com.eveningoutpost.dexdrip.glucomate.ui.anim.rememberHaptics
import com.eveningoutpost.dexdrip.glucomate.ui.screens.config.ConfigScreen
import com.eveningoutpost.dexdrip.glucomate.ui.theme.GlucoMateTheme
import com.eveningoutpost.dexdrip.glucomate.ui.theme.Radius
import com.eveningoutpost.dexdrip.glucomate.ui.theme.Space
import com.eveningoutpost.dexdrip.glucomate.ui.theme.Type
import com.eveningoutpost.dexdrip.glucomate.viewmodel.GlucoMateViewModel

enum class HomeTab(val label: String, val icon: ImageVector) {
    TODAY("Today", Icons.Filled.Home),
    LOG("Log", Icons.Filled.Add),
    SENSOR("Sensor", Icons.Filled.Info),
    ALERTS("Alerts", Icons.Filled.Notifications),
    MORE("More", Icons.Filled.Menu),
}

/** What the shell asks its activity to do. */
class HomeActions(
    val open: (Intent) -> Unit,
    val snooze: () -> Unit,
    val quickEntry: () -> Unit,
    val classicOnce: () -> Unit,
    val classicAlways: () -> Unit,
    val leave: () -> Unit,
    val allowBackground: () -> Unit = {},
    val allowBluetoothPermission: () -> Unit = {},
)

/**
 * Fork: the new home screen's frame. Five tabs on a bottom bar within thumb reach, each with
 * an icon and a label; content scrolls above it. Back returns to Today, then leaves the app.
 */
@Composable
fun HomeShell(homeVm: HomeViewModel, gmVm: GlucoMateViewModel, actions: HomeActions) {
    val c = GlucoMateTheme.colors
    var tab by rememberSaveable { mutableStateOf(HomeTab.TODAY) }
    var logPage by rememberSaveable { mutableStateOf(LogPage.FOOD) }
    var subPage by rememberSaveable { mutableStateOf<SubPage?>(null) }
    val snapshot by homeVm.snapshot.collectAsState()
    val iob by gmVm.iob.collectAsState()
    val injections by gmVm.injections.collectAsState()
    val hypoTimer by gmVm.hypoTimerRemaining.collectAsState()

    val density = LocalDensity.current
    val top = with(density) { WindowInsets.statusBars.getTop(this).toDp() }
    val bottom = with(density) { WindowInsets.navigationBars.getBottom(this).toDp() }

    val selectTab: (HomeTab) -> Unit = { tab = it }
    val openDosing: () -> Unit = { subPage = SubPage.DOSING }
    val openSensorPage: (SensorPage) -> Unit = { tab = HomeTab.SENSOR; subPage = SubPage.of(it) }

    BackHandler {
        when {
            subPage != null -> subPage = null
            tab != HomeTab.TODAY -> tab = HomeTab.TODAY
            else -> actions.leave()
        }
    }

    Box(Modifier.fillMaxSize().background(c.background)) {
        Column(Modifier.fillMaxSize()) {
            Spacer(Modifier.height(top))
            Header(subPage?.title ?: tab.label, showBack = subPage != null) { subPage = null }
            Box(Modifier.weight(1f)) {
                // GlucoMate's own screens leave 90dp at the bottom for a bar; this bar is
                // 78dp plus the system navigation area, so make up the difference.
                val gmExtra = (bottom - 12.dp).coerceAtLeast(0.dp) + 4.dp
                val rm = reduceMotion()
                // Tabs fade through with a slight drift in the direction of travel. Short, so
                // Today's reading is back on screen within a quarter second.
                AnimatedContent(Page(tab, subPage), transitionSpec = { pageTransition(rm, initialState, targetState) },
                    label = "homeTab") { page ->
                val tab = page.tab
                val shown = page.sub
                val settingsPage = shown?.settings
                when {
                    shown == SubPage.DOSING -> Box(Modifier.padding(bottom = gmExtra)) { DosingSettings(gmVm) }
                    shown == SubPage.EVENT_LOG -> EventLogScreen(bottomPadding = 78.dp + bottom + Space.lg)
                    tab == HomeTab.LOG -> Box(Modifier.padding(bottom = gmExtra)) { LogTab(gmVm, logPage, { logPage = it }, actions.quickEntry) }
                    settingsPage != null -> Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                        .padding(horizontal = Space.lg).padding(bottom = 78.dp + bottom + Space.lg)) {
                        SettingsPageView(settingsSpec(settingsPage, LocalContext.current), actions.open)
                    }
                    shown == SubPage.CONNECTION || shown == SubPage.FIX -> Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                        .padding(horizontal = Space.lg).padding(bottom = 78.dp + bottom + Space.lg)) {
                        if (shown == SubPage.CONNECTION) {
                            ConnectionDetailsScreen(snapshot, onFix = { subPage = SubPage.FIX }, onOpen = actions.open)
                        } else {
                            FixConnectionScreen(snapshot, onChanged = { homeVm.refresh() }, onClose = { subPage = null })
                        }
                    }
                    else -> Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                        .padding(horizontal = Space.lg)
                        // Today also leaves room for its quick actions, which sit above the tab bar
                        .padding(bottom = 78.dp + bottom + Space.lg + if (tab == HomeTab.TODAY) QUICK_ACTIONS_HEIGHT else 0.dp)) {
                        // While Fix connection has readings paused, every tab but Sensor says so at the top
                        val fixing = snapshot?.takeIf { it.sensorSetup.fix.active && tab != HomeTab.SENSOR }
                        if (fixing != null) {
                            FixInProgressCard(fixing) { openSensorPage(SensorPage.FIX) }
                            Spacer(Modifier.height(Space.md))
                        }
                        when (tab) {
                            HomeTab.TODAY -> TodayTab(snapshot, iob, injections, hypoTimer,
                                onLog = { logPage = LogPage.FOOD; selectTab(HomeTab.LOG) },
                                onSensor = { selectTab(HomeTab.SENSOR) },
                                onOpen = actions.open, onSnooze = actions.snooze,
                                onStartHypoTimer = gmVm::startHypoTimer, onCancelHypoTimer = gmVm::cancelHypoTimer,
                                onFix = { item ->
                                    when (item) {
                                        HomeFormat.SetupItem.BLUETOOTH_OFF -> actions.open(Intent(Settings.ACTION_BLUETOOTH_SETTINGS))
                                        HomeFormat.SetupItem.BLUETOOTH_PERMISSION -> actions.allowBluetoothPermission()
                                        HomeFormat.SetupItem.BACKGROUND -> actions.allowBackground()
                                        HomeFormat.SetupItem.FIRST_READING -> selectTab(HomeTab.SENSOR)
                                    }
                                })
                            HomeTab.SENSOR -> SensorTab(snapshot, actions.open, onPage = openSensorPage, onChanged = { homeVm.refresh() })
                            HomeTab.ALERTS -> AlertsTab(snapshot, actions.open, onPage = { subPage = SubPage.of(it) })
                            HomeTab.MORE -> MoreTab(snapshot, actions.open, { openDosing() }, onGoTo = { selectTab(it); subPage = null },
                                onPage = { subPage = SubPage.of(it) },
                                onClassicOnce = actions.classicOnce, onClassicAlways = actions.classicAlways)
                            HomeTab.LOG -> {}
                        }
                    }
                }
                }
            }
        }
        // Today's quick actions stay in reach just above the tab bar, whatever is scrolled
        val dockSnapshot = snapshot
        AnimatedVisibility(tab == HomeTab.TODAY && subPage == null && dockSnapshot != null,
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 78.dp + bottom),
            enter = if (reduceMotion()) EnterTransition.None else fadeIn(tween(HomeMotion.TAB_IN)),
            exit = if (reduceMotion()) ExitTransition.None else fadeOut(tween(HomeMotion.TAB_OUT))) {
            dockSnapshot?.let {
                TodayQuickActions(it,
                    onLog = { logPage = LogPage.FOOD; selectTab(HomeTab.LOG) },
                    onOpen = actions.open, onSnooze = actions.snooze)
            }
        }
        BottomBar(tab, bottom, Modifier.align(Alignment.BottomCenter)) {
            // tapping another tab goes there; tapping the current one returns to its top
            if (it != tab) { tab = it; subPage = null } else if (subPage != null) subPage = null
        }
    }
}

@Composable
private fun Header(title: String, showBack: Boolean, onBack: () -> Unit) {
    val c = GlucoMateTheme.colors
    val rm = reduceMotion()
    Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(horizontal = Space.lg), verticalAlignment = Alignment.CenterVertically) {
        AnimatedVisibility(showBack, enter = if (rm) EnterTransition.None else fadeIn() + expandHorizontally(),
            exit = if (rm) ExitTransition.None else fadeOut() + shrinkHorizontally()) {
            Row {
                Box(Modifier.size(48.dp).clip(RoundedCornerShape(Radius.pill)).clickable(onClick = onBack)
                    .semantics { role = Role.Button; contentDescription = "Back" }, contentAlignment = Alignment.Center) {
                    Text("‹", fontSize = 28.sp, color = c.textPrimary)
                }
                Spacer(Modifier.width(Space.xs))
            }
        }
        Column {
            Text("GLUCOMATE", fontSize = 9.sp, color = c.textDim, letterSpacing = 2.5.sp, fontWeight = FontWeight.SemiBold)
            AnimatedContent(title, transitionSpec = {
                if (rm) EnterTransition.None togetherWith ExitTransition.None
                else (fadeIn(tween(HomeMotion.TAB_IN)) togetherWith fadeOut(tween(HomeMotion.TAB_OUT))).using(SizeTransform(clip = false))
            }, label = "homeTitle") { t ->
                Text(t, fontSize = 22.sp, fontWeight = FontWeight.SemiBold, color = c.textPrimary, modifier = Modifier.semantics { heading() })
            }
        }
    }
}

@Composable
private fun DosingSettings(vm: GlucoMateViewModel) {
    val settings by vm.settings.collectAsState()
    val latestReading by vm.latestReading.collectAsState()
    val readings by vm.recentReadings.collectAsState()
    val exportPath by vm.exportPath.collectAsState()
    val foodsMessage by vm.foodsMessage.collectAsState()
    ConfigScreen(settings, vm::updateSettings, vm.appPackageName, latestReading?.timestamp, readings.size,
        onExportCSV = vm::exportCSV, exportPath = exportPath, onExportFoods = vm::exportFoodsTo,
        onImportFoods = vm::importFoodsFrom, foodsMessage = foodsMessage)
}

@Composable
private fun BottomBar(tab: HomeTab, systemInset: androidx.compose.ui.unit.Dp, modifier: Modifier, onSelect: (HomeTab) -> Unit) {
    val c = GlucoMateTheme.colors; val rm = reduceMotion(); val haptics = rememberHaptics()
    Column(modifier.fillMaxWidth().background(c.background).padding(horizontal = Space.md).padding(top = 6.dp, bottom = systemInset + 6.dp)) {
        Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(Radius.lg + 2.dp)).background(c.card)
            .border(1.dp, c.border, RoundedCornerShape(Radius.lg + 2.dp)).padding(4.dp)) {
            BoxWithConstraints(Modifier.fillMaxWidth().height(58.dp)) {
                val cell = maxWidth / HomeTab.entries.size
                val target = cell * tab.ordinal
                val x by animateDpAsState(target, spring(dampingRatio = 0.82f, stiffness = Spring.StiffnessMediumLow), label = "homeTab")
                Box(Modifier.offset(x = if (rm) target else x).width(cell).fillMaxHeight().clip(RoundedCornerShape(Radius.md)).background(c.elevated))
                Row(Modifier.fillMaxSize()) {
                    HomeTab.entries.forEach { t ->
                        val active = t == tab
                        Column(Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(Radius.md))
                            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                                if (!active) haptics.tick(); onSelect(t)
                            }
                            .semantics { role = Role.Tab; selected = active; contentDescription = t.label },
                            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                            val ink = animatedColour(if (active) c.textPrimary else c.textDim, 220)
                            Icon(t.icon, contentDescription = null, tint = ink, modifier = Modifier.size(22.dp).popWhen(active))
                            Spacer(Modifier.height(2.dp))
                            Text(t.label, fontSize = Type.captionSm, fontWeight = FontWeight.SemiBold, color = ink)
                        }
                    }
                }
            }
        }
    }
}

/** A screen opened in place over a tab, with a back arrow: More's dose calculator, or one of the Sensor tab's pages. */
private enum class SubPage(val title: String, val settings: SettingsPage? = null) {
    DOSING("Dose calculator"),
    CONNECTION(SensorPage.CONNECTION.title),
    FIX(SensorPage.FIX.title),
    EVENT_LOG(SensorPage.EVENT_LOG.title),
    MISSED(SettingsPage.MISSED.title, SettingsPage.MISSED),
    BEHAVIOUR(SettingsPage.BEHAVIOUR.title, SettingsPage.BEHAVIOUR),
    FORECAST(SettingsPage.FORECAST.title, SettingsPage.FORECAST),
    PERSISTENT_HIGH(SettingsPage.PERSISTENT_HIGH.title, SettingsPage.PERSISTENT_HIGH),
    FAST_AND_NOISY(SettingsPage.FAST_AND_NOISY.title, SettingsPage.FAST_AND_NOISY),
    CALIBRATION(SettingsPage.CALIBRATION.title, SettingsPage.CALIBRATION),
    SHARING(SettingsPage.SHARING.title, SettingsPage.SHARING);

    companion object {
        fun of(page: SensorPage): SubPage = when (page) {
            SensorPage.CONNECTION -> CONNECTION
            SensorPage.FIX -> FIX
            SensorPage.EVENT_LOG -> EVENT_LOG
        }

        fun of(page: SettingsPage): SubPage = entries.first { it.settings == page }
    }
}

/** What the content area shows: a tab, or a screen opened over it. */
private data class Page(val tab: HomeTab, val sub: SubPage?)

private fun pageTransition(rm: Boolean, from: Page, to: Page): ContentTransform {
    if (from == to) return slideThrough(rm, 0)
    val fromSub = from.sub; val toSub = to.sub
    val dir = when {
        to.tab.ordinal > from.tab.ordinal -> 1
        to.tab.ordinal < from.tab.ordinal -> -1
        toSub == null -> -1                       // back to the tab
        fromSub == null -> 1                      // into a screen
        else -> if (toSub.ordinal > fromSub.ordinal) 1 else -1
    }
    return slideThrough(rm, dir)
}

/** Space the Today tab leaves at the bottom for its quick actions (buttons plus the fade above them). */
private val QUICK_ACTIONS_HEIGHT = 76.dp

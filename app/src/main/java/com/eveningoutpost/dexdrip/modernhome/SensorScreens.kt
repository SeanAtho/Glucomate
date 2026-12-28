package com.eveningoutpost.dexdrip.modernhome

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eveningoutpost.dexdrip.MegaStatus
import com.eveningoutpost.dexdrip.R
import com.eveningoutpost.dexdrip.cgm.dex.TxIdHelper
import com.eveningoutpost.dexdrip.glucomate.ui.components.Mono
import com.eveningoutpost.dexdrip.glucomate.ui.theme.GlucoMateTheme
import com.eveningoutpost.dexdrip.glucomate.ui.theme.Radius
import com.eveningoutpost.dexdrip.glucomate.ui.theme.Space
import com.eveningoutpost.dexdrip.glucomate.ui.theme.Type
import com.eveningoutpost.dexdrip.models.JoH
import com.eveningoutpost.dexdrip.models.UserError
import com.eveningoutpost.dexdrip.modernhome.alerts.CardNote
import com.eveningoutpost.dexdrip.modernhome.alerts.ChoiceDialog
import com.eveningoutpost.dexdrip.modernhome.alerts.ConfirmDialog
import com.eveningoutpost.dexdrip.modernhome.alerts.PillButton
import com.eveningoutpost.dexdrip.modernhome.alerts.WideButton
import com.eveningoutpost.dexdrip.services.Ob1G5CollectionService
import com.eveningoutpost.dexdrip.utilitymodels.CollectionServiceStarter
import com.eveningoutpost.dexdrip.utilitymodels.Pref
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.DateFormat
import java.util.Date

/** Fork: the Sensor tab's own sub-screens, opened in place (no hand-off to xDrip's screens). */
enum class SensorPage(val title: String) {
    CONNECTION("Connection details"),
    FIX("Fix connection"),
    EVENT_LOG("Event log"),
}

/** Pure text and filtering for the sensor screens, kept apart so it's unit-tested. */
object SensorText {
    /** "mm:ss" for the quiet-time countdown. */
    fun countdown(ms: Long): String {
        val s = (ms.coerceAtLeast(0) + 999) / 1000
        return "%d:%02d".format(s / 60, s % 60)
    }

    enum class LogFilter(val label: String) { SENSOR("Sensor"), PROBLEMS("Problems"), ALL("Everything") }

    private val SENSOR_TAGS = Regex("(?i)(ob1|g5|g6|g7|dex|collect|bluetooth|ble|missed|sensorfix|sensor|calibrat|transmitter|li3|libre|nfc|keks|bond|pair)")

    /** Which log entries a filter keeps. Severity 1–3 are xDrip's warnings and errors; 5–6 are events. */
    fun keep(filter: LogFilter, tag: String?, severity: Int): Boolean = when (filter) {
        LogFilter.ALL -> true
        LogFilter.PROBLEMS -> severity in 1..3
        LogFilter.SENSOR -> SENSOR_TAGS.containsMatchIn(tag.orEmpty())
    }

    fun level(severity: Int): HomeFormat.Level = when (severity) {
        3 -> HomeFormat.Level.CRITICAL
        2 -> HomeFormat.Level.BAD
        1 -> HomeFormat.Level.NOTICE
        6 -> HomeFormat.Level.GOOD
        else -> HomeFormat.Level.NORMAL
    }
}

// ---------------------------------------------------------------- Connection details

/** Everything the phone and the collector know about the link, with the two fixes that help most. */
@Composable
fun ConnectionDetailsScreen(snapshot: HomeSnapshot?, onFix: () -> Unit, onOpen: (Intent) -> Unit) {
    val c = GlucoMateTheme.colors; val context = LocalContext.current
    if (snapshot == null) return
    val setup = snapshot.sensorSetup
    Column(verticalArrangement = Arrangement.spacedBy(Space.md)) {
        HomeCard("Phone") {
            when (snapshot.link.bluetoothOn) {
                false -> NavRow("Bluetooth is off", detail = "Tap to turn it on", accent = c.urgentLow) {
                    onOpen(Intent(Settings.ACTION_BLUETOOTH_SETTINGS))
                }
                true -> StatusRow("Bluetooth", "On", HomeFormat.Level.GOOD)
                null -> {}
            }
            StatusRow("Location for Bluetooth", if (snapshot.setup.bluetoothPermission) "Allowed" else "Not allowed",
                if (snapshot.setup.bluetoothPermission) HomeFormat.Level.GOOD else HomeFormat.Level.BAD)
            StatusRow("Runs in the background", if (snapshot.setup.backgroundAllowed) "Yes" else "Battery saving may stop it",
                if (snapshot.setup.backgroundAllowed) HomeFormat.Level.GOOD else HomeFormat.Level.NOTICE)
        }

        HomeCard("Sensor") {
            StatusRow("Data source", snapshot.collector.ifBlank { "Not set up" }, HomeFormat.Level.NORMAL)
            if (setup.pairingCode.isNotBlank() && setup.isDexcom) StatusRow("Pairing code", setup.pairingCode, HomeFormat.Level.NORMAL)
            val age = snapshot.glucose?.let { snapshot.loadedAt - it.timestamp }
            StatusRow("Last reading", age?.let { HomeFormat.ago(it) } ?: "None yet",
                when (HomeFormat.freshness(age)) {
                    HomeFormat.Freshness.FRESH -> HomeFormat.Level.GOOD
                    HomeFormat.Freshness.LATE -> HomeFormat.Level.NOTICE
                    else -> HomeFormat.Level.BAD
                })
            setup.details.forEach { StatusRow(it.label, it.value, it.level) }
            if (setup.details.isEmpty()) {
                CardNote(if (setup.fix.active) "Collection is paused while Fix connection runs."
                         else "This data source doesn't report connection details.")
            }
        }

        if (setup.isDexcom || setup.method.isNotBlank()) {
            WideButton("Restart collector", c.sync, c.syncDim) {
                Thread { try { CollectionServiceStarter.restartCollectionService(context) } catch (_: Exception) {} }.start()
                Toast.makeText(context, "Restarting the collector", Toast.LENGTH_SHORT).show()
            }
        }
        if (setup.isDexcom) {
            WideButton(if (setup.fix.active) "Fix connection: in progress" else "Fix connection", c.high, c.highDim) { onFix() }
            Text("Restart first. If the sensor still won't connect, Fix connection re-pairs it from scratch.",
                fontSize = Type.caption, color = c.textSecondary, modifier = Modifier.padding(horizontal = Space.xs))
        }
        NavRow("Classic status page", "xDrip's original System Status, for other sensors and troubleshooting") {
            onOpen(HomeIntents.screen(context, MegaStatus::class.java))
        }
    }
}

// ---------------------------------------------------------------- Fix connection

@Composable
fun FixConnectionScreen(snapshot: HomeSnapshot?, onChanged: () -> Unit, onClose: () -> Unit) {
    val c = GlucoMateTheme.colors; val context = LocalContext.current
    val scope = rememberCoroutineScope()
    if (snapshot == null) return
    val fix = snapshot.sensorSetup.fix
    var now by remember { mutableLongStateOf(JoH.tsl()) }
    LaunchedEffect(Unit) { while (true) { now = JoH.tsl(); delay(1000) } }
    val phase = FixPlan.phase(fix.step, fix.startedAt, fix.restoredAt, snapshot.glucose?.timestamp ?: 0L, now)
    var confirm by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    fun act(block: (Context) -> Unit) {
        busy = true
        scope.launch {
            withContext(Dispatchers.IO) { try { block(context.applicationContext) } catch (_: Exception) {} }
            busy = false
            onChanged() // show the new step now, not at the next 15-second refresh
        }
    }
    // The quiet time is up while the screen is open: carry on without waiting for the alarm
    LaunchedEffect(phase is FixPlan.Phase.Ready) { if (phase is FixPlan.Phase.Ready) act { SensorFix.restore(it) } }

    Column(verticalArrangement = Arrangement.spacedBy(Space.md)) {
        when (phase) {
            FixPlan.Phase.Idle -> {
                HomeCard("What this does") {
                    Steps(listOf(
                        "Pauses readings for 15 minutes, so the sensor stops being contacted and resets itself.",
                        "Removes the phone's old Dexcom pairings and the stored keys for your sensor.",
                        "Switches readings back on. When Android asks to pair, tap Pair.",
                    ), current = -1)
                    CardNote("Takes about 20 minutes. Readings and alerts pause meanwhile, so check with a fingerstick if you need to. " +
                        "It carries on by itself even if you close GlucoMate.")
                }
                WideButton(if (busy) "Starting…" else "Start", c.high, c.highDim) { if (!busy) confirm = true }
            }
            is FixPlan.Phase.Quiet -> {
                HomeCard("Step 1 of 3: letting the sensor reset") {
                    Column(Modifier.fillMaxWidth().padding(vertical = Space.md), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(SensorText.countdown(phase.remainingMs), fontSize = 48.sp, fontFamily = Mono, fontWeight = FontWeight.SemiBold,
                            color = c.textPrimary, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                        Text("Readings come back on at ${JoH.hourMinuteString(phase.endsAt)}", fontSize = Type.body, color = c.textSecondary)
                    }
                    Steps(STEP_LABELS, current = 0)
                    CardNote("Readings are paused. You can leave this screen or close GlucoMate; it carries on by itself.")
                }
                WideButton("Cancel and switch readings back on", c.textSecondary, c.elevated) { act { SensorFix.cancel(it) } }
            }
            FixPlan.Phase.Ready -> HomeCard("Step 2 of 3") {
                Steps(STEP_LABELS, current = 1)
                CardNote("Removing old pairings and switching readings back on…")
            }
            is FixPlan.Phase.Pairing -> {
                HomeCard("Step 3 of 3: pairing") {
                    Steps(STEP_LABELS, current = 2)
                    CardNote("Keep your phone next to the sensor. When Android shows a Bluetooth pairing request, tap Pair. " +
                        "The first reading can take up to 10 minutes.", c.high)
                    StatusRow("Waiting", HomeFormat.duration(phase.elapsedMs).ifBlank { "just started" }, HomeFormat.Level.NORMAL)
                    snapshot.sensorSetup.details.take(4).forEach { StatusRow(it.label, it.value, it.level) }
                }
                if (phase.elapsedMs > 6 * 60_000L) {
                    CardNote("No pairing request yet? Restart the phone: it often brings the request up.")
                }
                WideButton("Stop waiting", c.textSecondary, c.elevated) { act { SensorFix.clear(it) } }
            }
            FixPlan.Phase.Done -> {
                HomeCard("Readings are back", c.inRange) {
                    CardNote("Your sensor is connected again.", c.inRange)
                }
                WideButton("Done", c.inRange, c.inRangeDim) { act { SensorFix.clear(it) }; onClose() }
            }
            FixPlan.Phase.Stalled -> {
                HomeCard("Still no readings", c.high) {
                    CardNote("It's been 30 minutes without a reading. Restart the phone and try once more. If that fails too, " +
                        "the sensor itself may be faulty: test it with the Dexcom app, and contact Dexcom if that can't connect either.")
                }
                WideButton("Try again", c.high, c.highDim) { act { SensorFix.clear(it); SensorFix.begin(it) } }
                WideButton("Stop", c.textSecondary, c.elevated) { act { SensorFix.clear(it) }; onClose() }
            }
        }
    }

    if (confirm) ConfirmDialog("Pause readings for 15 minutes?",
        "GlucoMate stops contacting the sensor for 15 minutes, then re-pairs it. No readings or glucose alerts until it reconnects.",
        confirmLabel = "Pause and fix", confirmColor = c.high,
        onConfirm = { confirm = false; act { SensorFix.begin(it) } }, onDismiss = { confirm = false })
}

private val STEP_LABELS = listOf("Let the sensor reset (15 minutes)", "Remove old pairings and switch readings on", "Tap Pair when asked")

@Composable
private fun Steps(steps: List<String>, current: Int) {
    val c = GlucoMateTheme.colors
    Column(Modifier.padding(horizontal = Space.lg, vertical = Space.xs), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
        steps.forEachIndexed { i, step ->
            val done = current > i; val now = current == i
            Row(verticalAlignment = Alignment.Top) {
                Box(Modifier.width(24.dp).height(24.dp).clip(RoundedCornerShape(Radius.pill))
                    .background(when { done -> c.inRangeDim; now -> c.highDim; else -> c.elevated }), contentAlignment = Alignment.Center) {
                    Text(if (done) "✓" else "${i + 1}", fontSize = Type.caption, fontWeight = FontWeight.SemiBold,
                        color = when { done -> c.inRange; now -> c.high; else -> c.textSecondary })
                }
                Spacer(Modifier.width(Space.md))
                Text(step, fontSize = Type.body, color = if (now) c.textPrimary else c.textSecondary,
                    fontWeight = if (now) FontWeight.SemiBold else FontWeight.Normal, modifier = Modifier.padding(top = 2.dp))
            }
        }
    }
}

// ---------------------------------------------------------------- Event log

private data class LogLine(val id: Long, val time: Long, val tag: String, val text: String, val severity: Int)

/** What GlucoMate has been doing, newest first. Reads xDrip's own log store; nothing is changed. */
@Composable
fun EventLogScreen(bottomPadding: androidx.compose.ui.unit.Dp) {
    val c = GlucoMateTheme.colors; val context = LocalContext.current
    var filter by rememberSaveable { mutableStateOf(SensorText.LogFilter.SENSOR) }
    var lines by remember { mutableStateOf<List<LogLine>?>(null) }
    var reload by remember { mutableIntStateOf(0) }
    LaunchedEffect(filter, reload) {
        lines = withContext(Dispatchers.IO) {
            try {
                UserError.newerThanID(0, 1500).orEmpty()
                    .filter { SensorText.keep(filter, it.shortError, it.severity) }
                    .take(400)
                    .map { LogLine(it.id ?: 0L, it.timestamp, it.shortError.orEmpty(), it.message.orEmpty(), it.severity) }
            } catch (e: Exception) { emptyList() }
        }
    }
    val day = remember { DateFormat.getDateInstance(DateFormat.MEDIUM) }
    val time = remember { DateFormat.getTimeInstance(DateFormat.MEDIUM) }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = Space.lg, end = Space.lg, bottom = bottomPadding),
        verticalArrangement = Arrangement.spacedBy(Space.xs)) {
        item {
            Row(Modifier.fillMaxWidth().padding(bottom = Space.sm), verticalAlignment = Alignment.CenterVertically) {
                ChipRow(SensorText.LogFilter.entries, filter, { it.label }) { filter = it }
                Spacer(Modifier.weight(1f))
                PillButton("Refresh", c.sync) { reload++ }
                Spacer(Modifier.width(Space.xs))
                PillButton("Share", c.sync) { lines?.let { share(context, it, day, time) } }
            }
        }
        val list = lines
        when {
            list == null -> item { Text("Loading…", color = c.textSecondary, fontSize = Type.body) }
            list.isEmpty() -> item { Text("Nothing logged here yet.", color = c.textSecondary, fontSize = Type.body) }
            else -> {
                var lastDay = ""
                list.forEach { line ->
                    val d = day.format(Date(line.time))
                    if (d != lastDay) {
                        lastDay = d
                        item(key = "d$d${line.id}") {
                            Text(d.uppercase(), fontSize = Type.eyebrow, fontWeight = FontWeight.SemiBold, color = c.textDim,
                                letterSpacing = 1.5.sp, modifier = Modifier.padding(top = Space.md, bottom = Space.xs))
                        }
                    }
                    item(key = line.id) { LogRow(line, time.format(Date(line.time))) }
                }
            }
        }
    }
}

@Composable
private fun LogRow(line: LogLine, time: String) {
    val c = GlucoMateTheme.colors
    val level = SensorText.level(line.severity)
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(Radius.md)).background(c.card)
        .padding(horizontal = Space.md, vertical = Space.sm)
        .semantics(mergeDescendants = true) { contentDescription = "$time, ${line.tag}, ${line.text}" }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            StatusDot(levelColor(level, c)); Spacer(Modifier.width(Space.sm))
            Text(time, fontSize = Type.caption, fontFamily = Mono, color = c.textSecondary)
            Spacer(Modifier.width(Space.sm))
            Text(line.tag, fontSize = Type.caption, fontWeight = FontWeight.SemiBold, color = c.textDim, maxLines = 1)
        }
        Text(line.text, fontSize = Type.bodySm, color = if (level >= HomeFormat.Level.BAD) levelColor(level, c) else c.textPrimary,
            modifier = Modifier.padding(top = 2.dp))
    }
}

private fun share(context: Context, lines: List<LogLine>, day: DateFormat, time: DateFormat) {
    val text = lines.joinToString("\n") { "${day.format(Date(it.time))} ${time.format(Date(it.time))}  ${it.tag}  ${it.text}" }
        .take(200_000)
    try {
        context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain")
            .putExtra(Intent.EXTRA_SUBJECT, "GlucoMate event log").putExtra(Intent.EXTRA_TEXT, text), "Share the event log"))
    } catch (e: Exception) {
        Toast.makeText(context, "Nothing to share it with", Toast.LENGTH_SHORT).show()
    }
}

// ---------------------------------------------------------------- Sensor settings

/** xDrip's data sources, as its own settings list them. */
fun dataSources(context: Context): List<Pair<String, String>> = try {
    val names = context.resources.getStringArray(R.array.DexCollectionMethods)
    val values = context.resources.getStringArray(R.array.DexCollectionMethodValues)
    names.indices.filter { it < values.size }.map { names[it] to values[it] }
} catch (e: Exception) { emptyList() }

/**
 * Switches the data source exactly as xDrip's settings screen does when its list changes: the
 * follower clean-up, then a collector restart.
 */
fun applyDataSource(value: String) {
    Pref.setString("dex_collection_method", value)
    if (value == "Follower") {
        Pref.setInt("bridge_battery", 0)
        Pref.setInt("parakeet_battery", 0)
        if (Pref.getBooleanDefaultFalse("plus_follow_master")) Pref.setBoolean("plus_follow_master", false)
        try { com.eveningoutpost.dexdrip.GcmActivity.requestBGsync() } catch (_: Exception) {}
    }
    CollectionServiceStarter.restartCollectionServiceBackground()
}

/** The data source list as a GlucoMate dialog. */
@Composable
fun DataSourceDialog(current: String, onDone: () -> Unit) {
    val context = LocalContext.current
    val sources = remember { dataSources(context) }
    if (sources.isEmpty()) { LaunchedEffect(Unit) { onDone() }; return }
    ChoiceDialog("Data source", sources.map { it.first }, sources.indexOfFirst { it.second == current }.coerceAtLeast(0),
        confirmLabel = "Use this",
        onPick = { i ->
            val value = sources[i].second
            if (value != current) Thread { applyDataSource(value) }.start()
            onDone()
        }, onDismiss = onDone)
}

/** Enter the sensor's pairing code. Checked and saved by xDrip's own transmitter-ID rules. */
@Composable
fun PairingCodeDialog(current: String, onDone: () -> Unit) {
    val c = GlucoMateTheme.colors; val context = LocalContext.current
    var text by remember { mutableStateOf(current) }
    AlertDialog(
        onDismissRequest = onDone,
        containerColor = c.card, titleContentColor = c.textPrimary, textContentColor = c.textSecondary,
        title = { Text("Pairing code", fontSize = 18.sp, fontWeight = FontWeight.SemiBold) },
        text = {
            Column {
                Text("G7, ONE+ and Stelo: the 4-digit code on the applicator. G6: the 6-character transmitter serial.",
                    fontSize = Type.body)
                Spacer(Modifier.height(Space.md))
                TextField(text, { text = it.trim().uppercase().take(8) }, singleLine = true,
                    textStyle = androidx.compose.ui.text.TextStyle(fontSize = 22.sp, fontFamily = Mono, textAlign = TextAlign.Center),
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
                    shape = RoundedCornerShape(Radius.sm),
                    colors = TextFieldDefaults.colors(focusedContainerColor = c.elevated, unfocusedContainerColor = c.elevated,
                        focusedTextColor = c.textPrimary, unfocusedTextColor = c.textPrimary, cursorColor = c.inRange,
                        focusedIndicatorColor = c.inRange, unfocusedIndicatorColor = Color.Transparent),
                    modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val activity = context as? Activity
                if (activity != null && text.isNotBlank() && text != current) {
                    TxIdHelper.handleTransmitterEntry(text, activity) { accepted ->
                        Pref.setString("dex_txid", accepted)
                        Thread {
                            try { Ob1G5CollectionService.clearDataWhenTransmitterIdEntered(accepted) } catch (_: Exception) {}
                            CollectionServiceStarter.restartCollectionServiceBackground()
                        }.start()
                    }
                }
                onDone()
            }) { Text("Save", color = c.inRange, fontWeight = FontWeight.SemiBold) }
        },
        dismissButton = { TextButton(onClick = onDone) { Text("Cancel", color = c.textSecondary) } },
    )
}

package com.eveningoutpost.dexdrip.modernhome

import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eveningoutpost.dexdrip.glucomate.ui.components.Mono
import com.eveningoutpost.dexdrip.glucomate.ui.theme.GlucoMateTheme
import com.eveningoutpost.dexdrip.glucomate.ui.theme.Radius
import com.eveningoutpost.dexdrip.glucomate.ui.theme.Space
import com.eveningoutpost.dexdrip.glucomate.ui.theme.Type
import com.eveningoutpost.dexdrip.models.JoH
import com.eveningoutpost.dexdrip.modernhome.alerts.CardNote
import com.eveningoutpost.dexdrip.modernhome.alerts.SwitchRow
import com.eveningoutpost.dexdrip.modernhome.alerts.ValueRow
import com.eveningoutpost.dexdrip.modernhome.alerts.WideButton
import com.eveningoutpost.dexdrip.utilitymodels.Pref
import com.eveningoutpost.dexdrip.utils.Preferences
import java.text.DateFormat
import java.util.Date

/** Fork: opening xDrip's own screens from the new home screen. */
object HomeIntents {
    /** xDrip settings, opened at the sub-screen with this key (null for the top level). */
    fun settings(context: Context, screenKey: String? = null): Intent =
        Intent(context, Preferences::class.java).apply { if (screenKey != null) action = screenKey }

    /** xDrip settings, opened straight at its search page. */
    fun settingsSearch(context: Context): Intent = settings(context, Preferences.ACTION_OPEN_SEARCH)

    fun screen(context: Context, cls: Class<*>): Intent = Intent(context, cls)
}

/**
 * Fork: Sensor, the one home for everything about the sensor: whether readings are arriving and
 * what to do if not, its life, its actions (from xDrip's own menu, so they appear under the same
 * conditions), and its settings as GlucoMate controls. Connection details, Fix connection and
 * the event log open in place; xDrip's own screens are left only behind "Advanced".
 */
@Composable
fun SensorTab(snapshot: HomeSnapshot?, onOpen: (Intent) -> Unit, onPage: (SensorPage) -> Unit, onChanged: () -> Unit) {
    val c = GlucoMateTheme.colors; val context = LocalContext.current
    if (snapshot == null) return
    val now = snapshot.loadedAt
    val age = snapshot.glucose?.let { now - it.timestamp }
    val fresh = HomeFormat.freshness(age)
    val setup = snapshot.sensorSetup
    var dialog by remember { mutableStateOf<String?>(null) }
    var advanced by rememberSaveable { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(Space.md)) {
        if (setup.fix.active) FixInProgressCard(snapshot) { onPage(SensorPage.FIX) }

        HomeCard("Status", titleColor = if (fresh == HomeFormat.Freshness.STALE) c.low else null) {
            val headline = when (fresh) {
                HomeFormat.Freshness.FRESH -> "Receiving readings"
                HomeFormat.Freshness.LATE -> "Reading is late"
                HomeFormat.Freshness.STALE -> "No readings for ${HomeFormat.ago(age ?: 0L).removeSuffix(" ago")}"
                HomeFormat.Freshness.NONE -> if (snapshot.collector.isBlank()) "No sensor set up" else "No readings yet"
            }
            Column(Modifier.padding(horizontal = Space.lg, vertical = Space.xs)) {
                Text(headline, fontSize = 22.sp, fontWeight = FontWeight.SemiBold, color = freshnessColor(fresh, c))
                Text(listOfNotNull(snapshot.collector.ifBlank { null },
                    setup.pairingCode.takeIf { setup.isDexcom && it.isNotBlank() }?.let { "code $it" },
                    age?.let { "last reading " + HomeFormat.ago(it) }).joinToString(" · "),
                    fontSize = Type.caption, color = c.textSecondary)
            }
            if (snapshot.link.bluetoothOn == false) {
                NavRow("Bluetooth is off", detail = "Your sensor can't send readings. Tap to turn it on.",
                    accent = c.urgentLow) { onOpen(Intent(Settings.ACTION_BLUETOOTH_SETTINGS)) }
            }
            snapshot.link.collector.forEach { StatusRow(it.label, it.value, it.level) }
            NavRow("Connection details", "Everything the phone and sensor report, and Restart collector") { onPage(SensorPage.CONNECTION) }
        }

        // No readings from a Dexcom sensor: offer the fix right here, not three screens away
        if (setup.isDexcom && !setup.fix.active && (fresh == HomeFormat.Freshness.STALE) && snapshot.link.bluetoothOn != false) {
            HomeCard("Not connecting?", c.high) {
                CardNote("If restarting the collector doesn't help, Fix connection re-pairs the sensor from scratch. " +
                    "It pauses readings for 15 minutes so the sensor can reset, then pairs again.")
                Box(Modifier.padding(horizontal = Space.lg, vertical = Space.xs)) {
                    WideButton("Fix connection", c.high, c.highDim) { onPage(SensorPage.FIX) }
                }
            }
        }

        snapshot.link.nightscout?.let { NightscoutCard(it, now, onOpen) }

        HomeCard("Sensor life") {
            val life = snapshot.sensor
            Column(Modifier.padding(horizontal = Space.lg, vertical = Space.sm)) {
                when {
                    life.known -> {
                        val elapsed = now - life.startedAt
                        val used = HomeFormat.lifeUsed(elapsed, life.remainingMs)
                        val ending = life.remainingMs < 12 * 3_600_000L
                        Text("${HomeFormat.duration(life.remainingMs)} left", fontSize = 26.sp, fontWeight = FontWeight.SemiBold,
                            color = if (ending) c.high else c.textPrimary)
                        Text("Started ${HomeFormat.ago(elapsed)} · ends ${DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(now + life.remainingMs))}",
                            fontSize = Type.caption, color = c.textSecondary)
                        Spacer(Modifier.height(Space.sm))
                        Box(Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(Radius.pill)).background(c.elevated)
                            .semantics { contentDescription = "${(used * 100).toInt()} percent of sensor life used" }) {
                            Box(Modifier.fillMaxWidth(used).fillMaxHeight().clip(RoundedCornerShape(Radius.pill)).background(if (ending) c.high else c.sync))
                        }
                    }
                    life.startedAt > 0 -> {
                        Text("Started ${HomeFormat.ago(now - life.startedAt)}", fontSize = 20.sp, fontWeight = FontWeight.SemiBold, color = c.textPrimary)
                        Text("This data source doesn't tell GlucoMate the sensor's lifetime, so this is when GlucoMate's session began.",
                            fontSize = Type.caption, color = c.textSecondary)
                    }
                    else -> Text("No sensor session", fontSize = 20.sp, fontWeight = FontWeight.SemiBold, color = c.textPrimary)
                }
            }
        }

        // System Status is replaced by Connection details, so it isn't listed again here
        val actions = snapshot.sensorActions.filter { it.targetClass != "MegaStatus" }
        if (actions.isNotEmpty()) {
            HomeCard("Sensor") {
                actions.forEach { action -> NavRow(action.label, enabled = action.enabled) { action.intent?.let(onOpen) } }
            }
        }

        HomeCard("Sensor settings") {
            ValueRow("Data source", snapshot.collector.ifBlank { "Not set up" }) { dialog = "source" }
            if (setup.isDexcom) {
                ValueRow("Pairing code", setup.pairingCode.ifBlank { "Not set" },
                    detail = "The 4-digit code on the applicator (G6: transmitter serial)") { dialog = "code" }
                NavRow("G7 setup code", "Import xDrip's one-time G7 code, if the status says Missing QR code") {
                    onOpen(HomeIntents.settings(context, "auto_config_top"))
                }
                SwitchRow("Re-pair when pairing fails",
                    detail = "Lets GlucoMate remove a broken pairing and pair again by itself. Turn on if you lose connection completely.",
                    checked = setup.allowRepair) { on ->
                    Pref.setBoolean("ob1_g5_allow_resetbond", on); onChanged()
                }
            }
            NavRow("Event log", "What GlucoMate and the sensor have been doing") { onPage(SensorPage.EVENT_LOG) }
            NavRow("Advanced sensor settings", if (advanced) "Hide" else "Every Dexcom, calibration and Bluetooth option") { advanced = !advanced }
            if (advanced) {
                if (setup.isDexcom) NavRow("All Dexcom options", "xDrip's full list") { onOpen(HomeIntents.settings(context, "xdrip_plus_g5_extra_settings")) }
                NavRow("Calibration options") { onOpen(HomeIntents.settings(context, "xdrip_plus_calibration_settings")) }
                NavRow("Bluetooth options") { onOpen(HomeIntents.settings(context, "xdrip_bluetooth_adv_settings")) }
            }
        }
    }

    when (dialog) {
        "source" -> DataSourceDialog(setup.method) { dialog = null; onChanged() }
        "code" -> PairingCodeDialog(setup.pairingCode) { dialog = null; onChanged() }
    }
}

/** A fix is running: its step in a line, tap for the full screen. */
@Composable
internal fun FixInProgressCard(snapshot: HomeSnapshot, onOpen: () -> Unit) {
    val c = GlucoMateTheme.colors
    val fix = snapshot.sensorSetup.fix
    val line = when (val p = FixPlan.phase(fix.step, fix.startedAt, fix.restoredAt, snapshot.glucose?.timestamp ?: 0L, snapshot.loadedAt)) {
        is FixPlan.Phase.Quiet -> "Readings paused while the sensor resets, back on at ${JoH.hourMinuteString(p.endsAt)}"
        FixPlan.Phase.Ready -> "Switching readings back on"
        is FixPlan.Phase.Pairing -> "Tap Pair when your phone asks"
        FixPlan.Phase.Done -> "Readings are back"
        FixPlan.Phase.Stalled -> "Still no readings: open for next steps"
        FixPlan.Phase.Idle -> "Fixing the connection"
    }
    HomeCard("Fixing the connection", c.high) {
        NavRow(line, accent = c.high, onClick = onOpen)
    }
}

/** Whether readings are reaching Nightscout. Shown only when Nightscout upload is on. */
@Composable
private fun NightscoutCard(ns: UploadStatus, now: Long, onOpen: (Intent) -> Unit) {
    val c = GlucoMateTheme.colors; val context = LocalContext.current
    val sinceSuccess = if (ns.lastSuccess > 0) now - ns.lastSuccess else null
    val errorSinceSuccess = ns.lastErrorAt > ns.lastSuccess && !ns.lastError.isNullOrBlank()
    val level = HomeFormat.uploadLevel(ns.pending, sinceSuccess, errorSinceSuccess)
    HomeCard("Nightscout", titleColor = if (level >= HomeFormat.Level.BAD) levelColor(level, c) else null) {
        StatusRow("Last upload", sinceSuccess?.let { HomeFormat.ago(it) } ?: "None since GlucoMate started",
            if (sinceSuccess == null && ns.pending > 0) level else HomeFormat.Level.NORMAL)
        StatusRow("Waiting to send", if (ns.pending == 0) "Nothing" else "${ns.pending} item" + (if (ns.pending == 1) "" else "s"), level)
        if (errorSinceSuccess) {
            StatusRow("Last error", "${ns.lastError}\n${HomeFormat.ago(now - ns.lastErrorAt)}", HomeFormat.Level.BAD)
        }
        NavRow("Nightscout settings") { onOpen(HomeIntents.settings(context, "cloud_storage_api")) }
    }
}

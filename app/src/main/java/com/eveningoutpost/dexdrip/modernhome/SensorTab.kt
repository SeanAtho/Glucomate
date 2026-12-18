package com.eveningoutpost.dexdrip.modernhome

import com.eveningoutpost.dexdrip.MegaStatus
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
 * Fork: Sensor. Where readings come from and whether they're arriving, the sensor's life, and
 * xDrip's sensor actions. The actions come from xDrip's own navigation menu, so they appear
 * under the same conditions (for example, a G7 never offers Stop sensor, and calibration only
 * when xDrip would allow it). Each action opens xDrip's existing screen, with its own checks.
 */
@Composable
fun SensorTab(snapshot: HomeSnapshot?, onOpen: (Intent) -> Unit) {
    val c = GlucoMateTheme.colors; val context = LocalContext.current
    if (snapshot == null) return
    val now = snapshot.loadedAt
    val age = snapshot.glucose?.let { now - it.timestamp }
    val fresh = HomeFormat.freshness(age)

    Column(verticalArrangement = Arrangement.spacedBy(Space.md)) {
        HomeCard("Data source") {
            val status = when (fresh) {
                HomeFormat.Freshness.FRESH -> "Receiving readings"
                HomeFormat.Freshness.LATE -> "Reading is late"
                HomeFormat.Freshness.STALE -> "No recent readings"
                HomeFormat.Freshness.NONE -> "No readings yet"
            }
            NavRow(snapshot.collector.ifBlank { "Not set up" },
                detail = listOfNotNull(status, age?.let { "last " + HomeFormat.ago(it) }).joinToString(" · "),
                // the row is the sensor's status, so it opens xDrip's full system status
                accent = freshnessColor(fresh, c)) { onOpen(HomeIntents.screen(context, MegaStatus::class.java)) }
            if (snapshot.transmitterId.isNotBlank()) {
                Text("Transmitter ${snapshot.transmitterId}", fontSize = Type.caption, fontFamily = Mono, color = c.textSecondary,
                    modifier = Modifier.padding(horizontal = Space.lg, vertical = Space.xs))
            }
        }

        ConnectionCard(snapshot.link, onOpen)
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

        if (snapshot.sensorActions.isNotEmpty()) {
            HomeCard("Actions") {
                snapshot.sensorActions.forEach { action ->
                    NavRow(action.label, enabled = action.enabled) { action.intent?.let(onOpen) }
                }
            }
        }

        HomeCard("Sensor settings") {
            NavRow("Data source and hardware") { onOpen(HomeIntents.settings(context)) }
            if (snapshot.collector.startsWith("G") || snapshot.collector.contains("Dex", ignoreCase = true)) {
                NavRow("Dexcom settings") { onOpen(HomeIntents.settings(context, "xdrip_plus_g5_extra_settings")) }
            }
            NavRow("Calibration settings") { onOpen(HomeIntents.settings(context, "xdrip_plus_calibration_settings")) }
            NavRow("Bluetooth settings") { onOpen(HomeIntents.settings(context, "xdrip_bluetooth_adv_settings")) }
        }
    }
}


/** Is the phone's Bluetooth on, and what xDrip's Dexcom collector says about the link. */
@Composable
private fun ConnectionCard(link: LinkStatus, onOpen: (Intent) -> Unit) {
    if (link.bluetoothOn == null && link.collector.isEmpty()) return
    val c = GlucoMateTheme.colors
    val worst = (link.collector.map { it.level } + listOfNotNull(if (link.bluetoothOn == false) HomeFormat.Level.CRITICAL else null))
        .maxOrNull() ?: HomeFormat.Level.NORMAL
    HomeCard("Connection", titleColor = if (worst >= HomeFormat.Level.BAD) levelColor(worst, c) else null) {
        when (link.bluetoothOn) {
            false -> NavRow("Bluetooth is off", detail = "Your sensor can't send readings. Tap to turn it on.",
                accent = c.urgentLow) { onOpen(Intent(Settings.ACTION_BLUETOOTH_SETTINGS)) }
            true -> StatusRow("Phone Bluetooth", "On", HomeFormat.Level.GOOD)
            null -> {}
        }
        link.collector.forEach { StatusRow(it.label, it.value, it.level) }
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

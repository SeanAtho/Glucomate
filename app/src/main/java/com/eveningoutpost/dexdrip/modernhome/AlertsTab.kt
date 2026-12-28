package com.eveningoutpost.dexdrip.modernhome

import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.eveningoutpost.dexdrip.AlertList
import com.eveningoutpost.dexdrip.SnoozeActivity
import com.eveningoutpost.dexdrip.modernhome.alerts.SnoozeModel
import com.eveningoutpost.dexdrip.eassist.EmergencyAssistActivity
import com.eveningoutpost.dexdrip.glucomate.ui.theme.GlucoMateTheme
import com.eveningoutpost.dexdrip.glucomate.ui.theme.Space
import java.text.DateFormat
import java.util.Date

/**
 * Fork: Alerts. Whether each kind of alert is on or snoozed and until when, and one place to
 * snooze them or change them. Snoozing opens xDrip's own snooze screen, with its own choices.
 */
@Composable
fun AlertsTab(snapshot: HomeSnapshot?, onOpen: (Intent) -> Unit) {
    val c = GlucoMateTheme.colors; val context = LocalContext.current
    if (snapshot == null) return
    val now = snapshot.loadedAt
    val time = DateFormat.getTimeInstance(DateFormat.SHORT)

    Column(verticalArrangement = Arrangement.spacedBy(Space.md)) {
        snapshot.alertSounding?.let { name ->
            HomeCard("Sounding now", c.low) {
                NavRow(name, detail = "Tap to snooze", accent = c.low) { onOpen(HomeIntents.screen(context, SnoozeActivity::class.java)) }
            }
        }

        // One status card: each kind of alert is a plain line, and one button changes them.
        val allOff = snapshot.snooze.allUntil > now
        val lowOff = snapshot.snooze.lowUntil > now
        val highOff = snapshot.snooze.highUntil > now
        fun line(until: Long, coveredByAll: Boolean): Pair<String, HomeFormat.Level> = when {
            coveredByAll -> "Off with all alerts" to HomeFormat.Level.NOTICE
            until > now -> (if (SnoozeModel.isIndefinite(until, now)) "Off until you turn them back on"
                else "Off until ${time.format(Date(until))}") to HomeFormat.Level.NOTICE
            else -> "On" to HomeFormat.Level.GOOD
        }
        HomeCard("Status", if (allOff || lowOff || highOff) c.high else null) {
            line(snapshot.snooze.allUntil, false).let { StatusRow("All alerts", it.first, it.second) }
            line(snapshot.snooze.lowUntil, allOff).let { StatusRow("Low alerts", it.first, it.second) }
            line(snapshot.snooze.highUntil, allOff).let { StatusRow("High alerts", it.first, it.second) }
            NavRow("Snooze or turn off alerts", "Choose which alerts and for how long",
                accent = if (allOff || lowOff || highOff) c.high else null) { onOpen(HomeIntents.screen(context, SnoozeActivity::class.java)) }
        }

        HomeCard("Change alerts") {
            NavRow("Glucose alert levels", "Low, high and urgent thresholds and sounds") { onOpen(HomeIntents.screen(context, AlertList::class.java)) }
            NavRow("Alarm and alert settings") { onOpen(HomeIntents.settings(context, "whole_alerts_screen")) }
            NavRow("Missed reading alert", "When readings stop arriving") { onOpen(HomeIntents.settings(context, "missed_readings_screen")) }
            NavRow("Calibration alerts") { onOpen(HomeIntents.settings(context, "calibration_alerts_screen")) }
            NavRow("Other alerts", "Noisy readings, falling or rising fast") { onOpen(HomeIntents.settings(context, "other_alerts_screen")) }
            NavRow("Emergency messages", "Text contacts when you need help") { onOpen(HomeIntents.screen(context, EmergencyAssistActivity::class.java)) }
        }

        Text("Alerts keep working whether or not this screen is open.", color = c.textDim,
            fontSize = com.eveningoutpost.dexdrip.glucomate.ui.theme.Type.caption, modifier = Modifier.fillMaxWidth())
    }
}

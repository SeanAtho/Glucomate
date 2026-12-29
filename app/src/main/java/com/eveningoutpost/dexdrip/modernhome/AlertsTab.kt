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
import com.eveningoutpost.dexdrip.utilitymodels.Pref
import java.text.DateFormat
import java.util.Date

/**
 * Fork: Alerts. Whether each kind of alert is on or snoozed and until when, and one place to
 * snooze them or change them. Snoozing opens xDrip's own snooze screen, with its own choices.
 */
@Composable
fun AlertsTab(snapshot: HomeSnapshot?, onOpen: (Intent) -> Unit, onPage: (SettingsPage) -> Unit) {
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

        // Fork: every alert setting lives here, as GlucoMate screens; each row says how it's set now
        HomeCard("Alerts") {
            NavRow("Glucose alert levels", "Low, high and urgent thresholds and sounds") { onOpen(HomeIntents.screen(context, AlertList::class.java)) }
            NavRow(SettingsPage.MISSED.title, AlertSummary.missed()) { onPage(SettingsPage.MISSED) }
            NavRow(SettingsPage.FORECAST.title, AlertSummary.forecast()) { onPage(SettingsPage.FORECAST) }
            NavRow(SettingsPage.PERSISTENT_HIGH.title, AlertSummary.persistentHigh()) { onPage(SettingsPage.PERSISTENT_HIGH) }
            NavRow(SettingsPage.FAST_AND_NOISY.title, AlertSummary.fastAndNoisy()) { onPage(SettingsPage.FAST_AND_NOISY) }
            NavRow(SettingsPage.CALIBRATION.title, AlertSummary.calibration()) { onPage(SettingsPage.CALIBRATION) }
        }
        HomeCard("How alerts behave") {
            NavRow(SettingsPage.BEHAVIOUR.title, "Volume, phone calls, snoozing, missing readings") { onPage(SettingsPage.BEHAVIOUR) }
            NavRow("Emergency messages", "Text contacts when you need help") { onOpen(HomeIntents.screen(context, EmergencyAssistActivity::class.java)) }
        }

        Text("Alerts keep working whether or not this screen is open.", color = c.textDim,
            fontSize = com.eveningoutpost.dexdrip.glucomate.ui.theme.Type.caption, modifier = Modifier.fillMaxWidth())
    }
}

/** Fork: how each alert is set, in a few words, from xDrip's preferences (same keys and defaults). */
object AlertSummary {
    fun missed(on: Boolean = Pref.getBoolean("bg_missed_alerts", false), minutes: Int = Pref.getStringToInt("bg_missed_minutes", 30)) =
        if (on) "On: after $minutes min without a reading" else "Off"

    fun forecast(lows: Boolean = Pref.getBoolean("predict_lows", true), alarm: Boolean = Pref.getBoolean("predict_lows_alarm", false),
                 minutes: Int = Pref.getStringToInt("low_predict_alarm_level", 40)) = when {
        lows && alarm -> "Alarm when a low is forecast within $minutes min"
        lows -> "Forecast shown, no alarm"
        else -> "Off"
    }

    fun persistentHigh(on: Boolean = Pref.getBoolean("persistent_high_alert_enabled", false),
                       minutes: Int = Pref.getStringToInt("persistent_high_threshold_mins", 60)) =
        if (on) "On: high for over $minutes min" else "Off"

    fun fastAndNoisy(falling: Boolean = Pref.getBoolean("falling_alert", false), rising: Boolean = Pref.getBoolean("rising_alert", false),
                     noisy: Boolean = Pref.getBoolean("bg_unclear_readings_alerts", false)): String {
        val on = listOfNotNull("falling fast".takeIf { falling }, "rising fast".takeIf { rising }, "noisy readings".takeIf { noisy })
        return if (on.isEmpty()) "Off" else "On: " + on.joinToString(", ")
    }

    fun calibration(on: Boolean = Pref.getBoolean("calibration_notifications", false),
                    hours: Int = Pref.getStringToInt("calibration_reminder_hours", 24)) =
        if (on) "Every $hours h" else "Off"
}

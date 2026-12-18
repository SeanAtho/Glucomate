package com.eveningoutpost.dexdrip.modernhome

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eveningoutpost.dexdrip.AlertList
import com.eveningoutpost.dexdrip.BuildConfig
import com.eveningoutpost.dexdrip.EventLogActivity
import com.eveningoutpost.dexdrip.glucomate.ui.anim.pressClickable
import com.eveningoutpost.dexdrip.glucomate.ui.anim.rememberHaptics
import com.eveningoutpost.dexdrip.glucomate.ui.theme.GlucoMateTheme
import com.eveningoutpost.dexdrip.glucomate.ui.theme.Radius
import com.eveningoutpost.dexdrip.glucomate.ui.theme.Space
import com.eveningoutpost.dexdrip.glucomate.ui.theme.Touch
import com.eveningoutpost.dexdrip.glucomate.ui.theme.Type
import com.eveningoutpost.dexdrip.utilitymodels.GlucoMateUpdates
import com.eveningoutpost.dexdrip.utilitymodels.SendFeedBack
import com.eveningoutpost.dexdrip.utilitymodels.UpdateActivity

/** A settings shortcut: a label, an optional hint, and the xDrip settings screen it opens. */
private data class SettingLink(val label: String, val hint: String?, val screenKey: String?)

private data class SettingGroup(val title: String, val links: List<SettingLink>)

/**
 * Fork: settings grouped by task. Each link opens the existing xDrip settings screen, so every
 * setting keeps its place, behaviour and wiring; this only changes how you get there.
 */
private val groups = listOf(
    SettingGroup("Sensor and data source", listOf(
        SettingLink("Data source and hardware", "Which sensor or app GlucoMate reads from", null),
        SettingLink("Dexcom settings", "G6, G7 and transmitter options", "xdrip_plus_g5_extra_settings"),
        SettingLink("Calibration", null, "xdrip_plus_calibration_settings"),
        SettingLink("Bluetooth", null, "xdrip_bluetooth_adv_settings"),
        SettingLink("NFC scanning", "Libre", "xdrip_plus_nfc_settings"),
    )),
    SettingGroup("Alerts and alarms", listOf(
        SettingLink("Alarm and alert settings", null, "whole_alerts_screen"),
        SettingLink("Missed reading alert", null, "missed_readings_screen"),
        SettingLink("Calibration alerts", null, "calibration_alerts_screen"),
        SettingLink("Other alerts", null, "other_alerts_screen"),
    )),
    SettingGroup("Display and graph", listOf(
        SettingLink("Display", null, "xdrip_plus_display_settings"),
        SettingLink("Graph", null, "xdrip_plus_graph_display_settings"),
        SettingLink("Glucose units", "mmol/L or mg/dL", "xdrip_units_settings"),
        SettingLink("Colours", null, "xdrip_plus_color_settings"),
        SettingLink("Number in the notification bar", null, "xdrip_plus_number_icon"),
    )),
    SettingGroup("Cloud and loop sync", listOf(
        SettingLink("Cloud upload", "Nightscout, Tidepool, Dexcom Share and more", "cloud_data_sync"),
        SettingLink("Nightscout", null, "cloud_storage_api"),
        SettingLink("Inter-app settings", "AndroidAPS, broadcasts, Tasker", "xdrip_intrer_app_settings"),
        SettingLink("xDrip sync and followers", null, "xdrip_plus_sync_settings"),
    )),
    SettingGroup("Watches and extras", listOf(
        SettingLink("Smart watches", null, "smart_watch_options"),
        SettingLink("Speak readings", null, "xdrip_speak_readings_settings"),
        SettingLink("Insulin pens", null, "pens_screen"),
    )),
    SettingGroup("Advanced", listOf(
        SettingLink("Less common settings", null, "xdrip_less_common_settings"),
        SettingLink("Extra logging", "For troubleshooting", "xdrip_logging_adv_settings"),
    )),
)

@Composable
fun MoreTab(
    snapshot: HomeSnapshot?,
    onOpen: (Intent) -> Unit,
    onDosingSettings: () -> Unit,
    onClassicOnce: () -> Unit,
    onClassicAlways: () -> Unit,
) {
    val c = GlucoMateTheme.colors; val context = LocalContext.current
    Column(verticalArrangement = Arrangement.spacedBy(Space.md)) {
        SearchButton { onOpen(HomeIntents.settingsSearch(context)) }

        HomeCard("Dosing") {
            NavRow("Dose calculator settings", "Carb ratios, sensitivity, target, insulin duration, limits") { onDosingSettings() }
            NavRow("Insulin profiles and predictions", null) { onOpen(HomeIntents.settings(context, "xdrip_plus_profile_settings")) }
        }

        groups.forEach { group ->
            HomeCard(group.title) {
                group.links.forEach { link ->
                    NavRow(link.label, link.hint) { onOpen(HomeIntents.settings(context, link.screenKey)) }
                }
                if (group.title == "Alerts and alarms") {
                    NavRow("Glucose alert levels", "Low, high and urgent thresholds and sounds") { onOpen(HomeIntents.screen(context, AlertList::class.java)) }
                }
            }
        }

        HomeCard("Tools") {
            snapshot?.toolActions?.forEach { action -> NavRow(action.label, enabled = action.enabled) { action.intent?.let(onOpen) } }
            NavRow("Event log", "What GlucoMate has been doing") { onOpen(HomeIntents.screen(context, EventLogActivity::class.java)) }
            NavRow("All settings") { onOpen(HomeIntents.settings(context)) }
        }

        HomeCard("Home screen") {
            NavRow("Open the classic screen", "Every original xDrip+ feature and menu, including backup, import and export") { onClassicOnce() }
            NavRow("Always use the classic screen", "Switch back here from the classic screen's menu") { onClassicAlways() }
        }

        // Fork: version, updates from GlucoMate's GitHub releases, problem reports, and the source.
        HomeCard("About GlucoMate") {
            NavRow("Check for updates", "Version ${BuildConfig.GLUCOMATE_VERSION}") {
                UpdateActivity.last_check_time = -1
                UpdateActivity.checkForAnUpdate(context, true)
            }
            NavRow("Report a problem", "Opens a GitHub issue with your phone and app details") {
                onOpen(Intent(context, SendFeedBack::class.java))
            }
            NavRow("Source code and licence", "Free software under the GPLv3, based on xDrip+") {
                onOpen(Intent(Intent.ACTION_VIEW, Uri.parse(GlucoMateUpdates.REPO_URL)))
            }
        }
    }
}

@Composable
private fun SearchButton(onClick: () -> Unit) {
    val c = GlucoMateTheme.colors; val haptics = rememberHaptics()
    Row(Modifier.fillMaxWidth().heightIn(min = Touch.row).clip(RoundedCornerShape(Radius.lg)).background(c.card)
        .border(1.dp, c.border, RoundedCornerShape(Radius.lg)).pressClickable { haptics.tick(); onClick() }
        .semantics { role = Role.Button; contentDescription = "Search all settings" }
        .padding(horizontal = Space.lg), verticalAlignment = Alignment.CenterVertically) {
        Text("⌕", fontSize = 22.sp, color = c.textSecondary)
        Spacer(Modifier.width(Space.md))
        Text("Search all settings", fontSize = Type.body, fontWeight = FontWeight.Medium, color = c.textSecondary)
    }
}

package com.eveningoutpost.dexdrip.modernhome

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.media.RingtoneManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.sp
import com.eveningoutpost.dexdrip.R
import com.eveningoutpost.dexdrip.glucomate.ui.theme.GlucoMateTheme
import com.eveningoutpost.dexdrip.glucomate.ui.theme.Radius
import com.eveningoutpost.dexdrip.glucomate.ui.theme.Space
import com.eveningoutpost.dexdrip.glucomate.ui.theme.Type
import com.eveningoutpost.dexdrip.modernhome.alerts.CardNote
import com.eveningoutpost.dexdrip.modernhome.alerts.ChoiceDialog
import com.eveningoutpost.dexdrip.modernhome.alerts.SwitchRow
import com.eveningoutpost.dexdrip.modernhome.alerts.TimeDialog
import com.eveningoutpost.dexdrip.modernhome.alerts.ValueRow
import com.eveningoutpost.dexdrip.services.MissedReadingService
import com.eveningoutpost.dexdrip.utilitymodels.Pref

/**
 * Fork: GlucoMate's own settings screens. Each screen is a list of [Setting]s read from and
 * written straight to xDrip's preferences (same keys, same storage types, same defaults as its
 * XML), so xDrip's services behave exactly as before; only the screen is new. xDrip's full list
 * for each area stays one tap away as a [Setting.Classic] row.
 */
sealed class Setting {
    data class Section(val title: String) : Setting()
    data class Note(val text: String, val shownWhen: When? = null) : Setting()
    data class Toggle(val key: String, val label: String, val detail: String? = null, val default: Boolean = false,
                      val shownWhen: When? = null) : Setting()
    /** A whole number. [stored] says how xDrip keeps it: EditTextPreference strings, or ints. */
    data class Number(val key: String, val label: String, val unit: String, val default: Int, val min: Int, val max: Int,
                      val detail: String? = null, val shownWhen: When? = null, val stored: Stored = Stored.STRING) : Setting()
    data class Choice(val key: String, val label: String, val options: List<Pair<String, String>>, val default: String,
                      val detail: String? = null, val shownWhen: When? = null) : Setting()
    data class Text(val key: String, val label: String, val detail: String? = null, val secret: Boolean = false,
                    val shownWhen: When? = null) : Setting()
    data class Sound(val key: String, val label: String = "Sound", val shownWhen: When? = null) : Setting()
    /** A time of day kept as minutes after midnight (xDrip's AlertType.toTime). */
    data class Time(val key: String, val label: String, val default: Int = 0, val shownWhen: When? = null) : Setting()
    /** xDrip's own screen for everything else in this area. */
    data class Classic(val label: String, val detail: String?, val screenKey: String?) : Setting()

    enum class Stored { STRING, INT }

    /** Show a row only while a switch is on (or off). [default] is that switch's default. */
    data class When(val key: String, val on: Boolean = true, val default: Boolean = false)
}

data class SettingsSpec(val title: String, val items: List<Setting>, val afterChange: (() -> Unit)? = null)

/** The screens, opened in place from the Alerts and More tabs. */
enum class SettingsPage(val title: String) {
    MISSED("Missed reading alert"),
    BEHAVIOUR("Alert sound and behaviour"),
    FORECAST("Forecast low alert"),
    PERSISTENT_HIGH("Persistent high alert"),
    FAST_AND_NOISY("Fast changes and noisy readings"),
    CALIBRATION("Calibration reminders"),
    SHARING("Nightscout and AndroidAPS"),
}

object SettingsText {
    /** A glucose rate from xDrip's mg/dL-per-minute list values, in the user's units. */
    fun rate(mgdlPerMin: String, mmol: Boolean): String {
        val v = mgdlPerMin.toDoubleOrNull() ?: return mgdlPerMin
        return if (mmol) "%.2f mmol/L a minute".format(v * 0.0555) else "${mgdlPerMin.trim()} mg/dL a minute"
    }

    /** A Nightscout address with any API secret hidden: https://••••@site.example/api/v1 */
    fun maskSecret(address: String): String = address.trim().replace(Regex("""(//)[^/@\s]+@"""), "$1••••@")

    /** Accept a number only inside its range. */
    fun parseNumber(text: String, min: Int, max: Int): Int? = text.trim().toIntOrNull()?.takeIf { it in min..max }

    fun clock(minutes: Int): String = "%02d:%02d".format((minutes / 60).coerceIn(0, 23), (minutes % 60).coerceIn(0, 59))
}

fun settingsSpec(page: SettingsPage, context: Context): SettingsSpec {
    val on = { key: String, default: Boolean -> Setting.When(key, true, default) }
    return when (page) {
        SettingsPage.MISSED -> {
            val alerting = on("bg_missed_alerts", false)
            SettingsSpec(page.title, listOf(
                Setting.Section("Missed reading alert"),
                Setting.Toggle("bg_missed_alerts", "Alert when readings stop", "If no reading arrives for a while, GlucoMate alarms"),
                Setting.Number("bg_missed_minutes", "After no readings for", "min", 30, 10, 720, shownWhen = alerting),
                Setting.Number("bg_missed_alerts_snooze", "Repeat every", "min", Pref.getStringToInt("other_alerts_snooze", 20), 1, 720,
                    shownWhen = alerting),
                Setting.Sound("bg_missed_alerts_sound", shownWhen = alerting),
                Setting.Toggle("bg_missed_alerts_override_silent", "Sound even on silent", default = false, shownWhen = alerting),
                Setting.Toggle("bg_missed_alerts_enable_alerts_reraise", "Ring again if not acknowledged", default = false, shownWhen = alerting),
                Setting.Number("bg_missed_alerts_reraise_sec", "Ring again after", "s", 60, 10, 3600,
                    shownWhen = on("bg_missed_alerts_enable_alerts_reraise", false)),
                Setting.Section("When"),
                Setting.Toggle("missed_readings_all_day", "All day", default = true, shownWhen = alerting),
                Setting.Time("missed_readings_start", "From", shownWhen = Setting.When("missed_readings_all_day", false, true)),
                Setting.Time("missed_readings_end", "Until", shownWhen = Setting.When("missed_readings_all_day", false, true)),
                Setting.Note("Turn the alert on to choose when it applies.", shownWhen = Setting.When("bg_missed_alerts", false, false)),
            ), afterChange = { try { MissedReadingService.delayedLaunch() } catch (_: Exception) {} })
        }
        SettingsPage.BEHAVIOUR -> {
            val profiles = arrayPairs(context, R.array.BgAlertProfileEntries, R.array.BgAlertProfileValues)
            SettingsSpec(page.title, listOf(
                Setting.Section("Sound"),
                Setting.Choice("bg_alert_profile", "Volume", profiles, "High", "For glucose alerts"),
                Setting.Toggle("no_alarms_during_calls", "Quiet during phone calls", default = true),
                Setting.Toggle("buttons_silence_alert", "Volume buttons snooze an alarm", "While GlucoMate is open", default = true),
                Setting.Toggle("show_buttons_in_alerts", "Snooze buttons on the alarm notification", default = false),
                Setting.Toggle("wake_phone_during_alerts", "Turn the screen on", default = false),
                Setting.Toggle("flash_torch_alerts_charging", "Flash the camera light while charging", default = false),
                Setting.Section("Snoozing"),
                Setting.Toggle("smart_snoozing", "Smart snoozing", "Stay snoozed while glucose is heading the right way", default = true),
                Setting.Toggle("smart_alerting", "Smart alerting", "Don't alert while glucose is heading the right way", default = true),
                Setting.Toggle("start_snoozed", "Start snoozed", "An alert must last a while before it sounds", default = false),
                Setting.Section("When readings are missing"),
                Setting.Toggle("disable_alerts_stale_data", "Hold glucose alerts", "Stop low and high alerts when readings have been missing for a while", default = false),
                Setting.Number("disable_alerts_stale_data_minutes", "After missing readings for", "min", 15, 5, 240,
                    shownWhen = on("disable_alerts_stale_data", false)),
                Setting.Section("Sensor"),
                Setting.Toggle("alert_raise_for_sensor_expiry", "Warn before the sensor expires", default = false),
                Setting.Classic("All alert options", "xDrip's full list", "whole_alerts_screen"),
            ))
        }
        SettingsPage.FORECAST -> {
            val forecasting = on("predict_lows", true)
            SettingsSpec(page.title, listOf(
                Setting.Section("Forecast low"),
                Setting.Toggle("predict_lows", "Forecast lows", "Extends the current trend to predict the next readings. It ignores insulin and carbs.", default = true),
                Setting.Toggle("predict_lows_alarm", "Alarm before a forecast low", default = false, shownWhen = forecasting),
                Setting.Number("low_predict_alarm_level", "When the low is forecast within", "min", 40, 5, 120,
                    shownWhen = on("predict_lows_alarm", false)),
                Setting.Sound("bg_predict_alert_sound", shownWhen = forecasting),
                Setting.Toggle("bg_predict_alert_override_silent", "Sound even on silent", default = false, shownWhen = forecasting),
                Setting.Toggle("bg_predict_alert_vibrate_on_alert", "Vibrate", default = true, shownWhen = forecasting),
                Setting.Note("Uses your low alert level unless you set a different one in the full list.", shownWhen = forecasting),
                Setting.Classic("All forecast options", "Including a separate threshold", "whole_alerts_screen"),
            ))
        }
        SettingsPage.PERSISTENT_HIGH -> {
            val enabled = on("persistent_high_alert_enabled", false)
            SettingsSpec(page.title, listOf(
                Setting.Section("Persistent high"),
                Setting.Toggle("persistent_high_alert_enabled", "Alert when high for a long time", default = false),
                Setting.Number("persistent_high_threshold_mins", "High for longer than", "min", 60, 10, 720, shownWhen = enabled),
                Setting.Number("persistent_high_repeat_mins", "Repeat at most every", "min", 20, 5, 720, shownWhen = enabled),
                Setting.Sound("persistent_high_alert_sound", shownWhen = enabled),
                Setting.Toggle("persistent_high_alert_override_silent", "Sound even on silent", default = false, shownWhen = enabled),
                Setting.Toggle("persistent_high_alert_vibrate_on_alert", "Vibrate", default = true, shownWhen = enabled),
                Setting.Note("Uses your high alert level unless you set a different one in the full list.", shownWhen = enabled),
                Setting.Classic("All persistent high options", "Including a separate threshold", "whole_alerts_screen"),
            ))
        }
        SettingsPage.FAST_AND_NOISY -> {
            val mmol = Pref.getString("units", "mgdl") != "mgdl"
            val rates = listOf("1", "2", "3").map { SettingsText.rate(it, mmol) to it }
            SettingsSpec(page.title, listOf(
                Setting.Section("Falling or rising fast"),
                Setting.Toggle("falling_alert", "Falling fast", default = false),
                Setting.Choice("falling_bg_val", "Falling faster than", rates, "3", shownWhen = on("falling_alert", false)),
                Setting.Toggle("rising_alert", "Rising fast", default = false),
                Setting.Choice("rising_bg_val", "Rising faster than", rates, "3", shownWhen = on("rising_alert", false)),
                Setting.Section("Noisy readings"),
                Setting.Toggle("bg_unclear_readings_alerts", "Alert on noisy readings", "When the sensor's readings are too unsteady to trust", default = false),
                Setting.Number("bg_unclear_readings_minutes", "Noisy for longer than", "min", 90, 10, 720, shownWhen = on("bg_unclear_readings_alerts", false)),
                Setting.Number("bg_unclear_readings_alert_snooze", "Repeat every", "min", 20, 1, 720, shownWhen = on("bg_unclear_readings_alerts", false)),
                Setting.Section("Sound for these alerts"),
                Setting.Sound("other_alerts_sound"),
                Setting.Toggle("other_alerts_override_silent", "Sound even on silent", default = false),
                Setting.Toggle("other_alerts_vibrate_on_alert", "Vibrate", default = true),
            ))
        }
        SettingsPage.CALIBRATION -> {
            val reminding = on("calibration_notifications", false)
            SettingsSpec(page.title, listOf(
                Setting.Section("Calibration reminders"),
                Setting.Note("Most Dexcom sensors don't need calibrating. Leave this off unless your sensor asks for it."),
                Setting.Toggle("calibration_notifications", "Remind me to calibrate", default = false),
                Setting.Number("calibration_reminder_hours", "Every", "h", 24, 1, 168, shownWhen = reminding),
                Setting.Sound("calibration_notification_sound", shownWhen = reminding),
                Setting.Toggle("calibration_alerts_override_silent", "Sound even on silent", default = true, shownWhen = reminding),
                Setting.Toggle("calibration_alerts_repeat", "Repeat until done", default = true, shownWhen = reminding),
                Setting.Number("calibration_snooze", "Repeat every", "min", 20, 1, 720, shownWhen = on("calibration_alerts_repeat", true)),
                Setting.Toggle("play_sound_for_initial_calibration", "Sound when a new sensor needs its first calibration", default = true),
            ))
        }
        SettingsPage.SHARING -> {
            val uploading = on("cloud_storage_api_enable", false)
            val broadcasting = on("broadcast_data_through_intents", false)
            SettingsSpec(page.title, listOf(
                Setting.Section("Nightscout"),
                Setting.Toggle("cloud_storage_api_enable", "Upload to Nightscout", default = false),
                Setting.Text("cloud_storage_api_base", "Nightscout address",
                    "Your site with its API secret, like https://SECRET@yoursite.example/api/v1", secret = true, shownWhen = uploading),
                Setting.Classic("More Nightscout options", "Downloads, treatments, retries", "cloud_storage_api"),
                Setting.Section("AndroidAPS and other apps on this phone"),
                Setting.Toggle("broadcast_data_through_intents", "Send readings to other apps", "AndroidAPS needs this on to use GlucoMate as its glucose source", default = false),
                Setting.Text("local_broadcast_specific_package_destination", "Only send to this app",
                    "Leave empty for any app, or enter one app's package name", shownWhen = broadcasting),
                Setting.Toggle("accept_nsclient_treatments", "Accept treatments from AndroidAPS", "Insulin and carbs it sends appear in GlucoMate, and count towards insulin on board", default = true),
                Setting.Toggle("broadcast_service_enabled", "Broadcast Service API", "For watch faces and tools built for xDrip's Broadcast Service", default = false),
                Setting.Classic("All inter-app options", null, "xdrip_intrer_app_settings"),
                Setting.Section("Other uploads"),
                Setting.Classic("Tidepool, Dexcom Share and more", null, "cloud_data_sync"),
                Setting.Classic("xDrip sync and followers", "Share readings with family's phones", "xdrip_plus_sync_settings"),
            ))
        }
    }
}

private fun arrayPairs(context: Context, entries: Int, values: Int): List<Pair<String, String>> = try {
    val e = context.resources.getStringArray(entries); val v = context.resources.getStringArray(values)
    e.indices.filter { it < v.size }.map { e[it] to v[it] }
} catch (e: Exception) { emptyList() }

// ---------------------------------------------------------------- rendering

private fun shown(w: Setting.When?): Boolean = w == null || Pref.getBoolean(w.key, w.default) == w.on

/** One settings screen: sections as cards, each row reading and writing its preference. */
@Composable
fun SettingsPageView(spec: SettingsSpec, onOpen: (Intent) -> Unit) {
    val context = LocalContext.current
    var version by remember { mutableIntStateOf(0) }       // bumped after every write, to re-read
    var editing by remember { mutableStateOf<Setting?>(null) }
    val changed: () -> Unit = { spec.afterChange?.invoke(); version++ }

    // Sections become cards; rows hidden by their switch are left out
    val sections = remember(spec, version) {
        val out = mutableListOf<Pair<String, MutableList<Setting>>>()
        spec.items.forEach { item ->
            if (item is Setting.Section) out += item.title to mutableListOf()
            else {
                if (out.isEmpty()) out += spec.title to mutableListOf()
                if (visible(item)) out.last().second += item
            }
        }
        out.filter { it.second.isNotEmpty() }
    }

    Column(verticalArrangement = Arrangement.spacedBy(Space.md)) {
        sections.forEach { (title, rows) ->
            HomeCard(title) {
                rows.forEach { row -> SettingRow(row, version, onEdit = { editing = it }, onChanged = changed, onOpen = onOpen, context = context) }
            }
        }
    }

    when (val e = editing) {
        is Setting.Number -> TextEntryDialog(e.label, readNumber(e).toString(), "${e.min}–${e.max} ${e.unit}", numeric = true,
            validate = { SettingsText.parseNumber(it, e.min, e.max) != null }, onDismiss = { editing = null }) { text ->
            val n = SettingsText.parseNumber(text, e.min, e.max)
            if (n != null) { if (e.stored == Setting.Stored.INT) Pref.setInt(e.key, n) else Pref.setString(e.key, n.toString()); changed() }
            editing = null
        }
        is Setting.Text -> TextEntryDialog(e.label, Pref.getString(e.key, ""), e.detail, secret = e.secret, onDismiss = { editing = null }) { text ->
            Pref.setString(e.key, text.trim()); changed(); editing = null
        }
        is Setting.Choice -> {
            val current = Pref.getString(e.key, e.default)
            ChoiceDialog(e.label, e.options.map { it.first }, e.options.indexOfFirst { it.second == current }.coerceAtLeast(0),
                onPick = { i -> Pref.setString(e.key, e.options[i].second); changed(); editing = null }, onDismiss = { editing = null })
        }
        is Setting.Time -> {
            val m = Pref.getInt(e.key, e.default)
            TimeDialog(e.label, m / 60, m % 60, android.text.format.DateFormat.is24HourFormat(context),
                onPick = { h, min -> Pref.setInt(e.key, h * 60 + min); changed(); editing = null }, onDismiss = { editing = null })
        }
        else -> {}
    }
}

private fun visible(item: Setting): Boolean = when (item) {
    is Setting.Toggle -> shown(item.shownWhen)
    is Setting.Number -> shown(item.shownWhen)
    is Setting.Choice -> shown(item.shownWhen)
    is Setting.Text -> shown(item.shownWhen)
    is Setting.Sound -> shown(item.shownWhen)
    is Setting.Time -> shown(item.shownWhen)
    is Setting.Note -> shown(item.shownWhen)
    else -> true
}

private fun readNumber(n: Setting.Number): Int =
    if (n.stored == Setting.Stored.INT) Pref.getInt(n.key, n.default) else Pref.getStringToInt(n.key, n.default)

@Composable
private fun SettingRow(row: Setting, version: Int, onEdit: (Setting) -> Unit, onChanged: () -> Unit, onOpen: (Intent) -> Unit, context: Context) {
    when (row) {
        is Setting.Toggle -> SwitchRow(row.label, row.detail, checked = Pref.getBoolean(row.key, row.default)) { on ->
            Pref.setBoolean(row.key, on); onChanged()
        }
        is Setting.Number -> ValueRow(row.label, "${readNumber(row)} ${row.unit}", row.detail) { onEdit(row) }
        is Setting.Choice -> {
            val v = Pref.getString(row.key, row.default)
            ValueRow(row.label, row.options.firstOrNull { it.second == v }?.first ?: v, row.detail) { onEdit(row) }
        }
        is Setting.Text -> {
            val v = Pref.getString(row.key, "")
            ValueRow(row.label, if (v.isBlank()) "Not set" else if (row.secret) SettingsText.maskSecret(v) else v, row.detail) { onEdit(row) }
        }
        is Setting.Time -> ValueRow(row.label, SettingsText.clock(Pref.getInt(row.key, row.default))) { onEdit(row) }
        is Setting.Sound -> SoundRow(row, version, onChanged)
        is Setting.Note -> CardNote(row.text)
        is Setting.Classic -> NavRow(row.label, row.detail) { onOpen(HomeIntents.settings(context, row.screenKey)) }
        is Setting.Section -> {}
    }
}

/** A sound, picked with Android's own sound picker. */
@Composable
private fun SoundRow(row: Setting.Sound, version: Int, onChanged: () -> Unit) {
    val context = LocalContext.current
    val current = Pref.getString(row.key, "")
    val name = remember(current, version) { soundName(context, current) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            @Suppress("DEPRECATION")
            val uri: Uri? = result.data?.getParcelableExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI)
            Pref.setString(row.key, uri?.toString() ?: "")
            onChanged()
        }
    }
    ValueRow(row.label, name) {
        val intent = Intent(RingtoneManager.ACTION_RINGTONE_PICKER)
            .putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_ALL)
            .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
            .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, false)
            .putExtra(RingtoneManager.EXTRA_RINGTONE_TITLE, row.label)
        if (current.isNotBlank() && current != "default") intent.putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, Uri.parse(current))
        try { picker.launch(intent) } catch (_: Exception) {}
    }
}

private fun soundName(context: Context, uri: String): String {
    if (uri.isBlank() || uri == "default") return "Default"
    return try { RingtoneManager.getRingtone(context, Uri.parse(uri))?.getTitle(context) ?: "Custom sound" } catch (e: Exception) { "Custom sound" }
}

/** Type a value. Numbers are checked against their range before Save is allowed. */
@Composable
fun TextEntryDialog(title: String, initial: String, detail: String? = null, numeric: Boolean = false, secret: Boolean = false,
                    validate: (String) -> Boolean = { true }, onDismiss: () -> Unit, onSave: (String) -> Unit) {
    val c = GlucoMateTheme.colors
    var text by remember { mutableStateOf(initial) }
    val ok = validate(text)
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.card, titleContentColor = c.textPrimary, textContentColor = c.textSecondary,
        title = { Text(title, fontSize = 18.sp, fontWeight = FontWeight.SemiBold) },
        text = {
            Column {
                if (detail != null) { Text(detail, fontSize = Type.body); Spacer(Modifier.height(Space.md)) }
                TextField(text, { text = it }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = if (numeric) KeyboardType.Number else if (secret) KeyboardType.Uri else KeyboardType.Text),
                    visualTransformation = VisualTransformation.None,
                    isError = !ok,
                    shape = RoundedCornerShape(Radius.sm),
                    colors = TextFieldDefaults.colors(focusedContainerColor = c.elevated, unfocusedContainerColor = c.elevated,
                        focusedTextColor = c.textPrimary, unfocusedTextColor = c.textPrimary, cursorColor = c.inRange,
                        focusedIndicatorColor = c.inRange, unfocusedIndicatorColor = Color.Transparent),
                    modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            TextButton(onClick = { if (ok) onSave(text) }, enabled = ok) {
                Text("Save", color = if (ok) c.inRange else c.textDim, fontWeight = FontWeight.SemiBold)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel", color = c.textSecondary) } },
    )
}

package com.eveningoutpost.dexdrip.modernhome.alerts

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import android.widget.Toast
import androidx.preference.PreferenceManager
import com.eveningoutpost.dexdrip.EditAlertActivity
import com.eveningoutpost.dexdrip.Home
import com.eveningoutpost.dexdrip.R
import com.eveningoutpost.dexdrip.SnoozeActivity
import com.eveningoutpost.dexdrip.models.ActiveBgAlert
import com.eveningoutpost.dexdrip.models.AlertType
import com.eveningoutpost.dexdrip.models.JoH
import com.eveningoutpost.dexdrip.utilitymodels.AlertPlayer
import com.eveningoutpost.dexdrip.utilitymodels.Constants
import com.eveningoutpost.dexdrip.utilitymodels.Pref
import com.eveningoutpost.dexdrip.watch.thinjam.BlueJayEntry
import com.eveningoutpost.dexdrip.wearintegration.WatchUpdaterService
import java.text.DateFormat
import java.util.Date

private const val TAG = "AlertScreens"

private fun prefs(context: Context): SharedPreferences = PreferenceManager.getDefaultSharedPreferences(context)

/** The units the classic alert screens use: the "units" setting, mg/dL if it's not set. */
internal fun usingMgdl(context: Context): Boolean = prefs(context).getString("units", "mgdl") == "mgdl"

// ===== Snooze ===================================================================================

/** The alert that is sounding or snoozed now. */
data class ActiveAlert(val name: String, val above: Boolean, val defaultSnooze: Int, val readyToAlarm: Boolean,
                       val isSnoozed: Boolean, val nextAlertAt: Long)

data class SnoozeState(
    val active: ActiveAlert?,
    val status: String,          // the classic screen's status text
    val allUntil: Long,
    val lowUntil: Long,
    val highUntil: Long,
    val showRemoteSnooze: Boolean,
    val now: Long,
) {
    val allOff get() = allUntil > now
    val lowOff get() = lowUntil > now
    val highOff get() = highUntil > now
    fun until(type: SnoozeActivity.SnoozeType) = when (type) {
        SnoozeActivity.SnoozeType.ALL_ALERTS -> allUntil
        SnoozeActivity.SnoozeType.LOW_ALERTS -> lowUntil
        SnoozeActivity.SnoozeType.HIGH_ALERTS -> highUntil
    }
}

/** SnoozeActivity's logic: what's active, what's off until when, and the actions. */
object SnoozeModel {

    @JvmStatic
    fun load(context: Context): SnoozeState {
        val p = prefs(context)
        val now = JoH.tsl()
        val all = p.getLong(SnoozeActivity.SnoozeType.ALL_ALERTS.prefKey, 0)
        val low = p.getLong(SnoozeActivity.SnoozeType.LOW_ALERTS.prefKey, 0)
        val high = p.getLong(SnoozeActivity.SnoozeType.HIGH_ALERTS.prefKey, 0)
        val active = try {
            val aba = ActiveBgAlert.getOnly()
            val type = ActiveBgAlert.alertTypegetOnly()
            if (aba != null && type != null) {
                ActiveAlert(type.name ?: "", type.above,
                    if (type.default_snooze != 0) type.default_snooze else SnoozeActivity.getDefaultSnooze(type.above),
                    aba.ready_to_alarm(), aba.is_snoozed, aba.next_alert_at ?: 0L)
            } else {
                if ((aba == null) != (type == null)) Log.e(TAG, "Active alert and its type disagree; showing none")
                null
            }
        } catch (e: Exception) {
            Log.e(TAG, "Could not read the active alert", e)
            null
        }
        return SnoozeState(active, statusText(context, active, all, low, high, now), all, low, high,
            active == null && Pref.getBooleanDefaultFalse("send_snooze_to_remote"), now)
    }

    /** The classic screen's status text, built exactly as SnoozeActivity.displayStatus did. */
    private fun statusText(context: Context, active: ActiveAlert?, all: Long, low: Long, high: Long, now: Long): String {
        var status = when {
            active == null ->
                if (all > now || (low > now && high > now)) "" else context.getString(R.string.no_active_alert_exists)
            !active.readyToAlarm -> context.getString(
                if (active.isSnoozed) R.string.active_alert_snoozed_until else R.string.active_alert_rerise_at,
                active.name, DateFormat.getTimeInstance().format(Date(active.nextAlertAt)),
                ((active.nextAlertAt - now) / 60000).toString())
            else -> context.getString(R.string.active_alert_exists_named) + " \"" + active.name + "\" " +
                context.getString(R.string.bracket_not_snoozed)
        }
        if (all > now) {
            status = context.getString(R.string.all_alerts_disabled_until) + disabledUntilText(context, all, now)
        } else {
            if (low > now) status += "\n\n" + context.getString(R.string.low_alerts_disabled_until) + disabledUntilText(context, low, now)
            if (high > now) status += "\n\n" + context.getString(R.string.high_alerts_disabled_until) + disabledUntilText(context, high, now)
        }
        return status
    }

    /** True when alerts were turned off "until you turn them back on" (SnoozeActivity's test). */
    fun isIndefinite(until: Long, now: Long): Boolean =
        until > now + (SnoozeActivity.infiniteSnoozeValueInMinutes - 365L * 24 * 60) * 60 * 1000

    private fun disabledUntilText(context: Context, until: Long, now: Long): String =
        if (isIndefinite(until, now)) context.getString(R.string.you_reenable) else DateFormat.getTimeInstance().format(Date(until))

    /** Snooze the sounding alert. Returns true if an alert is still active (the classic screen then opened Home). */
    fun snoozeActive(context: Context, minutes: Int): Boolean {
        AlertPlayer.getPlayer().Snooze(context.applicationContext, minutes)
        return ActiveBgAlert.getOnly() != null
    }

    /** Turn a kind of alert off for [minutes]; SnoozeActivity.infiniteSnoozeValueInMinutes means until turned back on. */
    fun turnOff(context: Context, type: SnoozeActivity.SnoozeType, minutes: Long) {
        SnoozeActivity.snoozeForType(minutes, type, prefs(context))
    }

    fun turnOn(context: Context, type: SnoozeActivity.SnoozeType) {
        prefs(context).edit().putLong(type.prefKey, 0).apply()
        // so a missed-reading alert is rechecked straight away, as before
        SnoozeActivity.recheckAlerts()
    }

    fun remoteSnooze(context: Context) {
        JoH.static_toast_short(context.getString(R.string.remote_snooze))
        AlertPlayer.getPlayer().Snooze(context.applicationContext, -1)
    }
}

// ===== Alert list ===============================================================================

data class AlertRow(val uuid: String, val name: String, val threshold: String, val time: String,
                    val sound: String, val silentMode: String, val active: Boolean, val locked: Boolean)

/** AlertList's logic: each alert's details, formatted as the classic list did. */
object AlertListModel {

    @JvmStatic
    fun rows(context: Context, above: Boolean): List<AlertRow> {
        val mgdl = usingMgdl(context)
        return (AlertType.getAll(above) ?: emptyList()).map { a ->
            AlertRow(
                uuid = a.uuid ?: "",
                name = a.name ?: "",
                threshold = EditAlertActivity.unitsConvert2Disp(mgdl, a.threshold),
                time = timeText(context, a),
                sound = soundName(a.mp3_file),
                silentMode = context.getString(if (a.override_silent_mode) R.string.override_silent_mode else R.string.no_alert_in_silent_mode),
                active = a.active,
                locked = a.uuid == AlertType.LOW_ALERT_55,
            )
        }
    }

    fun activeLowExists(): Boolean = try { AlertType.activeLowAlertExists() } catch (e: Exception) { true }

    private fun timeText(context: Context, a: AlertType): String {
        if (a.all_day) return context.getString(R.string.all_day)
        return EditAlertActivity.timeFormatString(context, AlertType.time2Hours(a.start_time_minutes), AlertType.time2Minutes(a.start_time_minutes)) +
            " – " + EditAlertActivity.timeFormatString(context, AlertType.time2Hours(a.end_time_minutes), AlertType.time2Minutes(a.end_time_minutes))
    }

    internal fun soundName(path: String?): String = try {
        EditAlertActivity.shortPath(path)
    } catch (e: SecurityException) {
        "" // as the classic list did without storage permission
    }
}

// ===== Alert editor =============================================================================

/** Everything the editor edits. Threshold and re-raise are text, as typed. */
data class EditorForm(
    val uuid: String?,
    val above: Boolean,
    val name: String,
    val threshold: String,
    val allDay: Boolean,
    val startHour: Int,
    val startMinute: Int,
    val endHour: Int,
    val endMinute: Int,
    val reraise: String,
    val defaultSnooze: Int,
    val audioPath: String,
    val vibrate: Boolean,
    val disabled: Boolean,
    val overrideSilent: Boolean,
    val forceSpeaker: Boolean,
) {
    val isNew get() = uuid == null
    /** xDrip's built-in urgent low: only on/off, default snooze, test and snooze can change. */
    val locked get() = uuid == AlertType.LOW_ALERT_55
}

/** EditAlertActivity's logic: loading, saving, testing, deleting and pre-snoozing an alert. */
object AlertEditorModel {

    /** A new alert ([uuid] null) or an existing one; null if that alert no longer exists. */
    @JvmStatic
    fun load(context: Context, uuid: String?, aboveExtra: String?): EditorForm? {
        if (uuid == null) {
            val above = java.lang.Boolean.parseBoolean(aboveExtra) // as the classic editor read it
            return EditorForm(null, above, "", "", allDay = true, startHour = 0, startMinute = 0, endHour = 23, endMinute = 59,
                reraise = "1", defaultSnooze = SnoozeActivity.getDefaultSnooze(above), audioPath = "", vibrate = true,
                disabled = false, overrideSilent = true, forceSpeaker = true)
        }
        val a = AlertType.get_alert(uuid) ?: return null
        return EditorForm(
            uuid = uuid, above = a.above, name = a.name ?: "",
            threshold = EditAlertActivity.unitsConvert2Disp(usingMgdl(context), a.threshold),
            allDay = a.all_day,
            startHour = AlertType.time2Hours(a.start_time_minutes), startMinute = AlertType.time2Minutes(a.start_time_minutes),
            endHour = AlertType.time2Hours(a.end_time_minutes), endMinute = AlertType.time2Minutes(a.end_time_minutes),
            reraise = a.minutes_between.toString(),
            // the classic editor meant to fall back to the default here but dropped the result,
            // which left 0 and made the alert impossible to save without changing the snooze
            defaultSnooze = if (a.default_snooze != 0) a.default_snooze else SnoozeActivity.getDefaultSnooze(a.above),
            audioPath = a.mp3_file ?: "",
            vibrate = a.vibrate, disabled = !a.active, overrideSilent = a.override_silent_mode, forceSpeaker = a.force_speaker,
        )
    }

    /** Threshold as typed, in mg/dL, or NaN if it isn't a number. */
    fun thresholdMgdl(context: Context, text: String): Double {
        val v = JoH.tolerantParseDouble(text.trim(), Double.NaN)
        if (v.isNaN()) return Double.NaN
        return if (usingMgdl(context)) v else v * Constants.MMOLL_TO_MGDL
    }

    private fun spans(above: Boolean) = (AlertType.getAll(above) ?: emptyList()).map {
        AlertRules.Span(it.uuid, it.threshold, it.all_day, it.start_time_minutes, it.end_time_minutes, it.active)
    }

    private fun message(context: Context, p: AlertRules.Problem, typed: String = ""): String {
        val mgdl = usingMgdl(context)
        return when (p) {
            AlertRules.Problem.START_EQUALS_END -> context.getString(R.string.start_and_end_time_same)
            AlertRules.Problem.THRESHOLD_OUT_OF_RANGE -> context.getString(R.string.threshold_has_to_be_between,
                EditAlertActivity.unitsConvert2Disp(mgdl, AlertRules.MIN_ALERT), EditAlertActivity.unitsConvert2Disp(mgdl, AlertRules.MAX_ALERT))
            AlertRules.Problem.THRESHOLD_IN_USE -> context.getString(R.string.alert_threshold_already_in_use)
            AlertRules.Problem.HIGH_BELOW_LOW -> context.getString(R.string.high_alert_threshold_error)
            AlertRules.Problem.LOW_ABOVE_HIGH -> context.getString(R.string.low_alert_threshold_error)
            AlertRules.Problem.RERAISE_INVALID -> context.getString(R.string.invalid_number) + " " + typed
            AlertRules.Problem.RERAISE_TOO_SMALL -> context.getString(R.string.alert_reraise_value_too_small)
            AlertRules.Problem.RERAISE_TOO_BIG -> context.getString(R.string.alert_reraise_value_too_big)
        }
    }

    /** Saves, in the classic editor's order of checks. Returns why it can't, or null once saved. */
    fun save(context: Context, f: EditorForm): String? {
        val threshold = thresholdMgdl(context, f.threshold)
        if (threshold.isNaN()) return context.getString(R.string.invalid_number) + " " + f.threshold
        val reraise = f.reraise.trim().toIntOrNull()
        AlertRules.checkReraise(reraise, f.defaultSnooze)?.let { return message(context, it, f.reraise) }
        val w = AlertRules.window(f.startHour, f.startMinute, f.endHour, f.endMinute, f.allDay)
            ?: return message(context, AlertRules.Problem.START_EQUALS_END)
        if (!f.disabled) {
            AlertRules.checkThreshold(threshold, w.allDay, w.start, w.end, f.above, f.uuid, spans(false), spans(true))
                ?.let { return message(context, it) }
        }
        if (f.uuid != null) {
            AlertType.update_alert(f.uuid, f.name, f.above, threshold, w.allDay, reraise!!, f.audioPath, w.start, w.end,
                f.overrideSilent, f.forceSpeaker, f.defaultSnooze, f.vibrate, !f.disabled)
        } else {
            AlertType.add_alert(null, f.name, f.above, threshold, w.allDay, reraise!!, f.audioPath, w.start, w.end,
                f.overrideSilent, f.forceSpeaker, f.defaultSnooze, f.vibrate, !f.disabled)
        }
        Home.startWatchUpdaterService(context, WatchUpdaterService.ACTION_SYNC_ALERTTYPE, TAG)
        BlueJayEntry.startWithRefreshIfEnabled()
        return null
    }

    fun remove(context: Context, uuid: String) {
        AlertType.remove_alert(uuid)
        Home.startWatchUpdaterService(context, WatchUpdaterService.ACTION_SYNC_ALERTTYPE, TAG)
    }

    /** Plays the alert as set up on screen, with the classic editor's checks and warnings. Returns why it can't. */
    fun test(context: Context, f: EditorForm): String? {
        val threshold = thresholdMgdl(context, f.threshold)
        if (threshold.isNaN()) return context.getString(R.string.invalid_number) + " " + f.threshold
        val w = AlertRules.window(f.startHour, f.startMinute, f.endHour, f.endMinute, f.allDay)
            ?: return message(context, AlertRules.Problem.START_EQUALS_END)
        AlertRules.checkThreshold(threshold, w.allDay, w.start, w.end, f.above, f.uuid, spans(false), spans(true))
            ?.let { return message(context, it) }
        when {
            Pref.getBooleanDefaultFalse("start_snoozed") -> toast(context, context.getString(R.string.start_snoozed_enabled))
            Pref.getStringDefaultBlank("bg_alert_profile") == "ascending" && Pref.getBoolean("delay_ascending_3min", true) ->
                toast(context, context.getString(R.string.volume_profile_set_to_ascending_with_delay))
            Pref.getStringDefaultBlank("bg_alert_profile") == "Silent" -> toast(context, context.getString(R.string.volume_profile_set_to_silent))
        }
        AlertType.testAlert(f.name, f.above, threshold, w.allDay, 1, f.audioPath, w.start, w.end,
            f.overrideSilent, f.forceSpeaker, f.defaultSnooze, f.vibrate, context)
        return null
    }

    fun preSnooze(context: Context, uuid: String, minutes: Int) {
        AlertPlayer.getPlayer().PreSnooze(context.applicationContext, uuid, minutes)
    }

    private fun toast(context: Context, text: String) = Toast.makeText(context, text, Toast.LENGTH_LONG).show()
}

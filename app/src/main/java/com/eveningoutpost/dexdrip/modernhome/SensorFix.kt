package com.eveningoutpost.dexdrip.modernhome

import android.app.PendingIntent
import android.bluetooth.BluetoothManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.eveningoutpost.dexdrip.models.JoH
import com.eveningoutpost.dexdrip.models.UserError
import com.eveningoutpost.dexdrip.services.Ob1G5CollectionService
import com.eveningoutpost.dexdrip.utilitymodels.CollectionServiceStarter
import com.eveningoutpost.dexdrip.utilitymodels.PersistentStore
import com.eveningoutpost.dexdrip.utilitymodels.Pref

/**
 * Fork: "Fix connection" for Dexcom sensors, xDrip's documented recovery for a sensor stuck on
 * "Authorizing" / "Initializing errors" (navid200.github.io/xDrip/docs/Dexcom/G7_Troubleshooting),
 * done for you:
 *
 *  1. Collection is switched off, so the phone stops knocking. After 15 quiet minutes the sensor
 *     goes into rapid reconnect mode, the only time a phone can pair with it afresh.
 *  2. Then the phone's old Dexcom pairings (DXCM…, DX01…, DX02…) are removed, the collector's
 *     stored keys for this code are cleared, and collection is switched back on.
 *  3. Android asks to pair; once a reading arrives, it's done.
 *
 * Collection must never stay off: an alarm finishes step 2 even if the app is closed, and every
 * home-screen refresh catches up if that alarm was missed. Cancelling switches collection
 * straight back on.
 */
object FixPlan {
    const val QUIET_MS = 15 * 60_000L
    /** How long to wait for the pairing request and first reading before suggesting next steps. */
    const val PAIRING_MS = 30 * 60_000L
    /** Grace before a missed alarm is caught up by the home screen. */
    const val CATCH_UP_MS = 60_000L

    const val STEP_QUIET = "quiet"
    const val STEP_PAIRING = "pairing"

    sealed class Phase {
        object Idle : Phase()
        data class Quiet(val remainingMs: Long, val endsAt: Long) : Phase()
        /** The quiet time is over but collection hasn't been switched back on yet. */
        object Ready : Phase()
        data class Pairing(val elapsedMs: Long) : Phase()
        object Done : Phase()
        /** Pairing hasn't produced a reading within [PAIRING_MS]. */
        object Stalled : Phase()
    }

    fun phase(step: String, startedAt: Long, restoredAt: Long, lastReadingAt: Long, now: Long): Phase = when (step) {
        STEP_QUIET -> {
            val endsAt = startedAt + QUIET_MS
            if (startedAt <= 0) Phase.Ready
            else if (now < endsAt) Phase.Quiet(endsAt - now, endsAt) else Phase.Ready
        }
        STEP_PAIRING -> when {
            restoredAt > 0 && lastReadingAt > restoredAt -> Phase.Done
            now - restoredAt > PAIRING_MS -> Phase.Stalled
            else -> Phase.Pairing((now - restoredAt).coerceAtLeast(0))
        }
        else -> Phase.Idle
    }

    /** True when the quiet time is over by more than [CATCH_UP_MS]: the alarm was missed, so finish now. */
    fun needsCatchUp(step: String, startedAt: Long, now: Long): Boolean =
        step == STEP_QUIET && now >= startedAt + QUIET_MS + CATCH_UP_MS

    /** Bluetooth names Dexcom sensors pair under: G6 "DexcomXX", G7 "DXCMxx", ONE+/Stelo "DX01xx"/"DX02xx". */
    fun isDexcomBond(name: String?): Boolean {
        if (name.isNullOrBlank()) return false
        val n = name.trim()
        return n.startsWith("DXCM", ignoreCase = true) || n.startsWith("DX01", ignoreCase = true) ||
            n.startsWith("DX02", ignoreCase = true) || n.startsWith("Dexcom", ignoreCase = true)
    }

    /** The collector to switch back to: what was saved, or the Dexcom collector if nothing usable was. */
    fun restoreTo(saved: String?): String =
        saved?.takeIf { it.isNotBlank() && it != DISABLED } ?: DEXCOM

    const val DEXCOM = "DexcomG5"
    const val DISABLED = "Disabled"
}

/** What the screens show about a fix in progress. */
data class FixState(
    val step: String = "",
    val startedAt: Long = 0,
    val restoredAt: Long = 0,
) {
    val active get() = step.isNotEmpty()
}

object SensorFix {
    private const val TAG = "SensorFix"
    private const val KEY_STEP = "gm_fix_step"
    private const val KEY_STARTED = "gm_fix_started"
    private const val KEY_RESTORED = "gm_fix_restored"
    private const val KEY_COLLECTOR = "gm_fix_collector"
    private const val KEY_TXID = "gm_fix_txid"
    private const val NOTIFICATION_ID = 43017
    private const val ALARM_REQUEST = 43018

    fun state(): FixState = FixState(
        step = PersistentStore.getString(KEY_STEP, ""),
        startedAt = PersistentStore.getLong(KEY_STARTED),
        restoredAt = PersistentStore.getLong(KEY_RESTORED),
    )

    /** Step 1: switch collection off and start the 15-minute quiet time. */
    @Synchronized
    fun begin(context: Context) {
        if (state().active) return
        val method = Pref.getString("dex_collection_method", FixPlan.DEXCOM)
        PersistentStore.setString(KEY_COLLECTOR, FixPlan.restoreTo(method))
        PersistentStore.setString(KEY_TXID, Pref.getString("dex_txid", ""))
        val now = JoH.tsl()
        PersistentStore.setLong(KEY_STARTED, now)
        PersistentStore.setLong(KEY_RESTORED, 0)
        PersistentStore.setString(KEY_STEP, FixPlan.STEP_QUIET)
        UserError.Log.uel(TAG, "Fix connection: collection paused for 15 minutes so the sensor can reset")
        Pref.setString("dex_collection_method", FixPlan.DISABLED)
        CollectionServiceStarter.restartCollectionServiceBackground()
        JoH.wakeUpIntent(context, FixPlan.QUIET_MS, alarm(context))
        notify(context, "Fixing the sensor connection",
            "Readings are paused while the sensor resets. GlucoMate switches them back on at ${JoH.hourMinuteString(now + FixPlan.QUIET_MS)}.")
    }

    /** Step 2: remove old pairings, clear the stored keys and switch collection back on. Safe to call twice. */
    @Synchronized
    fun restore(context: Context) {
        val s = state()
        if (s.step != FixPlan.STEP_QUIET) return
        val removed = removeDexcomBonds(context)
        val txid = PersistentStore.getString(KEY_TXID, "").ifBlank { Pref.getString("dex_txid", "") }
        try {
            if (txid.isNotBlank()) Ob1G5CollectionService.clearDataWhenTransmitterIdEntered(txid)
        } catch (e: Exception) {
            UserError.Log.e(TAG, "Couldn't clear the stored sensor data: $e")
        }
        Pref.setString("dex_collection_method", FixPlan.restoreTo(PersistentStore.getString(KEY_COLLECTOR, "")))
        PersistentStore.setLong(KEY_RESTORED, JoH.tsl())
        PersistentStore.setString(KEY_STEP, FixPlan.STEP_PAIRING)
        UserError.Log.uel(TAG, "Fix connection: removed $removed old pairing(s) and switched collection back on")
        CollectionServiceStarter.restartCollectionServiceBackground()
        notify(context, "Tap Pair when your phone asks",
            "GlucoMate is reconnecting to your sensor. When Android shows a Bluetooth pairing request, tap Pair.")
    }

    /** Stop the fix. If collection is still off, switch it straight back on. */
    @Synchronized
    fun cancel(context: Context) {
        val s = state()
        if (s.step == FixPlan.STEP_QUIET) {
            Pref.setString("dex_collection_method", FixPlan.restoreTo(PersistentStore.getString(KEY_COLLECTOR, "")))
            CollectionServiceStarter.restartCollectionServiceBackground()
            UserError.Log.uel(TAG, "Fix connection cancelled: collection switched back on")
        }
        clear(context)
    }

    /** Forget the fix (finished, or given up after pairing). */
    @Synchronized
    fun clear(context: Context) {
        PersistentStore.setString(KEY_STEP, "")
        PersistentStore.setLong(KEY_STARTED, 0)
        PersistentStore.setLong(KEY_RESTORED, 0)
        try {
            (context.getSystemService(Context.ALARM_SERVICE) as android.app.AlarmManager).cancel(alarm(context))
        } catch (_: Exception) {}
        JoH.cancelNotification(NOTIFICATION_ID)
    }

    /**
     * Keeps a fix moving from the home screen's refresh: catches up a missed alarm, and clears
     * the fix once readings are back. Touches preferences and Bluetooth: call off the main thread.
     */
    fun tick(context: Context, lastReadingAt: Long) {
        val s = state()
        if (!s.active) return
        val now = JoH.tsl()
        if (FixPlan.needsCatchUp(s.step, s.startedAt, now)) {
            restore(context)
            return
        }
        if (FixPlan.phase(s.step, s.startedAt, s.restoredAt, lastReadingAt, now) == FixPlan.Phase.Done) {
            UserError.Log.uel(TAG, "Fix connection: readings are back")
            clear(context)
        }
    }

    /** Removes the phone's Dexcom pairings. xDrip's Forget Device only matches G6-style names, so it misses G7s. */
    private fun removeDexcomBonds(context: Context): Int {
        var removed = 0
        try {
            val adapter = (context.getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager).adapter ?: return 0
            for (device in adapter.bondedDevices.orEmpty()) {
                val name = try { device.name } catch (e: SecurityException) { null }
                if (!FixPlan.isDexcomBond(name)) continue
                try {
                    device.javaClass.getMethod("removeBond").invoke(device)
                    removed++
                    UserError.Log.uel(TAG, "Removed old pairing: $name")
                } catch (e: Exception) {
                    UserError.Log.e(TAG, "Couldn't remove pairing $name: $e")
                }
            }
        } catch (e: Exception) {
            UserError.Log.e(TAG, "Couldn't read Bluetooth pairings: $e")
        }
        return removed
    }

    private fun alarm(context: Context): PendingIntent =
        PendingIntent.getBroadcast(context, ALARM_REQUEST, Intent(context, SensorFixReceiver::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

    private fun notify(context: Context, title: String, body: String) {
        try {
            val open = PendingIntent.getActivity(context, NOTIFICATION_ID, Intent(context, ModernHomeActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            JoH.showNotification(title, body, open, NOTIFICATION_ID, false, false, null, null, body)
        } catch (e: Exception) {
            UserError.Log.e(TAG, "Couldn't show the fix notification: $e")
        }
    }
}

/** Fires when the 15 quiet minutes are up, so collection comes back on even with the app closed. */
class SensorFixReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val pending = goAsync()
        Thread {
            try {
                SensorFix.restore(context.applicationContext)
            } catch (e: Exception) {
                UserError.Log.e("SensorFix", "Alarm couldn't finish the fix: $e")
            } finally {
                pending.finish()
            }
        }.start()
    }
}

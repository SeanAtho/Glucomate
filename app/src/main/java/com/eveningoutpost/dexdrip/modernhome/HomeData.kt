package com.eveningoutpost.dexdrip.modernhome

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.PowerManager
import androidx.core.content.ContextCompat
import androidx.preference.PreferenceManager
import com.eveningoutpost.dexdrip.BestGlucose
import com.eveningoutpost.dexdrip.NavDrawerBuilder
import com.eveningoutpost.dexdrip.R
import com.eveningoutpost.dexdrip.g5model.SensorDays
import com.eveningoutpost.dexdrip.models.ActiveBgAlert
import com.eveningoutpost.dexdrip.models.AlertType
import com.eveningoutpost.dexdrip.models.BgReading
import com.eveningoutpost.dexdrip.models.JoH
import com.eveningoutpost.dexdrip.models.Sensor
import com.eveningoutpost.dexdrip.services.Ob1G5CollectionService
import com.eveningoutpost.dexdrip.utilitymodels.NightscoutUploader
import com.eveningoutpost.dexdrip.utilitymodels.StatusItem
import com.eveningoutpost.dexdrip.utilitymodels.UploaderQueue
import com.eveningoutpost.dexdrip.utilitymodels.Constants
import com.eveningoutpost.dexdrip.utilitymodels.Pref
import com.eveningoutpost.dexdrip.utilitymodels.Unitized
import com.eveningoutpost.dexdrip.utils.DexCollectionType

/** Fork: the latest glucose as xDrip displays it everywhere (BestGlucose.getDisplayGlucose). */
data class GlucoseNow(
    val text: String,          // value in the user's units, e.g. "6.4"
    val mgdl: Double,
    val arrow: String,         // unicode trend arrow
    val delta: String,         // e.g. "+0.1", in the user's units
    val trendName: String,     // e.g. "Flat", for screen readers
    val timestamp: Long,
    val stale: Boolean,
)

data class ChartPoint(val t: Long, val mgdl: Double)

data class SensorLife(
    val known: Boolean,        // xDrip knows this sensor's lifetime (native Dexcom, Libre...)
    val startedAt: Long,       // 0 when unknown
    val remainingMs: Long,
)

data class SnoozeState(val allUntil: Long, val lowUntil: Long, val highUntil: Long)

/** An entry from xDrip's own navigation menu: the same screens and the same rules for when they apply. */
data class NavAction(val label: String, val intent: Intent?, val targetClass: String?) {
    val enabled: Boolean get() = intent != null
}

/** One line of connection status. [level] follows xDrip's own status page. */
data class StatusLine(val label: String, val value: String, val level: HomeFormat.Level)

/** Nightscout uploads, when they're switched on. Times are 0 when nothing happened since xDrip started. */
data class UploadStatus(val lastSuccess: Long, val pending: Int, val lastError: String?, val lastErrorAt: Long)

/** How the phone is talking to the sensor and to Nightscout. */
data class LinkStatus(
    val bluetoothOn: Boolean?,            // null when it can't be read
    val collector: List<StatusLine>,      // xDrip's native Dexcom collector status, empty for other sources
    val nightscout: UploadStatus?,        // null when Nightscout upload is off
)

/** What a new or broken setup is missing. Defaults mean "fine", so nothing is asked by mistake. */
data class SetupState(
    val usesBluetooth: Boolean = false,
    val bluetoothPermission: Boolean = true,  // location, which Bluetooth scanning needs here
    val backgroundAllowed: Boolean = true,    // exempt from battery optimisation
)

/**
 * Fork: the sensor's own settings and the collector's full status, for the Sensor tab's screens,
 * so nothing about the sensor needs xDrip's settings or System Status screens.
 */
data class SensorSetup(
    val method: String = "",                 // xDrip's dex_collection_method value
    val isDexcom: Boolean = false,           // the native Dexcom collector (G6, G7, ONE+, Stelo)
    val pairingCode: String = "",
    val allowRepair: Boolean = false,        // ob1_g5_allow_resetbond: re-pair when the handshake keeps failing
    val details: List<StatusLine> = emptyList(), // every line of the collector's status, in plainer words
    val fix: FixState = FixState(),
)

data class HomeSnapshot(
    val glucose: GlucoseNow?,
    val chart: List<ChartPoint>,          // last 24 hours, oldest first
    val usingMgdl: Boolean,
    val lowMgdl: Double,
    val highMgdl: Double,
    val collector: String,
    val transmitterId: String,
    val sensor: SensorLife,
    val snooze: SnoozeState,
    val alertSounding: String?,           // name of the alert sounding now, if any
    val sensorActions: List<NavAction>,
    val alertActions: List<NavAction>,
    val toolActions: List<NavAction>,
    val link: LinkStatus = LinkStatus(null, emptyList(), null),
    val setup: SetupState = SetupState(),
    val sensorSetup: SensorSetup = SensorSetup(),
    val loadedAt: Long,
) {
    /** A glucose value in the user's units, as text. */
    fun format(mgdl: Double): String =
        if (usingMgdl) mgdl.toInt().toString() else String.format(java.util.Locale.getDefault(), "%.1f", mgdl * Constants.MGDL_TO_MMOLL)

    val unitLabel: String get() = if (usingMgdl) "mg/dL" else "mmol/L"
}

/**
 * Fork: reads what the new home screen shows from xDrip's own state. Each part is read on its
 * own so one failure (a missing sensor, a busy database) can't blank the whole screen.
 * Touches the database: call off the main thread.
 */
object HomeRepository {

    private const val DAY = 86_400_000L

    fun load(context: Context): HomeSnapshot {
        val now = JoH.tsl()
        val usingMgdl = attempt(true) { Unitized.usingMgDl() }
        val (low, high) = targetMgdl(usingMgdl)
        val nav = attempt(emptyList()) { navActions(context) }
        val glucose = attempt(null) { glucoseNow() }
        // Fork: keep a "Fix connection" moving (catch up a missed alarm, finish once readings return)
        attempt(Unit) { SensorFix.tick(context, glucose?.timestamp ?: 0L) }
        return HomeSnapshot(
            glucose = glucose,
            chart = attempt(emptyList()) { chart(now - DAY) },
            usingMgdl = usingMgdl,
            lowMgdl = low,
            highMgdl = high,
            collector = attempt("") { DexCollectionType.getBestCollectorHardwareName() },
            transmitterId = attempt("") { Pref.getString("dex_txid", "") },
            sensor = attempt(SensorLife(false, 0, 0)) { sensorLife() },
            snooze = attempt(SnoozeState(0, 0, 0)) { snooze(context) },
            alertSounding = attempt(null) { alertSounding() },
            sensorActions = nav.filter { HomeFormat.navGroup(it.targetClass) == HomeFormat.NavGroup.SENSOR || (it.intent == null) },
            alertActions = nav.filter { HomeFormat.navGroup(it.targetClass) == HomeFormat.NavGroup.ALERTS },
            toolActions = nav.filter { HomeFormat.navGroup(it.targetClass) == HomeFormat.NavGroup.TOOLS },
            link = LinkStatus(
                bluetoothOn = attempt(null) { bluetoothOn(context) },
                collector = attempt(emptyList()) { collectorStatus() },
                nightscout = attempt(null) { uploadStatus() },
            ),
            setup = SetupState(
                usesBluetooth = attempt(false) { DexCollectionType.hasBluetooth() },
                bluetoothPermission = attempt(true) {
                    ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
                },
                backgroundAllowed = attempt(true) {
                    (context.getSystemService(Context.POWER_SERVICE) as PowerManager).isIgnoringBatteryOptimizations(context.packageName)
                },
            ),
            sensorSetup = attempt(SensorSetup()) { sensorSetup() },
            loadedAt = now,
        )
    }

    private fun sensorSetup(): SensorSetup {
        val method = Pref.getString("dex_collection_method", "")
        val fix = SensorFix.state()
        return SensorSetup(
            method = method,
            // while a fix has collection paused, the sensor is still a Dexcom one
            isDexcom = method == FixPlan.DEXCOM || (fix.active && method == FixPlan.DISABLED),
            pairingCode = Pref.getString("dex_txid", ""),
            allowRepair = Pref.getBooleanDefaultFalse("ob1_g5_allow_resetbond"),
            details = if (Ob1G5CollectionService.usingCollector()) HomeFormat.detailLines(Ob1G5CollectionService.megaStatus().orEmpty().map {
                Triple(it.name ?: "", it.value ?: "", level(it.highlight))
            }) else emptyList(),
            fix = fix,
        )
    }

    /** The user's low and high marks, in mg/dL. Shared with the reading notification and widget. */
    @JvmStatic
    fun targetMgdl(usingMgdl: Boolean = attempt(true) { Unitized.usingMgDl() }): Pair<Double, Double> {
        val toMgdl = if (usingMgdl) 1.0 else Constants.MMOLL_TO_MGDL
        val low = attempt(70.0) { JoH.tolerantParseDouble(Pref.getString("lowValue", "70"), 70.0) * toMgdl }
        val high = attempt(170.0) { JoH.tolerantParseDouble(Pref.getString("highValue", "170"), 170.0) * toMgdl }
        return low to high
    }

    private fun glucoseNow(): GlucoseNow? {
        val dg = BestGlucose.getDisplayGlucose() ?: return null
        if (dg.mgdl <= 0 || dg.timestamp <= 0) return null
        return GlucoseNow(
            text = dg.unitized,
            mgdl = dg.mgdl,
            arrow = dg.delta_arrow ?: "",
            delta = dg.unitized_delta_no_units ?: "",
            trendName = dg.delta_name ?: "",
            timestamp = dg.timestamp,
            stale = dg.isStale,
        )
    }

    private fun chart(since: Long): List<ChartPoint> =
        BgReading.latestForGraph(2000, since).orEmpty()
            .filter { it.calculated_value > 0 }
            .map { ChartPoint(it.timestamp, it.calculated_value) }
            .sortedBy { it.t }

    private fun sensorLife(): SensorLife {
        val days = SensorDays.get()
        if (days.isValid) {
            val start = days.start
            if (start > 0) return SensorLife(true, start, days.remainingSensorPeriodInMs)
        }
        val sensor = Sensor.currentSensor()
        return SensorLife(false, sensor?.started_at ?: 0L, 0L)
    }

    private fun snooze(context: Context): SnoozeState {
        val prefs = PreferenceManager.getDefaultSharedPreferences(context)
        return SnoozeState(
            prefs.getLong("alerts_disabled_until", 0),
            prefs.getLong("low_alerts_disabled_until", 0),
            prefs.getLong("high_alerts_disabled_until", 0),
        )
    }

    private fun alertSounding(): String? {
        if (!ActiveBgAlert.currentlyAlerting()) return null
        val active = ActiveBgAlert.getOnly() ?: return null
        return AlertType.get_alert(active.alert_uuid)?.name ?: "Glucose alert"
    }

    private fun navActions(context: Context): List<NavAction> {
        val builder = NavDrawerBuilder(context)
        val cannotCalibrate = context.getString(R.string.cannot_calibrate_right_now)
        return builder.nav_drawer_options.indices.map { i ->
            val label = builder.nav_drawer_options[i]
            val intent = builder.nav_drawer_intents.getOrNull(i)
            val target = intent?.component?.className?.substringAfterLast('.')
            if (label == cannotCalibrate) NavAction(label, null, target)  // shown, but can't be tapped
            else NavAction(label, intent, target)
        }.filter { it.intent == null || HomeFormat.navGroup(it.targetClass) != HomeFormat.NavGroup.HIDDEN }
    }

    private fun bluetoothOn(context: Context): Boolean? {
        val manager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? android.bluetooth.BluetoothManager
        return manager?.adapter?.isEnabled
    }

    /** The parts of xDrip's own Dexcom status page that say whether the link is healthy. */
    private fun collectorStatus(): List<StatusLine> {
        if (!Ob1G5CollectionService.usingCollector()) return emptyList()
        return HomeFormat.collectorLines(Ob1G5CollectionService.megaStatus().orEmpty().map {
            Triple(it.name ?: "", it.value ?: "", level(it.highlight))
        })
    }

    private fun level(h: StatusItem.Highlight?): HomeFormat.Level = when (h) {
        StatusItem.Highlight.GOOD -> HomeFormat.Level.GOOD
        StatusItem.Highlight.NOTICE -> HomeFormat.Level.NOTICE
        StatusItem.Highlight.BAD -> HomeFormat.Level.BAD
        StatusItem.Highlight.CRITICAL -> HomeFormat.Level.CRITICAL
        else -> HomeFormat.Level.NORMAL
    }

    private fun uploadStatus(): UploadStatus? {
        if (!Pref.getBooleanDefaultFalse("cloud_storage_api_enable")) return null
        return UploadStatus(
            lastSuccess = NightscoutUploader.last_success_time.coerceAtLeast(0),
            pending = UploaderQueue.getPendingCount(UploaderQueue.NIGHTSCOUT_RESTAPI),
            lastError = NightscoutUploader.last_exception,
            lastErrorAt = NightscoutUploader.last_exception_time.coerceAtLeast(0),
        )
    }

    private inline fun <T> attempt(fallback: T, block: () -> T): T = try {
        block()
    } catch (e: Exception) {
        android.util.Log.e("ModernHome", "Could not read part of the home screen", e)
        fallback
    }
}

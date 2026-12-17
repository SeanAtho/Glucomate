package com.eveningoutpost.dexdrip.glucomate.data

import com.eveningoutpost.dexdrip.glucomate.data.model.GlucoseReading
import com.eveningoutpost.dexdrip.glucomate.data.model.Injection
import com.eveningoutpost.dexdrip.glucomate.data.model.MealEntry
import com.eveningoutpost.dexdrip.models.BgReading
import com.eveningoutpost.dexdrip.models.Treatments

/**
 * Fork: GlucoMate's data, read from and written to xDrip's own database.
 *
 * As a separate app, GlucoMate received readings through xDrip's BgEstimate broadcast and kept
 * its own copy of every dose it logged. Inside xDrip it reads both directly instead:
 *
 * - The latest reading carries the values the broadcast carried (see BroadcastGlucose: the
 *   reading's calculated_value, BgReading.currentSlope() and slopeName()), converted and
 *   validated exactly as GlucoMate's XdripReceiver did, so dose suggestions see the same inputs.
 * - Doses and carbs are every treatment xDrip knows about, wherever it was logged (xDrip, a
 *   watch, Nightscout, GlucoMate), so insulin on board no longer misses doses logged elsewhere.
 *
 * Every function touches the database, so call them off the main thread.
 */
object XdripSource {

    private const val MGDL_PER_MMOL = 18.018
    private const val MAX_FUTURE_MS = 5 * 60_000L          // XdripReceiver rejected readings > 5 min ahead
    private const val MAX_TREATMENTS = 2_000
    private const val MAX_PLAUSIBLE_UNITS = 100.0   // no single bolus is larger
    private const val MAX_PLAUSIBLE_CARBS = 1_000.0 // matches the foods import limit
    private const val MAX_READINGS = 30_000                // 90 days of 5-minute readings is 25,920

    /** The newest reading, or null when there is none or it fails GlucoMate's validation. */
    fun latestReading(): GlucoseReading? {
        val bg = BgReading.last() ?: return null
        return toReading(bg, BgReading.currentSlope())
    }

    /** The newest [count] readings, newest first, as GlucoMate's getRecent(count) returned them. */
    fun recentReadings(count: Int): List<GlucoseReading> =
        BgReading.latestForGraph(count, 0L).orEmpty().mapNotNull { toReading(it, it.calculated_value_slope) }

    /** Readings since [since], oldest first (for export). */
    fun readingsSince(since: Long): List<GlucoseReading> =
        BgReading.latestForGraph(MAX_READINGS, since).orEmpty()
            .mapNotNull { toReading(it, it.calculated_value_slope) }
            .sortedBy { it.timestamp }

    /** Percentage of readings in 3.9 to 10.0 mmol/L over the last [hours], as GlucoMate computed it. */
    fun timeInRange(hours: Int): Double {
        val readings = readingsSince(System.currentTimeMillis() - hours * 3_600_000L)
        if (readings.isEmpty()) return 0.0
        return readings.count { it.valueMmol in 3.9..10.0 }.toDouble() / readings.size * 100
    }

    /**
     * Every insulin or carb treatment since [since], newest first, as GlucoMate injections.
     * A carbs-only treatment becomes a 0-unit injection with carbs, as GlucoMate logged them.
     */
    fun injectionsSince(since: Long): List<Injection> =
        treatmentsSince(since)
            // Fork (SEC-001): another app or Nightscout can store a treatment with negative or
            // absurd values; those must never reach the dose maths.
            .filter { isPlausible(it.insulin, it.carbs) }
            .map {
                Injection(
                    id = it.uuid ?: "xdrip-${it.timestamp}",
                    units = it.insulin,
                    timestamp = it.timestamp,
                    note = it.notes ?: "",
                    carbsWithBolus = it.carbs,
                    syncedToXdrip = true,
                )
            }

    /** Every carb treatment since [since], newest first, as GlucoMate meals. */
    fun mealsSince(since: Long): List<MealEntry> =
        treatmentsSince(since)
            .filter { it.carbs > 0 }
            .map {
                MealEntry(
                    id = it.uuid ?: "xdrip-${it.timestamp}",
                    totalCarbs = it.carbs,
                    timestamp = it.timestamp,
                    items = it.notes ?: "",
                    syncedToXdrip = true,
                )
            }

    /**
     * Log a treatment in xDrip. This is the same call xDrip's Broadcast Service API made when
     * GlucoMate sent add_treatment, so the result in xDrip (graph, upload, sync) is unchanged.
     */
    fun addTreatment(insulin: Double, carbs: Double, timestamp: Long) {
        Treatments.create(carbs, insulin, timestamp)
    }

    // Fork (SEC-002): newest first, so a flood of old entries can't push recent insulin out of
    // the limit (latestForGraph returns the *oldest* rows of the window).
    private fun treatmentsSince(since: Long): List<Treatments> =
        Treatments.newestFirst(MAX_TREATMENTS, since, System.currentTimeMillis() + MAX_FUTURE_MS)
            .orEmpty()
            .sortedByDescending { it.timestamp }

    /** A treatment GlucoMate can use: insulin or carbs present, none negative, none absurd. */
    @JvmStatic
    fun isPlausible(insulin: Double, carbs: Double): Boolean =
        insulin.isFinite() && carbs.isFinite() && insulin >= 0 && carbs >= 0 &&
            insulin <= MAX_PLAUSIBLE_UNITS && carbs <= MAX_PLAUSIBLE_CARBS && (insulin > 0 || carbs > 0)

    /** XdripReceiver's conversion and validation, applied to a reading from xDrip's database. */
    private fun toReading(bg: BgReading, slopeMgdlPerMs: Double): GlucoseReading? {
        val mgdl = bg.calculated_value
        if (mgdl <= 0) return null
        val mmol = (mgdl / MGDL_PER_MMOL * 10).toLong() / 10.0
        if (!GlucoseReading.isValid(mmol)) return null
        val now = System.currentTimeMillis()
        val timestamp = if (bg.timestamp <= 0) now else bg.timestamp
        if (timestamp > now + MAX_FUTURE_MS) return null
        return GlucoseReading(
            valueMgDl = mgdl,
            valueMmol = mmol,
            slope = slopeMgdlPerMs * 60_000.0 / MGDL_PER_MMOL,   // mg/dL per ms -> mmol/L per min
            slopeName = if (bg.hide_slope) "9" else (bg.slopeName() ?: "Flat"),
            timestamp = timestamp,
            receivedAt = now,
            sensorBattery = -1,
            source = "xdrip",
        )
    }
}

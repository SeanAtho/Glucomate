package com.eveningoutpost.dexdrip.modernhome

import kotlin.math.roundToInt

/**
 * Fork: the rules behind the new home screen's wording and colours, kept free of Android so
 * they can be unit tested. Everything here is presentation: no glucose maths.
 */
object HomeFormat {

    /** International consensus thresholds for urgent low and very high, in mg/dL. */
    const val URGENT_LOW_MGDL = 54.0
    const val VERY_HIGH_MGDL = 250.0

    enum class Range { URGENT_LOW, LOW, IN_RANGE, HIGH, VERY_HIGH }

    /**
     * Where a reading sits, using the user's own low and high marks (xDrip treats a value equal
     * to a mark as outside the range, as BestGlucose.isLow/isHigh do) and the consensus urgent
     * low and very high limits.
     */
    fun range(mgdl: Double, lowMgdl: Double, highMgdl: Double): Range = when {
        mgdl < URGENT_LOW_MGDL -> Range.URGENT_LOW
        mgdl <= lowMgdl -> Range.LOW
        mgdl >= VERY_HIGH_MGDL && VERY_HIGH_MGDL > highMgdl -> Range.VERY_HIGH
        mgdl >= highMgdl -> Range.HIGH
        else -> Range.IN_RANGE
    }

    fun rangeLabel(range: Range): String = when (range) {
        Range.URGENT_LOW -> "Urgent low"
        Range.LOW -> "Low"
        Range.IN_RANGE -> "In range"
        Range.HIGH -> "High"
        Range.VERY_HIGH -> "Very high"
    }

    enum class Freshness { FRESH, LATE, STALE, NONE }

    /**
     * How current the latest reading is: a 5-minute sensor is fresh up to 7 minutes, late after
     * one missed reading, and stale after 15 minutes (when GlucoMate also stops suggesting doses).
     */
    fun freshness(ageMs: Long?): Freshness = when {
        ageMs == null || ageMs < 0 -> Freshness.NONE
        ageMs <= 7 * MINUTE -> Freshness.FRESH
        ageMs <= 15 * MINUTE -> Freshness.LATE
        else -> Freshness.STALE
    }

    /** "just now", "4 min ago", "1 h 5 min ago", "3 d ago". */
    fun ago(ageMs: Long): String {
        val minutes = (ageMs / MINUTE).coerceAtLeast(0)
        return when {
            minutes < 1 -> "just now"
            minutes < 60 -> "$minutes min ago"
            minutes < 24 * 60 -> "${minutes / 60} h" + (if (minutes % 60 > 0) " ${minutes % 60} min" else "") + " ago"
            else -> "${minutes / (24 * 60)} d ago"
        }
    }

    /** A length of time, two units at most: "6d 4h", "3h 20m", "12m". */
    fun duration(ms: Long): String {
        val minutes = (ms / MINUTE).coerceAtLeast(0)
        val days = minutes / (24 * 60)
        val hours = (minutes % (24 * 60)) / 60
        val mins = minutes % 60
        return when {
            days > 0 -> "${days}d ${hours}h"
            hours > 0 -> "${hours}h ${mins}m"
            else -> "${mins}m"
        }
    }

    /** Share of a sensor's life already used, 0 to 1. */
    fun lifeUsed(elapsedMs: Long, remainingMs: Long): Float {
        val total = elapsedMs + remainingMs
        if (total <= 0) return 0f
        return (elapsedMs.toFloat() / total).coerceIn(0f, 1f)
    }

    /** Whole-number percentage of [valuesMgdl] strictly between the low and high marks. */
    fun timeInRangePercent(valuesMgdl: List<Double>, lowMgdl: Double, highMgdl: Double): Int? {
        if (valuesMgdl.isEmpty()) return null
        val inRange = valuesMgdl.count { it > lowMgdl && it < highMgdl }
        return (inRange * 100.0 / valuesMgdl.size).roundToInt()
    }

    /** Which tab an entry from xDrip's navigation menu belongs to, by its target screen. */
    enum class NavGroup { SENSOR, ALERTS, TOOLS, HIDDEN }

    fun navGroup(targetClassSimpleName: String?): NavGroup = when (targetClassSimpleName) {
        "CalibrationGraph", "AddCalibration", "CalibrationOverride", "DoubleCalibrationActivity",
        "StopSensor", "StartNewSensor", "BluetoothScan", "MegaStatus" -> NavGroup.SENSOR
        "AlertList", "SnoozeActivity" -> NavGroup.ALERTS
        "BgReadingTable", "CalibrationDataTable", "NoteSearch", "StatsActivity", "BGHistory" -> NavGroup.TOOLS
        else -> NavGroup.HIDDEN // Home and Settings have their own places
    }

    /** True for menu entries that calibrate, so Today can offer them as a quick action. */
    fun isCalibration(targetClassSimpleName: String?): Boolean =
        targetClassSimpleName in setOf("AddCalibration", "CalibrationOverride", "DoubleCalibrationActivity")

    /** Health of one status line, matching xDrip's status page highlights. */
    enum class Level { GOOD, NORMAL, NOTICE, BAD, CRITICAL }

    // Lines from xDrip's Dexcom status page worth showing, with plainer names. The page's own
    // names are fixed English strings in Ob1G5CollectionService.megaStatus().
    private val COLLECTOR_LABELS = mapOf(
        "Hunting Transmitter" to "Searching for transmitter",
        "Turn Sound On!" to "Turn sound on",
        "Hard Reset" to "Hard reset",
        "Phone Service State" to "Collector",
        "Bluetooth Link" to "Bluetooth link",
        "Last Connected" to "Last connected",
        "Time scanning" to "Time scanning",
        "Scan Error" to "Scan error",
        "Sensor Status" to "Sensor status",
        "Brain State" to "Connection step",
        "Buggy handset" to "Phone workaround",
    )

    // Values from the status page that are too long for a row, in plainer words.
    private val COLLECTOR_VALUES = mapOf(
        "Turn Sound On!" to "Needed to notice the pairing request",
    )

    /** Every line of xDrip's Dexcom status page (blank separators dropped), with plainer names and values. */
    fun detailLines(items: List<Triple<String, String, Level>>): List<StatusLine> =
        items.filter { it.first.isNotBlank() }.map { (name, value, level) ->
            val n = name.trim()
            StatusLine(COLLECTOR_LABELS[n] ?: n, COLLECTOR_VALUES[n] ?: plainCollectorValue(value), level)
        }

    /**
     * Picks the connection lines from xDrip's Dexcom status page (name, value, level), in the
     * page's order. The connection step is only shown when xDrip flags it (repeated errors).
     */
    fun collectorLines(items: List<Triple<String, String, Level>>): List<StatusLine> =
        items.mapNotNull { (name, value, level) ->
            val label = COLLECTOR_LABELS[name.trim()] ?: return@mapNotNull null
            if (name.trim() == "Brain State" && level == Level.NORMAL) return@mapNotNull null
            StatusLine(label, COLLECTOR_VALUES[name.trim()] ?: plainCollectorValue(value), level)
        }

    // Collector step names (Ob1G5CollectionService.STATE) in plainer words.
    private val COLLECTOR_STEPS = mapOf(
        "Deep Sleeping" to "Waiting to retry",
        "Sleeping" to "Waiting for the next reading",
        "Waiting connect" to "Waiting to connect",
        "Checking Auth" to "Checking the code",
    )

    /**
     * A status value in plainer words. "Mismatch - wait" is the G7 handshake failing: the sensor's
     * answer doesn't fit the 4-digit code, so either the code is wrong or the phone found an old
     * sensor nearby. "Deep Sleeping Errors: 3" becomes "Waiting to retry (3 failed tries)".
     */
    fun plainCollectorValue(value: String): String {
        val v = value.trim()
        if (v.startsWith("Mismatch")) return "Code doesn't match. Check it, and move old sensors away"
        val m = Regex("""^(.*?)\s*Errors:\s*(\d+)$""").find(v)
        val step = m?.groupValues?.get(1) ?: v
        val errors = m?.groupValues?.get(2)?.toIntOrNull() ?: 0
        val plain = COLLECTOR_STEPS[step] ?: step
        return if (errors > 0) "$plain ($errors failed ${if (errors == 1) "try" else "tries"})" else plain
    }

    /**
     * How worrying the Nightscout queue is. Some items waiting between upload runs is normal;
     * items waiting with no upload for 15 minutes is not.
     * @param sinceSuccessMs time since the last successful upload, null if none since xDrip started
     */
    fun uploadLevel(pending: Int, sinceSuccessMs: Long?, errorSinceSuccess: Boolean): Level = when {
        pending <= 0 -> Level.GOOD
        sinceSuccessMs != null && sinceSuccessMs <= 15 * MINUTE -> Level.NORMAL
        errorSinceSuccess -> Level.BAD
        else -> Level.NOTICE
    }

    /** Things a new or broken setup is missing, shown as a card at the top of Today. */
    enum class SetupItem { BLUETOOTH_OFF, BLUETOOTH_PERMISSION, BACKGROUND, FIRST_READING }

    /**
     * What to ask for, most urgent first. Bluetooth items only when the data source uses
     * Bluetooth; [bluetoothOn] null means it couldn't be read, so don't nag.
     */
    fun setupItems(usesBluetooth: Boolean, bluetoothOn: Boolean?, bluetoothPermission: Boolean,
                   backgroundAllowed: Boolean, hasReading: Boolean): List<SetupItem> = buildList {
        if (usesBluetooth && bluetoothOn == false) add(SetupItem.BLUETOOTH_OFF)
        if (usesBluetooth && !bluetoothPermission) add(SetupItem.BLUETOOTH_PERMISSION)
        if (!backgroundAllowed) add(SetupItem.BACKGROUND)
        if (!hasReading) add(SetupItem.FIRST_READING)
    }

    private const val MINUTE = 60_000L

    /** "Target 3.9–10.0 mmol/L", with no line break possible inside the unit or the range. */
    fun targetText(low: String, high: String, unit: String): String =
        "Target $low\u2013$high\u00A0" + unit.replace("/", "\u2060/\u2060")

    // ----- motion -----

    /** Which way a new reading moved: 1 up, -1 down, 0 the same. Decides the slide direction. */
    fun direction(oldMgdl: Double, newMgdl: Double): Int = when {
        newMgdl > oldMgdl -> 1
        newMgdl < oldMgdl -> -1
        else -> 0
    }

    /** A trend arrow drawn as one glyph turned to its angle: 0° points right, positive is clockwise. */
    data class ArrowTurn(val glyph: String, val degrees: Float)

    /**
     * xDrip's trend arrows as one turning arrow (single or double); null for anything else.
     * xDrip adds a text-style marker (U+FE0E) after each arrow, so that is ignored.
     */
    fun arrowTurn(arrow: String): ArrowTurn? = when (arrow.replace("\uFE0E", "").replace("\uFE0F", "").trim()) {
        "\u21C8" -> ArrowTurn("\u21C9", -90f) // ⇈ double up
        "\u2191" -> ArrowTurn("\u2192", -90f) // ↑
        "\u2197" -> ArrowTurn("\u2192", -45f) // ↗
        "\u2192" -> ArrowTurn("\u2192", 0f)   // →
        "\u2198" -> ArrowTurn("\u2192", 45f)  // ↘
        "\u2193" -> ArrowTurn("\u2192", 90f)  // ↓
        "\u21CA" -> ArrowTurn("\u21C9", 90f)  // ⇊ double down
        else -> null
    }

    /** Index of the time in [times] (oldest first) nearest to [t], or null if there are none. */
    fun nearestIndex(times: List<Long>, t: Long): Int? {
        if (times.isEmpty()) return null
        var lo = 0
        var hi = times.size - 1
        while (lo < hi) {
            val mid = (lo + hi) / 2
            if (times[mid] < t) lo = mid + 1 else hi = mid
        }
        // lo is the first time >= t (or the last); the one before may be nearer
        return if (lo > 0 && t - times[lo - 1] <= times[lo] - t) lo - 1 else lo
    }
}

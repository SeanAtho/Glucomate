package com.eveningoutpost.dexdrip.glucomate.domain

/**
 * Fork (security review SEC-008): the dose screen's manual BG override. GlucoMate works in
 * mmol/L, and a typed value is treated as fresh with no trend, so only a plausible mmol/L value
 * is used. "120" (mg/dL habit) or "65" (meaning 6.5) would otherwise drive a large correction.
 */
object ManualBg {
    const val MIN_MMOL = 1.0
    const val MAX_MMOL = 33.3
    /** Farther than this from a fresh sensor reading, a typed value is likely a slip ("25" for 2.5). */
    const val MAX_SENSOR_GAP = 5.0

    /**
     * The value to dose from, or null if the text is empty, not a plausible mmol/L reading, or
     * far from [sensorMmol] (pass the sensor's value only when its reading is fresh).
     */
    fun parse(text: String, sensorMmol: Double? = null): Double? {
        val v = text.trim().replace(',', '.').toDoubleOrNull() ?: return null
        if (!v.isFinite() || v !in MIN_MMOL..MAX_MMOL) return null
        if (sensorMmol != null && kotlin.math.abs(v - sensorMmol) > MAX_SENSOR_GAP) return null
        return v
    }

    /** Why the typed text can't be used, or null when it's empty or fine. */
    fun problem(text: String, sensorMmol: Double? = null): String? {
        val t = text.trim()
        if (t.isEmpty()) return null
        val v = t.replace(',', '.').toDoubleOrNull() ?: return "Not a number"
        return when {
            !v.isFinite() || v < MIN_MMOL -> "Enter mmol/L between 1.0 and 33.3"
            v > MAX_MMOL -> "Looks like mg/dL — enter mmol/L (e.g. 6.5)"
            sensorMmol != null && kotlin.math.abs(v - sensorMmol) > MAX_SENSOR_GAP ->
                "More than 5 mmol/L from your sensor (${"%.1f".format(sensorMmol)}) — check the number"
            else -> null
        }
    }

    /** The sensor's value when its reading is under 15 minutes old, for the checks above. */
    fun freshSensor(valueMmol: Double?, timestamp: Long?, now: Long = System.currentTimeMillis()): Double? =
        if (valueMmol != null && timestamp != null && now - timestamp in 0..15 * 60_000L) valueMmol else null
}

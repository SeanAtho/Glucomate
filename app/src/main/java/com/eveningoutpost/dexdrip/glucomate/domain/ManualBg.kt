package com.eveningoutpost.dexdrip.glucomate.domain

import kotlin.math.abs

/**
 * Fork (security review SEC-008): the dose screen's manual BG override. GlucoMate works in
 * mmol/L, and a typed value is treated as fresh with no trend, so:
 *  - an impossible value is refused outright ("120" in mg/dL, "abc", "0.5");
 *  - a likely slip needs a second tap to use: a whole number of 10 or more ("25" meant as 2.5),
 *    or a value more than 5 mmol/L from a sensor reading under 15 minutes old. The second tap
 *    is there because a failing or compressed sensor can be badly wrong, and a fingerstick must
 *    still be usable then.
 */
object ManualBg {
    const val MIN_MMOL = 1.0
    const val MAX_MMOL = 33.3
    /** Farther than this from a fresh sensor reading, a typed value needs confirming. */
    const val MAX_SENSOR_GAP = 5.0
    /** A whole number at or above this needs confirming ("25" for 2.5). */
    const val WHOLE_NUMBER_CHECK = 10.0

    sealed class Check {
        object Empty : Check()
        data class Ok(val mmol: Double) : Check()
        data class Confirm(val mmol: Double, val reason: String) : Check()
        data class Refused(val reason: String) : Check()
    }

    fun check(text: String, sensorMmol: Double? = null): Check {
        val t = text.trim()
        if (t.isEmpty()) return Check.Empty
        val v = t.replace(',', '.').toDoubleOrNull() ?: return Check.Refused("Not a number")
        if (!v.isFinite() || v < MIN_MMOL) return Check.Refused("Enter mmol/L between 1.0 and 33.3")
        if (v > MAX_MMOL) return Check.Refused("Looks like mg/dL — enter mmol/L (e.g. 6.5)")
        if (sensorMmol != null && abs(v - sensorMmol) > MAX_SENSOR_GAP) {
            return Check.Confirm(v, "More than 5 mmol/L from your sensor (${"%.1f".format(sensorMmol)}) — check the number")
        }
        val whole = !t.contains('.') && !t.contains(',')
        if (whole && v >= WHOLE_NUMBER_CHECK) {
            return Check.Confirm(v, "Did you mean ${"%.1f".format(v / 10)}? Check the decimal point")
        }
        return Check.Ok(v)
    }

    /** The value to dose from: an OK value, or one needing confirmation once [confirmed]. */
    fun parse(text: String, sensorMmol: Double? = null, confirmed: Boolean = false): Double? =
        when (val c = check(text, sensorMmol)) {
            is Check.Ok -> c.mmol
            is Check.Confirm -> if (confirmed) c.mmol else null
            else -> null
        }

    /** Why the typed text can't be used as it is, or null when it's empty or fine. */
    fun problem(text: String, sensorMmol: Double? = null): String? =
        when (val c = check(text, sensorMmol)) {
            is Check.Confirm -> c.reason
            is Check.Refused -> c.reason
            else -> null
        }

    /** The sensor's value when its reading is under 15 minutes old (or up to 5 ahead), for the checks above. */
    fun freshSensor(valueMmol: Double?, timestamp: Long?, now: Long = System.currentTimeMillis()): Double? =
        if (valueMmol != null && timestamp != null && now - timestamp in -5 * 60_000L..15 * 60_000L) valueMmol else null
}

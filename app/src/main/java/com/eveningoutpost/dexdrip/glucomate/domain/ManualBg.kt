package com.eveningoutpost.dexdrip.glucomate.domain

/**
 * Fork (security review SEC-008): the dose screen's manual BG override. GlucoMate works in
 * mmol/L, and a typed value is treated as fresh with no trend, so only a plausible mmol/L value
 * is used. "120" (mg/dL habit) or "65" (meaning 6.5) would otherwise drive a large correction.
 */
object ManualBg {
    const val MIN_MMOL = 1.0
    const val MAX_MMOL = 33.3

    /** The value to dose from, or null if the text is empty or not a plausible mmol/L reading. */
    fun parse(text: String): Double? {
        val v = text.trim().replace(',', '.').toDoubleOrNull() ?: return null
        return if (v.isFinite() && v in MIN_MMOL..MAX_MMOL) v else null
    }

    /** Why the typed text can't be used, or null when it's empty or fine. */
    fun problem(text: String): String? {
        val t = text.trim()
        if (t.isEmpty()) return null
        val v = t.replace(',', '.').toDoubleOrNull() ?: return "Not a number"
        return when {
            !v.isFinite() || v < MIN_MMOL -> "Enter mmol/L between 1.0 and 33.3"
            v > MAX_MMOL -> "Looks like mg/dL — enter mmol/L (e.g. 6.5)"
            else -> null
        }
    }
}

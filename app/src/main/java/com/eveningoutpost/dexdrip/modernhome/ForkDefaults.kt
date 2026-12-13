package com.eveningoutpost.dexdrip.modernhome

import android.util.Log
import com.eveningoutpost.dexdrip.utilitymodels.Pref
import com.eveningoutpost.dexdrip.utils.Preferences

/**
 * Fork: Australian defaults. xDrip ships in mg/dL with a 70–170 mg/dL range. This fork is for
 * Australia, so once (at app start, after xDrip writes its defaults) it switches to mmol/L with a
 * 3.9–10.0 mmol/L target, but only if units and range are still exactly xDrip's factory values,
 * so a deliberate choice is never overridden. Switching units afterwards in settings works as before.
 */
object ForkDefaults {

    private const val TAG = "ForkDefaults"
    private const val DONE = "fork_australian_units_done"

    const val AU_HIGH = "10.0"
    const val AU_LOW = "3.9"

    /** True when units and the target range are still xDrip's American factory defaults. */
    fun isFactoryUsDefault(units: String?, high: String?, low: String?): Boolean =
        (units ?: "mgdl") == "mgdl" &&
            (high ?: "170").trim().toDoubleOrNull() == 170.0 &&
            (low ?: "70").trim().toDoubleOrNull() == 70.0

    @JvmStatic
    fun applyAustralianUnitsOnce() {
        try {
            if (Pref.getBooleanDefaultFalse(DONE)) return
            Pref.setBoolean(DONE, true)
            if (!isFactoryUsDefault(Pref.getString("units", "mgdl"), Pref.getString("highValue", "170"), Pref.getString("lowValue", "70"))) return
            // xDrip's own conversion, as when units are switched in settings: the range, the
            // persistent-high and forecast-low thresholds, insulin sensitivity, target and profile
            Preferences.handleUnitsChange(null, "mmol", null)
            Pref.setString("units", "mmol")
            Pref.setString("highValue", AU_HIGH)
            Pref.setString("lowValue", AU_LOW)
            Log.i(TAG, "Switched to mmol/L with a $AU_LOW–$AU_HIGH target")
        } catch (e: Exception) {
            Log.e(TAG, "Could not apply Australian units", e)
        }
    }
}

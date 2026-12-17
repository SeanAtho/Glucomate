package com.eveningoutpost.dexdrip.models

/** Fork (security review SEC-001): no single real bolus or meal is larger than these. */
object TreatmentLimits {
    const val MAX_INSULIN = 100.0
    const val MAX_CARBS = 1000.0
}

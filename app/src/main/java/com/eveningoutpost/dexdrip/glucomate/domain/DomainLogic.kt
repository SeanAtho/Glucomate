package com.eveningoutpost.dexdrip.glucomate.domain
import com.eveningoutpost.dexdrip.glucomate.data.model.Injection
import com.eveningoutpost.dexdrip.glucomate.data.model.UserSettings

object IOBCalculator {
    fun iobFraction(mins: Double, diaH: Double): Double {
        val dia = diaH * 60; if (mins <= 0) return 1.0; if (mins >= dia) return 0.0
        val x = mins / dia; return (1.0 - x * x * (3.0 - 2.0 * x)).coerceIn(0.0, 1.0)
    }
    fun calculateIOB(injections: List<Injection>, diaH: Double): Double {
        val now = System.currentTimeMillis(); val diaMs = (diaH * 3600000).toLong()
        // Fork (security review SEC-001): only real, positive insulin counts, and IOB is never
        // negative — a negative IOB would *raise* the suggested dose.
        return injections.filter { now - it.timestamp in 0 until diaMs && it.units.isFinite() && it.units > 0 }
            .sumOf { it.units * iobFraction((now - it.timestamp) / 60000.0, diaH) }
            .let { (it * 100).toLong() / 100.0 }
            .coerceAtLeast(0.0)
    }
    fun remainingForInjection(inj: Injection, diaH: Double): Double =
        inj.units * iobFraction((System.currentTimeMillis() - inj.timestamp) / 60000.0, diaH)
}

data class SafetyResult(
    val blocks: List<SafetyAlert>, val warnings: List<SafetyAlert>,
    val adjustedCarbDose: Double, val adjustedCorrDose: Double,
    // Post-IOB applied amounts so the UI breakdown reconciles with totalDose:
    //   adjustedCarbDose + adjustedCorrDose - iobUsed == carbAfterIOB + corrAfterIOB (pre-cap)
    val carbAfterIOB: Double, val corrAfterIOB: Double, val iobUsed: Double,
    val totalDose: Double, val requiresConfirmation: Boolean,
    val isBlocked: Boolean, val isCapped: Boolean
)
data class SafetyAlert(val id: String, val severity: AlertSeverity, val title: String, val message: String)
enum class AlertSeverity { BLOCK, WARNING, INFO }

object SafetyEngine {
    const val URGENT_LOW = 3.0; const val LOW_THRESHOLD = 3.9; const val HYPER_THRESHOLD = 13.9
    const val STALE_MINUTES = 15; const val RAPID_DROP_RATE = -0.11; const val RAPID_RISE_RATE = 0.17
    const val MAX_IOB = 20.0; const val CONFIRMATION_THRESHOLD = 8.0

    fun evaluate(currentBG: Double, bgRate: Double, iob: Double, rawCarbDose: Double,
                 rawCorrDose: Double, dataAgeMinutes: Int, settings: UserSettings): SafetyResult {
        val blocks = mutableListOf<SafetyAlert>(); val warnings = mutableListOf<SafetyAlert>()
        var aC = rawCarbDose; var aR = rawCorrDose
        if (dataAgeMinutes > STALE_MINUTES) blocks.add(SafetyAlert("stale", AlertSeverity.BLOCK, "Stale data", "Last reading ${dataAgeMinutes}min ago."))
        if (currentBG < URGENT_LOW) blocks.add(SafetyAlert("ulo", AlertSeverity.BLOCK, "URGENT LOW — no insulin", "${currentBG} mmol/L. Treat with 15g fast carbs NOW."))
        if (iob >= MAX_IOB) blocks.add(SafetyAlert("iob", AlertSeverity.BLOCK, "Max IOB", "${"%.1f".format(iob)}u active > ${MAX_IOB}u."))
        if (currentBG >= URGENT_LOW && currentBG < LOW_THRESHOLD) { warnings.add(SafetyAlert("lo", AlertSeverity.WARNING, "Low BG", "${currentBG} mmol/L. Dose halved.")); aC *= 0.5; aR = 0.0 }
        if (bgRate < RAPID_DROP_RATE && currentBG < 8.3) { val r = (kotlin.math.abs(bgRate) / 0.11 * 0.15).coerceAtMost(0.5); warnings.add(SafetyAlert("drop", AlertSeverity.WARNING, "Dropping fast", "Dose reduced ${(r*100).toInt()}%.")); aC *= (1-r); aR = 0.0 }
        if (bgRate > RAPID_RISE_RATE) warnings.add(SafetyAlert("rise", AlertSeverity.INFO, "Rising fast", "Correction uses predicted BG. Monitor closely."))
        if (currentBG > HYPER_THRESHOLD) warnings.add(SafetyAlert("hi", AlertSeverity.INFO, "Very high", "${currentBG} mmol/L. Check ketones."))
        if (aR > settings.maxCorrection) { warnings.add(SafetyAlert("mc", AlertSeverity.INFO, "Correction capped", "At ${settings.maxCorrection}u.")); aR = settings.maxCorrection }

        // IOB subtraction — critical logic:
        // IOB offsets CORRECTION first (since that insulin is already working on your BG).
        // Remaining IOB can then reduce carb dose, but only partially —
        // you still need coverage for the food you're eating.
        //
        // Example: BG=3.5, IOB=5u, carbs=40g (carb dose=2.0u after halving, corr=0.0u)
        //   OLD (wrong): total = (2.0 + 0.0 - 5.0) = 0.0 → no insulin for 40g carbs!
        //   NEW (correct): IOB absorbs correction (0.0u) → 5.0u remaining IOB
        //                  remaining IOB can reduce carb dose by at most 50%
        //                  total = 2.0 * 0.5 = 1.0u → still covers half the carbs
        // Fork (SEC-001): IOB may only reduce a dose, never add to it.
        var remainingIOB = if (iob.isFinite()) iob.coerceAtLeast(0.0) else 0.0
        // Step 1: IOB offsets correction completely
        val corrAfterIOB = (aR - remainingIOB).coerceAtLeast(0.0)
        remainingIOB = (remainingIOB - aR).coerceAtLeast(0.0)
        // Step 2: remaining IOB can reduce carb dose by up to 50%
        // (never fully eliminate carb coverage — that food IS being absorbed)
        val maxCarbReduction = aC * 0.5
        val carbReduction = remainingIOB.coerceAtMost(maxCarbReduction)
        val carbAfterIOB = aC - carbReduction
        // Actual IOB applied = amount used against correction + amount used against carbs.
        val iobUsed = ((aR - corrAfterIOB) + carbReduction).coerceAtLeast(0.0)

        // Fork (SEC-001): the total can never exceed the carb and correction doses before IOB.
        var tot = (carbAfterIOB + corrAfterIOB).coerceIn(0.0, (aC + aR).coerceAtLeast(0.0)); var capped = false
        if (tot > settings.maxBolus) { warnings.add(SafetyAlert("mb", AlertSeverity.WARNING, "Max bolus", "Capped at ${settings.maxBolus}u.")); tot = settings.maxBolus; capped = true }
        if (blocks.isNotEmpty()) tot = 0.0
        return SafetyResult(blocks, warnings, aC, aR, carbAfterIOB, corrAfterIOB, iobUsed, tot, tot >= CONFIRMATION_THRESHOLD && blocks.isEmpty(), blocks.isNotEmpty(), capped)
    }
}

object DoseCalculator {
    /**
     * Prediction window in minutes for trend-based correction.
     *
     * 15 minutes = one Dexcom G6 reading interval.
     * This is the standard conservative window used by most
     * bolus calculators (AAPS uses 15, Loop uses 15-30).
     *
     * Too short: doesn't account for momentum.
     * Too long: prediction becomes unreliable.
     */
    const val PREDICTION_WINDOW_MIN = 15.0

    data class DoseResult(
        val rawCarbDose: Double,
        val rawCorrDose: Double,
        val safety: SafetyResult,
        val iob: Double,
        val totalCarbs: Int,
        val currentBG: Double,
        val predictedBG: Double,  // where BG will be in PREDICTION_WINDOW_MIN
        val bgRate: Double,       // mmol/L per minute
        val usedPrediction: Boolean,  // false if slope was 0 or data stale
    )

    /**
     * Calculate dose with trend-aware correction.
     *
     * CORRECTION LOGIC:
     * 1. If we have a valid slope (non-zero, non-stale):
     *    - predictedBG = currentBG + (slope × 15 minutes)
     *    - Correction = (predictedBG - target) / ISF
     *    - This means: falling BG → less correction, rising BG → more correction
     *
     * 2. If slope is 0 or data is stale:
     *    - predictedBG = currentBG (no adjustment)
     *    - Falls back to standard correction
     *
     * SAFETY: urgent low, low BG, and IOB checks still use CURRENT BG.
     * Prediction is only used for the correction component.
     *
     * EXAMPLES (target=6.0, ISF=2.8):
     *   BG=12.0, slope=-0.15 mmol/L/min → predicted=9.75 → correction=1.3u (not 2.1u)
     *   BG=8.0,  slope=+0.15 mmol/L/min → predicted=10.25 → correction=1.5u (not 0.7u)
     *   BG=12.0, slope=0.0 (Flat)        → predicted=12.0  → correction=2.1u (unchanged)
     *   BG=5.0,  slope=-0.10 mmol/L/min → predicted=3.5   → correction=0 (below target)
     */
    fun calculate(totalCarbs: Int, currentBG: Double, bgRate: Double, injections: List<Injection>, dataAgeMinutes: Int, settings: UserSettings): DoseResult {
        val activeICR = settings.activeICR()
        val activeISF = settings.activeISF()
        val rawCarb = if (activeICR > 0) totalCarbs / activeICR else 0.0

        // Determine if we can trust the slope for prediction
        val hasTrend = bgRate != 0.0 && dataAgeMinutes <= SafetyEngine.STALE_MINUTES
        val usePrediction = hasTrend && currentBG > SafetyEngine.URGENT_LOW

        // Calculate predicted BG
        val predictedBG = if (usePrediction) {
            (currentBG + bgRate * PREDICTION_WINDOW_MIN).coerceAtLeast(2.0)
        } else {
            currentBG
        }

        // Correction uses PREDICTED BG, not current
        // This is the core of trend-aware dosing
        val bgForCorrection = predictedBG
        val rawCorr = if (bgForCorrection > settings.targetBG && activeISF > 0) {
            (bgForCorrection - settings.targetBG) / activeISF
        } else {
            0.0
        }

        val iob = IOBCalculator.calculateIOB(injections, settings.diaHours)

        // Safety engine still uses CURRENT BG for safety thresholds
        // (don't want to miss an urgent low because prediction says you'll be fine later)
        val safety = SafetyEngine.evaluate(currentBG, bgRate, iob, rawCarb, rawCorr, dataAgeMinutes, settings)

        return DoseResult(rawCarb, rawCorr, safety, iob, totalCarbs, currentBG, predictedBG, bgRate, usePrediction)
    }
}

package com.eveningoutpost.dexdrip.glucomate.domain

import com.eveningoutpost.dexdrip.glucomate.data.XdripSource
import com.eveningoutpost.dexdrip.glucomate.data.model.Injection
import com.eveningoutpost.dexdrip.glucomate.data.model.UserSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Fork (security review SEC-001, SEC-008): insulin-on-board can only ever reduce a suggested
 * dose, impossible treatments never reach the maths, and a manual BG must be plausible mmol/L.
 */
class DoseSafetyTest {

    private val s = UserSettings()
    private val now get() = System.currentTimeMillis()

    // ----- negative insulin can't raise the dose -----

    @Test fun `negative insulin does not count as insulin on board`() {
        val iob = IOBCalculator.calculateIOB(listOf(Injection("bad", -15.0, now - 60_000, "")), 4.0)
        assertEquals(0.0, iob, 0.0001)
    }

    @Test fun `insulin on board is never negative`() {
        val iob = IOBCalculator.calculateIOB(listOf(
            Injection("real", 2.0, now - 60_000, ""), Injection("bad", -15.0, now - 60_000, "")), 4.0)
        assertTrue("was $iob", iob > 1.9 && iob <= 2.0)
    }

    @Test fun `a negative IOB handed to the safety engine adds nothing`() {
        // BG at target, no food: nothing to give, whatever IOB says
        val r = SafetyEngine.evaluate(6.0, 0.0, -15.0, 0.0, 0.0, 3, s)
        assertEquals(0.0, r.totalDose, 0.0001)
    }

    @Test fun `the total never exceeds the carb and correction doses`() {
        val r = SafetyEngine.evaluate(9.0, 0.0, -5.0, 3.0, 1.0, 3, s)
        assertTrue("was ${r.totalDose}", r.totalDose <= 4.0 + 1e-9)
    }

    @Test fun `real IOB still reduces the dose as before`() {
        val r = SafetyEngine.evaluate(10.0, 0.0, 2.0, 4.0, 3.0, 3, s)
        assertEquals(5.0, r.totalDose, 0.001)
    }

    // ----- impossible treatments are dropped -----

    @Test fun `plausible treatments`() {
        assertTrue(XdripSource.isPlausible(4.5, 0.0))
        assertTrue(XdripSource.isPlausible(0.0, 45.0))
        assertTrue(XdripSource.isPlausible(6.0, 60.0))
    }

    @Test fun `impossible treatments`() {
        assertFalse(XdripSource.isPlausible(-15.0, 0.01))   // the attack: negative insulin with a crumb of carbs
        assertFalse(XdripSource.isPlausible(0.0, -20.0))
        assertFalse(XdripSource.isPlausible(Double.NaN, 10.0))
        assertFalse(XdripSource.isPlausible(500.0, 0.0))
        assertFalse(XdripSource.isPlausible(0.0, 0.0))
    }

    // ----- manual BG -----

    @Test fun `manual BG in mmol per L is used`() {
        assertEquals(6.5, ManualBg.parse("6.5")!!, 0.0001)
        assertEquals(6.5, ManualBg.parse("6,5")!!, 0.0001)
        assertNull(ManualBg.problem("6.5"))
        assertNull(ManualBg.problem(""))
    }

    @Test fun `mg per dL or impossible values are refused with a reason`() {
        assertNull(ManualBg.parse("120"))
        assertNotNull(ManualBg.problem("120"))
        assertTrue(ManualBg.problem("120")!!.contains("mg/dL"))
        assertNull(ManualBg.parse("0.5"))
        assertNull(ManualBg.parse("abc"))
        assertNotNull(ManualBg.problem("abc"))
        assertNull(ManualBg.parse(""))
    }
}

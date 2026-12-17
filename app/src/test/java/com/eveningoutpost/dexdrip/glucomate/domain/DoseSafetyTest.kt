package com.eveningoutpost.dexdrip.glucomate.domain

import com.eveningoutpost.dexdrip.glucomate.data.XdripSource
import com.eveningoutpost.dexdrip.glucomate.data.model.Injection
import com.eveningoutpost.dexdrip.glucomate.data.model.UserSettings
import org.junit.Assert.assertEquals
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

    // ----- impossible values are ignored, field by field -----

    @Test fun `real insulin and carbs count`() {
        assertEquals(4.5, XdripSource.plausibleUnits(4.5), 0.0)
        assertEquals(0.05, XdripSource.plausibleUnits(0.05), 0.0)
        assertEquals(45.0, XdripSource.plausibleCarbs(45.0), 0.0)
    }

    @Test fun `negative, missing or absurd values count as nothing`() {
        assertEquals(0.0, XdripSource.plausibleUnits(-15.0), 0.0)   // the attack: negative insulin
        assertEquals(0.0, XdripSource.plausibleUnits(Double.NaN), 0.0)
        assertEquals(0.0, XdripSource.plausibleUnits(500.0), 0.0)
        assertEquals(0.0, XdripSource.plausibleCarbs(-20.0), 0.0)
        assertEquals(0.0, XdripSource.plausibleCarbs(1001.0), 0.0)
    }

    @Test fun `absurd carbs on a real bolus don't hide its insulin`() {
        // the review's case: carbs of 1001 g written onto an existing 5 u bolus
        assertEquals(5.0, XdripSource.plausibleUnits(5.0), 0.0)
        assertEquals(0.0, XdripSource.plausibleCarbs(1001.0), 0.0)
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

    @Test fun `a slipped decimal needs a second tap`() {
        // "25" typed meaning 2.5, with the sensor reading 2.6
        assertNull(ManualBg.parse("25", 2.6))
        assertTrue(ManualBg.problem("25", 2.6)!!.contains("check the number"))
        assertEquals(25.0, ManualBg.parse("25", 2.6, confirmed = true)!!, 0.0001)
        // with no sensor reading, a whole number of 10 or more still asks
        assertNull(ManualBg.parse("25", null))
        assertTrue(ManualBg.problem("25", null)!!.contains("2.5"))
        assertEquals(25.0, ManualBg.parse("25", null, confirmed = true)!!, 0.0001)
        // a value written with its decimal point is taken as meant
        assertEquals(12.0, ManualBg.parse("12.0", null)!!, 0.0001)
        // a normal fingerstick-versus-sensor difference is fine
        assertEquals(8.1, ManualBg.parse("8.1", 6.4)!!, 0.0001)
    }

    @Test fun `impossible manual values can't be confirmed into use`() {
        assertNull(ManualBg.parse("120", null, confirmed = true))
        assertNull(ManualBg.parse("abc", null, confirmed = true))
    }

    @Test fun `only a recent sensor reading is used for the check`() {
        val t = 1_000_000_000L
        assertEquals(6.0, ManualBg.freshSensor(6.0, t - 5 * 60_000L, t)!!, 0.0)
        assertEquals(6.0, ManualBg.freshSensor(6.0, t + 3 * 60_000L, t)!!, 0.0) // slightly ahead is fine
        assertNull(ManualBg.freshSensor(6.0, t - 20 * 60_000L, t))
        assertNull(ManualBg.freshSensor(null, t, t))
    }

    // ----- merging the treatment queries -----

    private fun row(id: Long, minutesAgo: Long, insulin: Double = 0.0, carbs: Double = 0.0) =
        XdripSource.TreatmentRow(id, "u$id", now - minutesAgo * 60_000L, insulin, carbs, null)

    @Test fun `a flood of other entries can't hide a recent bolus`() {
        // 2,000 future-dated notes fill the general list; the bolus comes from the insulin query
        val flood = (1..2000L).map { XdripSource.TreatmentRow(10_000 + it, "f$it", now + 4 * 60_000L, 0.0, 0.0, "x") }
        val bolus = row(1, 60, insulin = 6.0)
        val merged = XdripSource.mergeTreatments(listOf(bolus), flood)
        assertEquals(1, merged.size)
        assertEquals(6.0, merged.single().units, 0.0)
        assertTrue(IOBCalculator.calculateIOB(merged, 4.0) > 4.0)
    }

    @Test fun `a row in both queries appears once`() {
        val bolus = row(7, 30, insulin = 3.0, carbs = 40.0)
        val merged = XdripSource.mergeTreatments(listOf(bolus), listOf(bolus, row(8, 90, carbs = 20.0)))
        assertEquals(2, merged.size)
        assertEquals(3.0, merged.first().units, 0.0)   // newest first
    }
}

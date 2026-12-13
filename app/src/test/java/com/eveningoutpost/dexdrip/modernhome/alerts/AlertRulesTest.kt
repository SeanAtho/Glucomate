package com.eveningoutpost.dexdrip.modernhome.alerts

import com.eveningoutpost.dexdrip.modernhome.alerts.AlertRules.Problem
import com.eveningoutpost.dexdrip.modernhome.alerts.AlertRules.Span
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Fork: the alert editor's save rules, as moved out of EditAlertActivity. */
class AlertRulesTest {

    private fun t(h: Int, m: Int = 0) = AlertRules.toTime(h, m)
    private fun span(threshold: Double, active: Boolean = true, allDay: Boolean = true, start: Int = 0, end: Int = 0, uuid: String = "x") =
        Span(uuid, threshold, allDay, start, end, active)

    // ----- time window -----

    @Test fun `23 59 counts as midnight and a full day becomes all day`() {
        assertEquals(AlertRules.Window(t(0), t(24), true), AlertRules.window(0, 0, 23, 59, allDayChecked = false))
    }

    @Test fun `a part day window is kept`() {
        assertEquals(AlertRules.Window(t(22), t(7), false), AlertRules.window(22, 0, 7, 0, allDayChecked = false))
    }

    @Test fun `start equal to end is refused unless all day`() {
        assertNull(AlertRules.window(8, 0, 8, 0, allDayChecked = false))
        assertEquals(true, AlertRules.window(8, 0, 8, 0, allDayChecked = true)?.allDay)
    }

    // ----- overlap -----

    @Test fun `all day always overlaps`() {
        assertTrue(AlertRules.overlapping(span(70.0, allDay = true), false, t(1), t(2)))
        assertTrue(AlertRules.overlapping(span(70.0, allDay = false, start = t(1), end = t(2)), true, t(5), t(6)))
    }

    @Test fun `separate daytime windows do not overlap`() {
        assertFalse(AlertRules.overlapping(span(70.0, allDay = false, start = t(8), end = t(12)), false, t(13), t(17)))
    }

    @Test fun `windows crossing midnight overlap at midnight`() {
        assertTrue(AlertRules.overlapping(span(70.0, allDay = false, start = t(22), end = t(6)), false, t(23), t(2)))
    }

    @Test fun `a night window overlaps an evening one that runs into it`() {
        assertTrue(AlertRules.overlapping(span(70.0, allDay = false, start = t(18), end = t(23)), false, t(22), t(6)))
    }

    // ----- threshold -----

    @Test fun `threshold must be within 40 to 400 mg per dL`() {
        assertEquals(Problem.THRESHOLD_OUT_OF_RANGE, AlertRules.checkThreshold(39.0, true, 0, 0, false, null, emptyList(), emptyList()))
        assertEquals(Problem.THRESHOLD_OUT_OF_RANGE, AlertRules.checkThreshold(401.0, true, 0, 0, true, null, emptyList(), emptyList()))
        assertNull(AlertRules.checkThreshold(70.0, true, 0, 0, false, null, emptyList(), emptyList()))
    }

    @Test fun `one active alert per threshold, but an alert may keep its own`() {
        val lows = listOf(span(70.0, uuid = "a"))
        assertEquals(Problem.THRESHOLD_IN_USE, AlertRules.checkThreshold(70.0, true, 0, 0, false, null, lows, emptyList()))
        assertNull(AlertRules.checkThreshold(70.0, true, 0, 0, false, "a", lows, emptyList()))
        assertNull(AlertRules.checkThreshold(70.0, true, 0, 0, false, null, listOf(span(70.0, active = false)), emptyList()))
    }

    @Test fun `highs must sit above active lows, lows below active highs`() {
        val lows = listOf(span(80.0, uuid = "low"))
        val highs = listOf(span(180.0, uuid = "high"))
        assertEquals(Problem.HIGH_BELOW_LOW, AlertRules.checkThreshold(75.0, true, 0, 0, true, null, lows, highs))
        assertEquals(Problem.LOW_ABOVE_HIGH, AlertRules.checkThreshold(200.0, true, 0, 0, false, null, lows, highs))
        assertNull(AlertRules.checkThreshold(250.0, true, 0, 0, true, null, lows, highs))
    }

    @Test fun `alerts at different times do not clash`() {
        val nightLow = listOf(span(70.0, allDay = false, start = t(22), end = t(6), uuid = "n"))
        assertNull(AlertRules.checkThreshold(70.0, false, t(8), t(20), false, null, nightLow, emptyList()))
    }

    // ----- re-raise -----

    @Test fun `re-raise must be at least a minute and less than the snooze`() {
        assertEquals(Problem.RERAISE_INVALID, AlertRules.checkReraise(null, 30))
        assertEquals(Problem.RERAISE_TOO_SMALL, AlertRules.checkReraise(0, 30))
        assertEquals(Problem.RERAISE_TOO_BIG, AlertRules.checkReraise(30, 30))
        assertNull(AlertRules.checkReraise(5, 30))
    }
}

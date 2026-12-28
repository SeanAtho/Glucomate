package com.eveningoutpost.dexdrip.modernhome

import com.eveningoutpost.dexdrip.modernhome.HomeFormat.Level
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Fork: "Fix connection" steps, and the Sensor tab's event log filter. */
class SensorFixTest {
    private val start = 1_000_000_000L
    private val min = 60_000L

    @Test
    fun idleWhenNoFixIsRunning() {
        assertEquals(FixPlan.Phase.Idle, FixPlan.phase("", 0, 0, 0, start))
        assertEquals(FixPlan.Phase.Idle, FixPlan.phase("something else", start, 0, 0, start))
    }

    @Test
    fun quietCountsDownFifteenMinutes() {
        val p = FixPlan.phase(FixPlan.STEP_QUIET, start, 0, 0, start + 5 * min)
        assertTrue(p is FixPlan.Phase.Quiet)
        p as FixPlan.Phase.Quiet
        assertEquals(10 * min, p.remainingMs)
        assertEquals(start + 15 * min, p.endsAt)
        assertEquals(FixPlan.Phase.Ready, FixPlan.phase(FixPlan.STEP_QUIET, start, 0, 0, start + 15 * min))
        // a broken start time never leaves collection paused: it's treated as finished
        assertEquals(FixPlan.Phase.Ready, FixPlan.phase(FixPlan.STEP_QUIET, 0, 0, 0, start))
    }

    @Test
    fun missedAlarmIsCaughtUpAfterAMinutesGrace() {
        assertFalse(FixPlan.needsCatchUp(FixPlan.STEP_QUIET, start, start + 15 * min))
        assertTrue(FixPlan.needsCatchUp(FixPlan.STEP_QUIET, start, start + 16 * min))
        assertFalse(FixPlan.needsCatchUp(FixPlan.STEP_PAIRING, start, start + 60 * min))
        assertFalse(FixPlan.needsCatchUp("", start, start + 60 * min))
    }

    @Test
    fun pairingEndsWithTheFirstNewReading() {
        val restored = start + 15 * min
        val waiting = FixPlan.phase(FixPlan.STEP_PAIRING, start, restored, start - 30 * min, restored + 3 * min)
        assertEquals(FixPlan.Phase.Pairing(3 * min), waiting)
        // a reading from before the fix doesn't count
        assertEquals(FixPlan.Phase.Pairing(3 * min), FixPlan.phase(FixPlan.STEP_PAIRING, start, restored, restored - 1, restored + 3 * min))
        assertEquals(FixPlan.Phase.Done, FixPlan.phase(FixPlan.STEP_PAIRING, start, restored, restored + 2 * min, restored + 3 * min))
        assertEquals(FixPlan.Phase.Stalled, FixPlan.phase(FixPlan.STEP_PAIRING, start, restored, 0, restored + 31 * min))
    }

    @Test
    fun recognisesDexcomPairingNames() {
        listOf("DXCMaG", "DXCMaQ", "dxcm12", "DX01ab", "DX02cd", "Dexcom8Q", " DXCM00 ").forEach { assertTrue(it, FixPlan.isDexcomBond(it)) }
        listOf(null, "", "SRS-XB100", "Galaxy Buds4 Pro", "Mazda", "DX0", "Libre3").forEach { assertFalse("$it", FixPlan.isDexcomBond(it)) }
    }

    @Test
    fun alwaysRestoresAUsableCollector() {
        assertEquals("DexcomG5", FixPlan.restoreTo("DexcomG5"))
        assertEquals("LibreReceiver", FixPlan.restoreTo("LibreReceiver"))
        // never "restore" to paused, or to nothing
        assertEquals("DexcomG5", FixPlan.restoreTo("Disabled"))
        assertEquals("DexcomG5", FixPlan.restoreTo(""))
        assertEquals("DexcomG5", FixPlan.restoreTo(null))
    }

    @Test
    fun countdownRoundsUpToWholeSeconds() {
        assertEquals("15:00", SensorText.countdown(15 * min))
        assertEquals("0:01", SensorText.countdown(1))
        assertEquals("9:05", SensorText.countdown(9 * min + 4_500))
        assertEquals("0:00", SensorText.countdown(-5))
    }

    @Test
    fun eventLogFilters() {
        assertTrue(SensorText.keep(SensorText.LogFilter.SENSOR, "Ob1G5CollectionService", 2))
        assertTrue(SensorText.keep(SensorText.LogFilter.SENSOR, "SensorFix", 5))
        assertTrue(SensorText.keep(SensorText.LogFilter.SENSOR, "MissedReadingService", 5))
        assertFalse(SensorText.keep(SensorText.LogFilter.SENSOR, "AlertPlayer", 5))
        assertFalse(SensorText.keep(SensorText.LogFilter.SENSOR, null, 2))
        assertTrue(SensorText.keep(SensorText.LogFilter.PROBLEMS, "AlertPlayer", 2))
        assertFalse(SensorText.keep(SensorText.LogFilter.PROBLEMS, "AlertPlayer", 5))
        assertTrue(SensorText.keep(SensorText.LogFilter.ALL, "Anything", 6))
    }

    @Test
    fun logSeverityColours() {
        assertEquals(Level.CRITICAL, SensorText.level(3))
        assertEquals(Level.BAD, SensorText.level(2))
        assertEquals(Level.NOTICE, SensorText.level(1))
        assertEquals(Level.GOOD, SensorText.level(6))
        assertEquals(Level.NORMAL, SensorText.level(5))
    }

    @Test
    fun detailLinesKeepEveryNamedLineInPlainWords() {
        val lines = HomeFormat.detailLines(listOf(
            Triple("Phone Service State", "Authorizing 2 21:45", Level.NORMAL),
            Triple("", "", Level.NORMAL),
            Triple("Firmware Version", "32.192.106.0", Level.NORMAL),
            Triple("Brain State", "Deep Sleeping Errors: 3", Level.NOTICE),
        ))
        assertEquals(3, lines.size)
        assertEquals("Collector", lines[0].label)
        assertEquals("Firmware Version", lines[1].label)
        assertEquals("Waiting to retry (3 failed tries)", lines[2].value)
    }
}

package com.eveningoutpost.dexdrip.modernhome

import com.eveningoutpost.dexdrip.modernhome.HomeFormat.Freshness
import com.eveningoutpost.dexdrip.modernhome.HomeFormat.Level
import com.eveningoutpost.dexdrip.modernhome.HomeFormat.NavGroup
import com.eveningoutpost.dexdrip.modernhome.HomeFormat.Range
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Fork: the new home screen's wording and colour rules. */
class HomeFormatTest {

    private val minute = 60_000L
    private val hour = 60 * minute
    private val day = 24 * hour

    // 70 to 180 mg/dL (3.9 to 10.0 mmol/L), the usual target
    private fun range(mgdl: Double, low: Double = 70.0, high: Double = 180.0) = HomeFormat.range(mgdl, low, high)

    @Test fun `in range between the marks`() = assertEquals(Range.IN_RANGE, range(120.0))
    @Test fun `a value on the low mark counts as low, like xDrip`() = assertEquals(Range.LOW, range(70.0))
    @Test fun `a value on the high mark counts as high, like xDrip`() = assertEquals(Range.HIGH, range(180.0))
    @Test fun `urgent low below 54`() { assertEquals(Range.URGENT_LOW, range(53.9)); assertEquals(Range.LOW, range(54.0)) }
    @Test fun `very high from 250`() { assertEquals(Range.VERY_HIGH, range(250.0)); assertEquals(Range.HIGH, range(249.0)) }
    @Test fun `urgent low wins even with a low mark under 54`() = assertEquals(Range.URGENT_LOW, range(50.0, low = 45.0))
    @Test fun `no very high band when the high mark is above 250`() {
        assertEquals(Range.IN_RANGE, range(260.0, high = 270.0))
        assertEquals(Range.HIGH, range(280.0, high = 270.0))
    }
    @Test fun `every range has a label`() = Range.entries.forEach { assertTrue(HomeFormat.rangeLabel(it).isNotBlank()) }

    @Test fun `freshness steps`() {
        assertEquals(Freshness.NONE, HomeFormat.freshness(null))
        assertEquals(Freshness.NONE, HomeFormat.freshness(-1))
        assertEquals(Freshness.FRESH, HomeFormat.freshness(0))
        assertEquals(Freshness.FRESH, HomeFormat.freshness(7 * minute))
        assertEquals(Freshness.LATE, HomeFormat.freshness(7 * minute + 1))
        assertEquals(Freshness.LATE, HomeFormat.freshness(15 * minute))
        assertEquals(Freshness.STALE, HomeFormat.freshness(15 * minute + 1))
    }

    @Test fun `ago wording`() {
        assertEquals("just now", HomeFormat.ago(30_000))
        assertEquals("just now", HomeFormat.ago(-5_000))
        assertEquals("4 min ago", HomeFormat.ago(4 * minute + 59_000))
        assertEquals("1 h ago", HomeFormat.ago(hour))
        assertEquals("1 h 5 min ago", HomeFormat.ago(hour + 5 * minute))
        assertEquals("3 d ago", HomeFormat.ago(3 * day + 2 * hour))
    }

    @Test fun `duration wording`() {
        assertEquals("6d 4h", HomeFormat.duration(6 * day + 4 * hour + 10 * minute))
        assertEquals("3h 20m", HomeFormat.duration(3 * hour + 20 * minute))
        assertEquals("12m", HomeFormat.duration(12 * minute))
        assertEquals("0m", HomeFormat.duration(-1))
    }

    @Test fun `life used`() {
        assertEquals(0.5f, HomeFormat.lifeUsed(5 * day, 5 * day), 0.0001f)
        assertEquals(1f, HomeFormat.lifeUsed(11 * day, -1 * day), 0.0001f)
        assertEquals(0f, HomeFormat.lifeUsed(0, 0), 0.0001f)
    }

    @Test fun `time in range counts values strictly inside the marks`() {
        assertNull(HomeFormat.timeInRangePercent(emptyList(), 70.0, 180.0))
        assertEquals(50, HomeFormat.timeInRangePercent(listOf(70.0, 100.0, 150.0, 180.0), 70.0, 180.0))
        assertEquals(67, HomeFormat.timeInRangePercent(listOf(100.0, 120.0, 200.0), 70.0, 180.0))
    }

    @Test fun `menu entries go to the right tab`() {
        assertEquals(NavGroup.SENSOR, HomeFormat.navGroup("StartNewSensor"))
        assertEquals(NavGroup.SENSOR, HomeFormat.navGroup("AddCalibration"))
        assertEquals(NavGroup.ALERTS, HomeFormat.navGroup("SnoozeActivity"))
        assertEquals(NavGroup.TOOLS, HomeFormat.navGroup("StatsActivity"))
        assertEquals(NavGroup.HIDDEN, HomeFormat.navGroup("Home"))
        assertEquals(NavGroup.HIDDEN, HomeFormat.navGroup(null))
    }

    @Test fun `collector lines keep xDrip's order, rename, and drop the rest`() {
        val lines = HomeFormat.collectorLines(listOf(
            Triple("Phone Service State", "Got data 12:01", Level.GOOD),
            Triple("Transmitter ID", "ABC123", Level.NORMAL),
            Triple("Bluetooth Link", "Connected", Level.NORMAL),
            Triple("Last Connected", "4 minutes ago ", Level.NORMAL),
            Triple("Firmware Version", "1.2", Level.NORMAL),
        ))
        assertEquals(listOf(
            StatusLine("Collector", "Got data 12:01", Level.GOOD),
            StatusLine("Bluetooth link", "Connected", Level.NORMAL),
            StatusLine("Last connected", "4 minutes ago", Level.NORMAL),
        ), lines)
    }

    @Test fun `connection step only shows when xDrip flags errors`() {
        assertTrue(HomeFormat.collectorLines(listOf(Triple("Brain State", "Sleeping", Level.NORMAL))).isEmpty())
        assertEquals(listOf(StatusLine("Connection step", "Waiting for the next reading (3 failed tries)", Level.NOTICE)),
            HomeFormat.collectorLines(listOf(Triple("Brain State", "Sleeping Errors: 3", Level.NOTICE))))
    }

    @Test fun `G7 code mismatch and retry steps read plainly`() {
        assertEquals("Code doesn't match. Check it, and move old sensors away", HomeFormat.plainCollectorValue("Mismatch - wait"))
        assertEquals("Waiting to retry (3 failed tries)", HomeFormat.plainCollectorValue("Deep Sleeping Errors: 3"))
        assertEquals("Waiting to retry", HomeFormat.plainCollectorValue(" Deep Sleeping "))
        assertEquals("Checking the code (1 failed try)", HomeFormat.plainCollectorValue("Checking Auth Errors: 1"))
        assertEquals("Got data 12:01", HomeFormat.plainCollectorValue("Got data 12:01"))
        assertEquals("Bonding Errors: x", HomeFormat.plainCollectorValue("Bonding Errors: x"))
        val lines = HomeFormat.collectorLines(listOf(Triple("Sensor Status", "Mismatch - wait", Level.NOTICE)))
        assertEquals(listOf(StatusLine("Sensor status", "Code doesn't match. Check it, and move old sensors away", Level.NOTICE)), lines)
    }

    @Test fun `warnings from xDrip come through with their level`() {
        val lines = HomeFormat.collectorLines(listOf(Triple("Hunting Transmitter", "Stay on this page", Level.CRITICAL)))
        assertEquals(Level.CRITICAL, lines.single().level)
        assertEquals("Searching for transmitter", lines.single().label)
    }

    @Test fun `upload levels`() {
        assertEquals(Level.GOOD, HomeFormat.uploadLevel(0, null, errorSinceSuccess = true))
        assertEquals(Level.NORMAL, HomeFormat.uploadLevel(3, 5 * minute, errorSinceSuccess = false))
        assertEquals(Level.NORMAL, HomeFormat.uploadLevel(3, 15 * minute, errorSinceSuccess = true))
        assertEquals(Level.BAD, HomeFormat.uploadLevel(40, 20 * minute, errorSinceSuccess = true))
        assertEquals(Level.NOTICE, HomeFormat.uploadLevel(40, 20 * minute, errorSinceSuccess = false))
        assertEquals(Level.BAD, HomeFormat.uploadLevel(2, null, errorSinceSuccess = true))
        assertEquals(Level.NOTICE, HomeFormat.uploadLevel(2, null, errorSinceSuccess = false))
    }

    @Test fun `setup asks for nothing when all is well`() {
        assertTrue(HomeFormat.setupItems(usesBluetooth = true, bluetoothOn = true, bluetoothPermission = true,
            backgroundAllowed = true, hasReading = true).isEmpty())
    }

    @Test fun `setup on a fresh install, most urgent first`() {
        assertEquals(listOf(HomeFormat.SetupItem.BLUETOOTH_OFF, HomeFormat.SetupItem.BLUETOOTH_PERMISSION,
            HomeFormat.SetupItem.BACKGROUND, HomeFormat.SetupItem.FIRST_READING),
            HomeFormat.setupItems(usesBluetooth = true, bluetoothOn = false, bluetoothPermission = false,
                backgroundAllowed = false, hasReading = false))
    }

    @Test fun `bluetooth items only for bluetooth data sources, and not when unknown`() {
        assertEquals(listOf(HomeFormat.SetupItem.BACKGROUND),
            HomeFormat.setupItems(usesBluetooth = false, bluetoothOn = false, bluetoothPermission = false,
                backgroundAllowed = false, hasReading = true))
        assertTrue(HomeFormat.setupItems(usesBluetooth = true, bluetoothOn = null, bluetoothPermission = true,
            backgroundAllowed = true, hasReading = true).isEmpty())
    }

    @Test fun `calibration entries`() {
        assertTrue(HomeFormat.isCalibration("AddCalibration"))
        assertTrue(HomeFormat.isCalibration("DoubleCalibrationActivity"))
        assertFalse(HomeFormat.isCalibration("StopSensor"))
        assertFalse(HomeFormat.isCalibration(null))
    }

    @Test
    fun `the sound warning is short enough for one row`() {
        val line = HomeFormat.collectorLines(listOf(Triple("Turn Sound On!",
            "You will not hear pairing request with volume set low or do not disturb enabled!", Level.CRITICAL))).single()
        assertEquals("Turn sound on", line.label)
        assertTrue(line.value.length <= 40)
        assertEquals(Level.CRITICAL, line.level)
    }

    @Test
    fun `the target range never breaks inside the unit or the numbers`() {
        val text = HomeFormat.targetText("3.9", "10.0", "mmol/L")
        // only the space after "Target" may break
        assertEquals(1, text.count { it == ' ' })
        assertTrue(text.startsWith("Target 3.9"))
        assertTrue(text.replace("\u2060", "").endsWith("10.0\u00A0mmol/L"))
    }
}

package com.eveningoutpost.dexdrip.modernhome

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Fork: GlucoMate's own settings screens: wording, checks and the alert summaries. */
class NativeSettingsTest {

    @Test
    fun ratesShowInTheUsersUnits() {
        assertEquals("0.17 mmol/L a minute", SettingsText.rate("3", mmol = true))
        assertEquals("0.06 mmol/L a minute", SettingsText.rate("1", mmol = true))
        assertEquals("2 mg/dL a minute", SettingsText.rate("2", mmol = false))
        assertEquals("fast", SettingsText.rate("fast", mmol = true))
    }

    @Test
    fun nightscoutSecretIsHidden() {
        assertEquals("https://••••@mysite.herokuapp.com/api/v1", SettingsText.maskSecret("https://Abc123Secret@mysite.herokuapp.com/api/v1"))
        assertEquals("https://mysite.example/api/v1", SettingsText.maskSecret("https://mysite.example/api/v1"))
        // several addresses separated by spaces, as xDrip allows
        assertEquals("https://••••@a.example/api/v1 https://••••@b.example/api/v1",
            SettingsText.maskSecret("https://s1@a.example/api/v1 https://s2@b.example/api/v1"))
        assertFalse(SettingsText.maskSecret("https://topsecret@site/api/v1").contains("topsecret"))
    }

    @Test
    fun numbersMustBeInRange() {
        assertEquals(30, SettingsText.parseNumber(" 30 ", 10, 720))
        assertNull(SettingsText.parseNumber("5", 10, 720))
        assertNull(SettingsText.parseNumber("721", 10, 720))
        assertNull(SettingsText.parseNumber("thirty", 10, 720))
        assertNull(SettingsText.parseNumber("", 10, 720))
    }

    @Test
    fun clockFromMinutesAfterMidnight() {
        assertEquals("00:00", SettingsText.clock(0))
        assertEquals("07:30", SettingsText.clock(450))
        assertEquals("23:59", SettingsText.clock(1439))
    }

    @Test
    fun alertSummariesSayHowEachIsSet() {
        assertEquals("Off", AlertSummary.missed(on = false, minutes = 30))
        assertEquals("On: after 45 min without a reading", AlertSummary.missed(on = true, minutes = 45))
        assertEquals("Alarm when a low is forecast within 40 min", AlertSummary.forecast(lows = true, alarm = true, minutes = 40))
        assertEquals("Forecast shown, no alarm", AlertSummary.forecast(lows = true, alarm = false, minutes = 40))
        assertEquals("Off", AlertSummary.forecast(lows = false, alarm = true, minutes = 40))
        assertEquals("On: high for over 90 min", AlertSummary.persistentHigh(on = true, minutes = 90))
        assertEquals("Off", AlertSummary.fastAndNoisy(falling = false, rising = false, noisy = false))
        assertEquals("On: falling fast, noisy readings", AlertSummary.fastAndNoisy(falling = true, rising = false, noisy = true))
        assertEquals("Every 12 h", AlertSummary.calibration(on = true, hours = 12))
        assertEquals("Off", AlertSummary.calibration(on = false, hours = 12))
    }

    @Test
    fun everyScreenHasATitleAndOneSubPage() {
        assertEquals(SettingsPage.entries.size, SettingsPage.entries.map { it.title }.toSet().size)
        assertTrue(SettingsPage.entries.all { it.title.isNotBlank() })
    }
}

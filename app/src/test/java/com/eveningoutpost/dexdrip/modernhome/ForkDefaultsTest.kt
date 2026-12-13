package com.eveningoutpost.dexdrip.modernhome

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Fork: the Australian units switch only touches xDrip's untouched American defaults. */
class ForkDefaultsTest {

    @Test fun `factory defaults are switched`() {
        assertTrue(ForkDefaults.isFactoryUsDefault("mgdl", "170", "70"))
        assertTrue(ForkDefaults.isFactoryUsDefault(null, null, null))
        assertTrue(ForkDefaults.isFactoryUsDefault("mgdl", "170.0", " 70 "))
    }

    @Test fun `a deliberate choice is left alone`() {
        assertFalse(ForkDefaults.isFactoryUsDefault("mmol", "10.0", "3.9"))
        assertFalse(ForkDefaults.isFactoryUsDefault("mgdl", "180", "70"))
        assertFalse(ForkDefaults.isFactoryUsDefault("mgdl", "170", "80"))
        assertFalse(ForkDefaults.isFactoryUsDefault("mgdl", "abc", "70"))
    }
}

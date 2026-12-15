package com.eveningoutpost.dexdrip.modernhome

import com.eveningoutpost.dexdrip.importedlibraries.dexcom.Dex_Constants
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Fork: the rules behind the home screen's motion. */
class HomeMotionTest {

    // ----- the reading slides the way glucose moved -----

    @Test fun `a higher reading slides up, a lower one down, the same one not at all`() {
        assertEquals(1, HomeFormat.direction(110.0, 115.0))
        assertEquals(-1, HomeFormat.direction(110.0, 104.0))
        assertEquals(0, HomeFormat.direction(110.0, 110.0))
    }

    // ----- the trend arrow turns -----

    @Test fun `every xDrip trend arrow has an angle, from double up to double down`() {
        val arrows = listOf(
            Dex_Constants.TREND_ARROW_VALUES.DOUBLE_UP, Dex_Constants.TREND_ARROW_VALUES.SINGLE_UP,
            Dex_Constants.TREND_ARROW_VALUES.UP_45, Dex_Constants.TREND_ARROW_VALUES.FLAT,
            Dex_Constants.TREND_ARROW_VALUES.DOWN_45, Dex_Constants.TREND_ARROW_VALUES.SINGLE_DOWN,
            Dex_Constants.TREND_ARROW_VALUES.DOUBLE_DOWN,
        ).map { it.Symbol() }
        val turns = arrows.map { HomeFormat.arrowTurn(it) }
        turns.forEach { assertNotNull(it) }
        assertEquals(listOf(-90f, -90f, -45f, 0f, 45f, 90f, 90f), turns.map { it!!.degrees })
        // double arrows stay double, single stay single
        assertEquals(turns[0]!!.glyph, turns[6]!!.glyph)
        assertEquals(turns[1]!!.glyph, turns[3]!!.glyph)
        assertTrue(turns[0]!!.glyph != turns[1]!!.glyph)
    }

    @Test fun `arrows turn with or without xDrip's text-style marker`() {
        assertEquals(-45f, HomeFormat.arrowTurn("\u2197")!!.degrees)
        assertEquals(-45f, HomeFormat.arrowTurn("\u2197\uFE0E")!!.degrees)
        // xDrip's "no trend" arrow is shown as it is
        assertNull(HomeFormat.arrowTurn(Dex_Constants.TREND_ARROW_VALUES.NONE.Symbol()))
    }

    @Test fun `anything else is shown as it is`() {
        assertNull(HomeFormat.arrowTurn(""))
        assertNull(HomeFormat.arrowTurn("!"))
        assertNull(HomeFormat.arrowTurn("??"))
    }

    // ----- touching the chart picks the nearest reading -----

    @Test fun `the nearest reading to the finger`() {
        val times = listOf(0L, 300L, 600L, 900L)
        assertEquals(0, HomeFormat.nearestIndex(times, -50))
        assertEquals(0, HomeFormat.nearestIndex(times, 100))
        assertEquals(1, HomeFormat.nearestIndex(times, 200))
        assertEquals(2, HomeFormat.nearestIndex(times, 600))
        assertEquals(3, HomeFormat.nearestIndex(times, 5000))
        assertNull(HomeFormat.nearestIndex(emptyList(), 100))
    }

    @Test fun `halfway between two readings picks the earlier one`() {
        assertEquals(0, HomeFormat.nearestIndex(listOf(0L, 300L), 150))
    }

    // ----- motion stays short -----

    @Test fun `a new reading is fully on screen within a quarter second`() {
        assertTrue(HomeMotion.VALUE_IN <= 250)
        assertTrue(HomeMotion.TAB_IN + 40 <= 250) // tab fade-in plus its short delay
    }
}

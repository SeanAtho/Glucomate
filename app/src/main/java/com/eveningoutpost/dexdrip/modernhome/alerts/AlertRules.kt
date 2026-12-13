package com.eveningoutpost.dexdrip.modernhome.alerts

/**
 * Fork: the rules the classic alert editor applied when saving or testing a glucose alert,
 * moved out of EditAlertActivity unchanged so the new screen applies exactly the same ones,
 * and so they can be unit tested. Thresholds are in mg/dL; times are minutes from midnight.
 */
object AlertRules {

    /** Allowed threshold range, mg/dL (EditAlertActivity MIN_ALERT / MAX_ALERT). */
    const val MIN_ALERT = 40.0
    const val MAX_ALERT = 400.0

    /** An existing alert, as far as these rules need it. */
    data class Span(
        val uuid: String?,
        val threshold: Double,
        val allDay: Boolean,
        val start: Int,
        val end: Int,
        val active: Boolean,
    )

    enum class Problem {
        START_EQUALS_END, THRESHOLD_OUT_OF_RANGE, THRESHOLD_IN_USE, HIGH_BELOW_LOW, LOW_ABOVE_HIGH,
        RERAISE_INVALID, RERAISE_TOO_SMALL, RERAISE_TOO_BIG,
    }

    /** When an alert applies, after the editor's adjustments. */
    data class Window(val start: Int, val end: Int, val allDay: Boolean)

    /**
     * The editor's time handling: 23:59 counts as 24:00, and 00:00 to 24:00 means all day.
     * Returns null when start and end are the same and it isn't all day (START_EQUALS_END).
     */
    fun window(startHour: Int, startMinute: Int, endHour: Int, endMinute: Int, allDayChecked: Boolean): Window? {
        var start = toTime(startHour, startMinute)
        var end = toTime(endHour, endMinute)
        var allDay = allDayChecked
        if (start == toTime(23, 59)) start++
        if (end == toTime(23, 59)) end++
        if (start == toTime(0, 0) && end == toTime(24, 0)) allDay = true
        if (start == end && !allDay) return null
        return Window(start, end, allDay)
    }

    /** EditAlertActivity.overlapping: does an existing alert share any time with this window? */
    fun overlapping(at: Span, allDay: Boolean, startTime: Int, endTime: Int): Boolean {
        // shortcut: if one is all day, they must overlap
        if (at.allDay || allDay) return true
        val st1 = at.start
        val st2 = startTime
        val et1 = at.end
        val et2 = endTime
        return st1 <= st2 && et1 > st2 ||
            st1 <= st2 && (et2 < st2) && et2 > st1 || // 2nd timeframe passes midnight
            st2 <= st1 && et2 > st1 ||
            st2 <= st1 && (et1 < st1) && et1 > st2 ||
            (et1 < st1 && et2 < st2) // both timeframes pass midnight: overlap at least at midnight
    }

    /**
     * EditAlertActivity.verifyThreshold: in range; only one active alert per threshold at any
     * time (otherwise which sound would play); highs above every overlapping active low, and
     * lows below every overlapping active high. [uuid] is the alert being edited, null if new.
     */
    fun checkThreshold(
        threshold: Double, allDay: Boolean, start: Int, end: Int, above: Boolean, uuid: String?,
        lows: List<Span>, highs: List<Span>,
    ): Problem? {
        if (threshold < MIN_ALERT || threshold > MAX_ALERT) return Problem.THRESHOLD_OUT_OF_RANGE
        for (low in lows) {
            if (low.threshold == threshold && overlapping(low, allDay, start, end) && low.active) {
                if (uuid == null || uuid != low.uuid) return Problem.THRESHOLD_IN_USE
            }
        }
        for (high in highs) {
            if (high.threshold == threshold && overlapping(high, allDay, start, end) && high.active) {
                if (uuid == null || uuid != high.uuid) return Problem.THRESHOLD_IN_USE
            }
        }
        if (above) {
            for (low in lows) {
                if (threshold < low.threshold && overlapping(low, allDay, start, end) && low.active) return Problem.HIGH_BELOW_LOW
            }
        } else {
            for (high in highs) {
                if (threshold > high.threshold && overlapping(high, allDay, start, end) && high.active) return Problem.LOW_ABOVE_HIGH
            }
        }
        return null
    }

    /** The re-raise interval must be at least a minute and shorter than the default snooze. */
    fun checkReraise(reraise: Int?, defaultSnooze: Int): Problem? = when {
        reraise == null -> Problem.RERAISE_INVALID
        reraise < 1 -> Problem.RERAISE_TOO_SMALL
        reraise >= defaultSnooze -> Problem.RERAISE_TOO_BIG
        else -> null
    }

    /** AlertType.toTime */
    fun toTime(hours: Int, minutes: Int): Int = hours * 60 + minutes
}

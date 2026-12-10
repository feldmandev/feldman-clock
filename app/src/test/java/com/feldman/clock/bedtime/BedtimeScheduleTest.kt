package com.feldman.clock.bedtime

import org.junit.Assert.*
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class BedtimeScheduleTest {
    private val weekdays = BedtimeSchedule(22 * 60, 7 * 60, 0b0011111)
    private fun time(value: String) = ZonedDateTime.parse(value)

    @Test fun overnightBelongsToTheEveningDay() {
        assertTrue(weekdays.isActive(time("2026-11-21T06:00Z"))) // Saturday, from Friday
        assertFalse(weekdays.isActive(time("2026-11-21T23:00Z")))
        assertFalse(weekdays.isActive(time("2026-11-23T06:00Z"))) // Monday, from Sunday
    }

    @Test fun boundariesAreStartInclusiveEndExclusive() {
        assertTrue(weekdays.isActive(time("2026-11-20T22:00Z")))
        assertFalse(weekdays.isActive(time("2026-11-21T07:00Z")))
        assertEquals(time("2026-11-23T22:00Z"), weekdays.nextBoundary(time("2026-11-21T08:00Z")))
    }

    @Test fun daytimeIntervalDoesNotExtendIntoTomorrow() {
        val daytime = BedtimeSchedule(10 * 60, 12 * 60, 127)
        assertTrue(daytime.isActive(time("2026-11-20T11:00Z")))
        assertFalse(daytime.isActive(time("2026-11-20T23:00Z")))
    }

    @Test fun daylightSavingGapMovesTheMissingLocalTimeForward() {
        val schedule = BedtimeSchedule(150, 480, 1 shl 6)
        val now = ZonedDateTime.of(2026, 3, 8, 1, 0, 0, 0, ZoneId.of("America/New_York"))
        assertEquals(3, schedule.nextBoundary(now).hour)
        assertEquals(30, schedule.nextBoundary(now).minute)
        assertFalse(schedule.isActive(now.withHour(3).withMinute(15)))
        assertTrue(schedule.isActive(now.withHour(3).withMinute(45)))
    }

    @Test fun daylightSavingOverlapRemainsOneContinuousInterval() {
        val schedule = BedtimeSchedule(90, 150, 1 shl 6)
        val secondOccurrence = time("2026-11-01T01:15-05:00[America/New_York]")
        assertTrue(schedule.isActive(secondOccurrence))
        assertEquals(time("2026-11-01T02:30-05:00[America/New_York]"), schedule.nextBoundary(secondOccurrence))
    }

    @Test(expected = IllegalArgumentException::class)
    fun equalTimesCannotAccidentallyEnableBedtimeAllDay() {
        BedtimeSchedule(420, 420, 127)
    }
}

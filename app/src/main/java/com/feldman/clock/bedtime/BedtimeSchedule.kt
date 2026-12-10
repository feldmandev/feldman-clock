package com.feldman.clock.bedtime

import java.time.LocalDate
import java.time.LocalTime
import java.time.ZonedDateTime

/** Days belong to the evening on which Bedtime starts; bit zero is Monday. */
data class BedtimeSchedule(val startMinute: Int, val endMinute: Int, val days: Int) {
    init {
        require(startMinute in 0..1439 && endMinute in 0..1439)
        require(startMinute != endMinute) { "Choose different start and wake-up times" }
        require(days in 1..127) { "Choose at least one day" }
    }

    private fun interval(date: LocalDate, now: ZonedDateTime): Pair<ZonedDateTime, ZonedDateTime>? {
        if (days and (1 shl (date.dayOfWeek.value - 1)) == 0) return null
        val start = date.atTime(LocalTime.of(startMinute / 60, startMinute % 60)).atZone(now.zone)
        val endDate = if (endMinute <= startMinute) date.plusDays(1) else date
        val end = endDate.atTime(LocalTime.of(endMinute / 60, endMinute % 60)).atZone(now.zone)
        return start to end
    }

    fun isActive(now: ZonedDateTime): Boolean = listOf(now.toLocalDate().minusDays(1), now.toLocalDate())
        .mapNotNull { interval(it, now) }.any { (start, end) -> !now.isBefore(start) && now.isBefore(end) }

    fun nextBoundary(now: ZonedDateTime): ZonedDateTime = (-1L..7L)
        .mapNotNull { interval(now.toLocalDate().plusDays(it), now) }
        .flatMap { listOf(it.first, it.second) }.filter { it.isAfter(now) }.minOrNull()!!
}

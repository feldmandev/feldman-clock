package com.feldman.clock.appcontrol

import com.feldman.clock.appcontrol.alarms.AlarmFields
import com.feldman.clock.appcontrol.alarms.AlarmMapping
import com.feldman.clock.appcontrol.alarms.AlarmPatch
import com.feldman.clock.appcontrol.timers.TimerLength
import com.feldman.clock.core.data.Weekdays
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.Calendar

class AlarmMappingTest {

    private val today = LocalDate.of(2026, 12, 16)
    private val base = AlarmFields(
        hour = 7, minute = 0, dayBits = 0, label = "Work", enabled = true,
        sound = "content://media/internal/audio/media/5", vibrate = true,
    )

    @Test fun dayNamesUseTheAppsWeekdayBits() {
        val bits = AlarmMapping.daysToBits(listOf("mon", "Wednesday", "SUN"))
        val expected = Weekdays.fromCalendarDays(Calendar.MONDAY, Calendar.WEDNESDAY, Calendar.SUNDAY).mBits
        assertEquals(expected, bits)
        assertEquals(listOf("mon", "wed", "sun"), AlarmMapping.bitsToDays(bits))
        assertEquals(0x1F, AlarmMapping.daysToBits(listOf("weekdays")))
        assertEquals(listOf("sat", "sun"), AlarmMapping.bitsToDays(AlarmMapping.daysToBits(listOf("weekends"))))
        assertEquals(0x7F, AlarmMapping.daysToBits(listOf("everyday")))
        assertEquals(0, AlarmMapping.daysToBits(emptyList()))
    }

    @Test fun unknownDaysAreRejectedWithTheValidNames() {
        val error = assertThrows(IllegalArgumentException::class.java) { AlarmMapping.daysToBits(listOf("funday")) }
        assertTrue(error.message!!.contains("mon, tue"))
    }

    @Test fun patchChangesOnlyTheGivenFields() {
        val next = AlarmMapping.applyPatch(base, AlarmPatch(time = "6:45"), today, "default-uri")
        assertEquals(base.copy(hour = 6, minute = 45), next)

        val relabelled = AlarmMapping.applyPatch(base, AlarmPatch(label = "  Gym ", vibrate = false), today, "x")
        assertEquals(base.copy(label = "Gym", vibrate = false), relabelled)

        assertEquals(base, AlarmMapping.applyPatch(base, AlarmPatch(), today, "x"))
    }

    @Test fun patchMapsSoundKeywords() {
        assertEquals("silent", AlarmMapping.applyPatch(base, AlarmPatch(sound = "SILENT"), today, "d").sound)
        assertEquals("app-default", AlarmMapping.applyPatch(base, AlarmPatch(sound = "default"), today, "app-default").sound)
        assertThrows(IllegalArgumentException::class.java) {
            AlarmMapping.applyPatch(base, AlarmPatch(sound = "loud"), today, "d")
        }
    }

    @Test fun patchValidatesTimeAndDates() {
        assertThrows(IllegalArgumentException::class.java) {
            AlarmMapping.applyPatch(base, AlarmPatch(time = "25:00"), today, "d")
        }
        val dated = AlarmMapping.applyPatch(base, AlarmPatch(date = "2026-12-24"), today, "d")
        assertEquals(Triple(2026, 11, 24), Triple(dated.year, dated.month, dated.day))
        assertEquals(0, AlarmMapping.applyPatch(dated, AlarmPatch(date = ""), today, "d").year)
        assertThrows(IllegalArgumentException::class.java) {
            AlarmMapping.applyPatch(base, AlarmPatch(date = "2026-12-01"), today, "d")
        }
        // A fixed date and repeat days cannot both be set.
        assertThrows(IllegalArgumentException::class.java) {
            AlarmMapping.applyPatch(dated, AlarmPatch(days = listOf("mon")), today, "d")
        }
    }

    @Test fun infoCarriesEveryListedField() {
        val zone = ZoneId.of("Asia/Jerusalem")
        val next = ZonedDateTime.of(2026, 12, 17, 7, 0, 0, 0, zone).toInstant().toEpochMilli()
        val info = AlarmMapping.toInfo(
            id = 42,
            fields = base.copy(dayBits = AlarmMapping.daysToBits(listOf("weekdays"))),
            nextTriggerMillis = next,
            snoozed = false,
            skipped = true,
            zone = zone,
        )
        assertEquals(42L, info.id)
        assertEquals("07:00", info.time)
        assertEquals(listOf("mon", "tue", "wed", "thu", "fri"), info.days)
        assertEquals("", info.date)
        assertEquals("Work", info.label)
        assertTrue(info.enabled)
        assertEquals(base.sound, info.sound)
        assertTrue(info.vibrate)
        assertEquals("2026-12-17T07:00:00+02:00", info.nextTrigger)
        assertEquals(next, info.nextTriggerEpochMillis)
        assertTrue(info.skipped)
        assertFalse(info.snoozed)
    }

    @Test fun disabledAlarmHasNoNextTrigger() {
        val info = AlarmMapping.toInfo(1, base.copy(enabled = false, year = 2026, month = 11, day = 24), null, false, false, ZoneId.of("UTC"))
        assertEquals("", info.nextTrigger)
        assertEquals(0L, info.nextTriggerEpochMillis)
        assertEquals("2026-12-24", info.date)
    }

    @Test fun timerLengthsAreIsoWithinOneSecondToADay() {
        assertEquals(300_000L, TimerLength.parse("PT5M"))
        assertEquals(5_400_000L, TimerLength.parse("pt1h30m"))
        assertThrows(IllegalArgumentException::class.java) { TimerLength.parse("PT0S") }
        assertThrows(IllegalArgumentException::class.java) { TimerLength.parse("PT25H") }
        assertThrows(IllegalArgumentException::class.java) { TimerLength.parse("300") }
    }

    @Test fun widgetOptionNamesAreCamelCase() {
        assertEquals("oneLine", WidgetFunctions.optionName("ONE_LINE"))
        assertEquals("split12", WidgetFunctions.optionName("SPLIT_12"))
        assertEquals("flower", WidgetFunctions.optionName("FLOWER"))
    }
}

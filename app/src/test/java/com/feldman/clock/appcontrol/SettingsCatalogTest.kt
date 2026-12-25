package com.feldman.clock.appcontrol

import com.feldman.clock.appcontrol.settings.InvalidSettingValueException
import com.feldman.clock.appcontrol.settings.SettingCodec
import com.feldman.clock.appcontrol.settings.SettingsCatalog
import com.feldman.clock.appcontrol.settings.UnknownSettingException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsCatalogTest {

    private val prefs = FakePreferenceStore()
    private val theme = FakeThemeStore(colorCount = 5)
    private val bedtime = FakeBedtimeStore()
    private val catalog = SettingsCatalog(prefs, theme, bedtime)

    @Test fun keysAreUniqueStableAndDotted() {
        val keys = catalog.keys
        assertEquals(keys.size, keys.toSet().size)
        keys.forEach { assertTrue(it, Regex("""^[a-z][a-zA-Z]*(\.[a-z][a-zA-Z0-9]*)+$""").matches(it)) }
        // Spot-check keys agents and docs rely on.
        listOf(
            "appearance.themeMode", "alarm.defaultSnooze", "alarm.defaultVolumeRamp",
            "standby.clockStyle", "timer.addTimeButton", "clock.timeFormat",
        ).forEach { assertTrue(it, it in keys) }
    }

    @Test fun everyDefaultReadsBackAsAValidValue() = runBlocking<Unit> {
        for (definition in catalog.definitions) {
            val value = definition.read()
            // Reading an untouched store must give a value setSetting would accept.
            SettingCodec.normalize(definition, value).let { if (definition.type != SettingCodec.STRING) assertEquals(definition.key, value, it) }
            if (definition.type == SettingCodec.ENUM) assertTrue("${definition.key}=$value", value in definition.options)
        }
    }

    @Test fun defaultsMatchTheSettingsPages() = runBlocking<Unit> {
        assertEquals("PT10M", catalog.get("alarm.defaultSnooze"))
        assertEquals("PT10M", catalog.get("alarm.defaultSilenceAfter"))
        assertEquals("off", catalog.get("alarm.defaultVolumeRamp"))
        assertEquals("split24", catalog.get("standby.clockStyle"))
        assertEquals("#B8C4FF", catalog.get("standby.hourColor"))
        assertEquals("30", catalog.get("notifications.reminderMinutes"))
        assertEquals(SettingsCatalog.SYSTEM_ALARM_SOUND, catalog.get("alarm.defaultSound"))
        assertEquals("dynamic", catalog.get("appearance.themeColor"))
    }

    @Test fun durationEnumsStoreTheIntsTheAlarmCodeReads() = runBlocking<Unit> {
        assertEquals("PT5M", catalog.set("alarm.defaultSnooze", "pt5m"))
        assertEquals(5, prefs.values["key_alarm_snooze_duration"])
        assertEquals("off", catalog.set("alarm.defaultSnooze", "off"))
        assertEquals(-1, prefs.values["key_alarm_snooze_duration"])
        catalog.set("alarm.defaultSilenceAfter", "endOfRingtone")
        assertEquals(-2, prefs.values["key_auto_silence_duration"])
        catalog.set("alarm.defaultVolumeRamp", "PT30S")
        assertEquals(30, prefs.values["key_alarm_volume_crescendo_duration"])
    }

    @Test fun customStoredDurationsStillReadAsDurations() = runBlocking<Unit> {
        prefs.putInt("key_alarm_snooze_duration", 7)
        assertEquals("PT7M", catalog.get("alarm.defaultSnooze"))
    }

    @Test fun timerSettingsKeepTheNumericStringsThePageWrites() = runBlocking<Unit> {
        catalog.set("timer.addTimeButton", "PT2M")
        assertEquals("120", prefs.values["key_timer_add_time_button_value"])
        catalog.set("timer.silenceAfter", "never")
        assertEquals("-1", prefs.values["key_timer_auto_silence_duration"])
        // A legacy int value is still read.
        prefs.putInt("key_timer_volume_crescendo_duration", 10)
        assertEquals("PT10S", catalog.get("timer.volumeRamp"))
    }

    @Test fun stringEnumsMapToStoredIds() = runBlocking<Unit> {
        catalog.set("alarm.flipAction", "dismiss")
        assertEquals("2", prefs.values["key_flip_action"])
        catalog.set("clock.timeFormat", "24h")
        assertEquals("24", prefs.values["key_time_format"])
        catalog.set("stopwatch.volumeButtons", "nothing")
        assertEquals("-1", prefs.values["key_volume_button_setting"])
        catalog.set("worldClock.sortCities", "manual")
        assertEquals("3", prefs.values["key_sort_cities"])
    }

    @Test fun standbyClockStyleUsesClockStyleOrdinals() = runBlocking<Unit> {
        catalog.set("standby.clockStyle", "analog")
        assertEquals(0, prefs.values["key_standby_clock_style"])
        catalog.set("standby.clockStyle", "split12")
        assertEquals(3, prefs.values["key_standby_clock_style"])
        prefs.putInt("key_standby_clock_style", 2) // legacy DIGITAL shows as split24
        assertEquals("split24", catalog.get("standby.clockStyle"))
    }

    @Test fun standbyColorTurnsDynamicColorOffLikeThePicker() = runBlocking<Unit> {
        assertEquals("true", catalog.get("standby.dynamicColor"))
        assertEquals("#FF5252", catalog.set("standby.clockColor", "#ff5252"))
        assertEquals(0xFFFF5252.toInt(), prefs.values["key_standby_clock_color_picker"])
        assertEquals("false", catalog.get("standby.dynamicColor"))
    }

    @Test fun themeColorSwitchesBetweenDynamicAndASwatch() = runBlocking<Unit> {
        assertEquals(listOf("dynamic", "0", "1", "2", "3", "4"), catalog.find("appearance.themeColor").options)
        assertEquals("3", catalog.set("appearance.themeColor", "3"))
        assertFalse(theme.dynamic)
        assertEquals(3, theme.color)
        assertEquals("dynamic", catalog.set("appearance.themeColor", "Dynamic"))
        assertTrue(theme.dynamic)
        assertEquals("high", catalog.set("appearance.motion", "high"))
        assertEquals(3, theme.motion)
        assertEquals("dark", catalog.set("appearance.themeMode", "dark"))
        assertEquals(2, theme.mode)
    }

    @Test fun soundAcceptsUrisDefaultAndSilent() = runBlocking<Unit> {
        assertEquals("silent", catalog.set("timer.sound", "silent"))
        assertEquals("", prefs.values["key_timer_ringtone"])
        assertEquals(SettingsCatalog.SYSTEM_ALARM_SOUND, catalog.set("timer.sound", "default"))
        val uri = "content://media/internal/audio/media/12"
        assertEquals(uri, catalog.set("alarm.defaultSound", uri))
        assertThrows(InvalidSettingValueException::class.java) { runBlocking { catalog.set("timer.sound", "beep") } }
    }

    @Test fun invalidValuesAreRejectedWithoutWriting() = runBlocking<Unit> {
        val error = assertThrows(InvalidSettingValueException::class.java) {
            runBlocking { catalog.set("standby.dateSize", "200") }
        }
        assertTrue(error.message!!.contains("standby.dateSize"))
        assertFalse("key_standby_date_size_percent" in prefs.values)
        assertThrows(InvalidSettingValueException::class.java) {
            runBlocking { catalog.set("notifications.reminderMinutes", "-5") }
        }
        assertEquals("45", catalog.set("notifications.reminderMinutes", "45"))
        assertEquals("45", prefs.values["key_alarm_notification_reminder_time"])
    }

    @Test fun bedtimeSettingsGoThroughTheBedtimeConfig() = runBlocking<Unit> {
        assertEquals("22:00", catalog.get("bedtime.start"))
        assertEquals("07:00", catalog.get("bedtime.wakeUp"))
        assertEquals("mon,tue,wed,thu,fri,sat,sun", catalog.get("bedtime.days"))
        assertEquals("23:30", catalog.set("bedtime.start", "23:30"))
        assertEquals(23 * 60 + 30, bedtime.current.startMinute)
        assertEquals("mon,tue,wed,thu,sun", catalog.set("bedtime.days", "sun, mon,tue,wed,thu"))
        assertEquals(0b1001111, bedtime.current.days)
        assertEquals("false", catalog.set("bedtime.grayscale", "false"))
        assertFalse(bedtime.current.grayscale)
    }

    @Test fun bedtimeRejectsWhatItsPageRejects() = runBlocking<Unit> {
        // Same start and wake-up time.
        assertThrows(InvalidSettingValueException::class.java) { runBlocking { catalog.set("bedtime.wakeUp", "22:00") } }
        assertThrows(InvalidSettingValueException::class.java) { runBlocking { catalog.set("bedtime.days", "") } }
        bedtime.failure = "Allow Clock to manage Do Not Disturb first"
        val error = assertThrows(IllegalStateException::class.java) { runBlocking { catalog.set("bedtime.enabled", "true") } }
        assertEquals("Allow Clock to manage Do Not Disturb first", error.message)
        assertFalse(bedtime.current.enabled)
    }

    @Test fun unknownKeysListTheValidOnes() {
        val error = assertThrows(UnknownSettingException::class.java) { catalog.find("alarm.nope") }
        assertTrue(error.message!!.contains("alarm.defaultSnooze"))
    }
}

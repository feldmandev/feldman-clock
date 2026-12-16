package com.feldman.clock.appcontrol.settings

import com.feldman.clock.appcontrol.alarms.AlarmMapping
import com.feldman.clock.bedtime.BedtimeConfig

/**
 * One user setting as App Control exposes it.
 *
 * [key] is stable and never localized. [read] returns the current value already encoded for the
 * agent; [write] receives a value that [SettingCodec.normalize] and [validate] have accepted.
 */
class SettingDefinition(
    val key: String,
    val title: String,
    val description: String,
    val type: String,
    val options: List<String> = emptyList(),
    val min: String = "",
    val max: String = "",
    val validate: (String) -> String = { it },
    val read: suspend () -> String,
    val write: suspend (String) -> Unit,
)

/** Key-value storage the settings live in: the app's default SharedPreferences on a device. */
interface PreferenceStore {
    fun getBoolean(key: String, default: Boolean): Boolean
    fun putBoolean(key: String, value: Boolean)

    /** Reads an int, also when an older build stored it as a numeric string. */
    fun getInt(key: String, default: Int): Int
    fun putInt(key: String, value: Int)

    /** Reads a string, also when an older build stored it as an int. */
    fun getString(key: String, default: String): String
    fun putString(key: String, value: String)
}

/** The Motion theme the Appearance page edits; backed by `MotionThemeRepository` on a device. */
interface ThemeStore {
    /** Number of swatches the Theme color picker offers. */
    val colorCount: Int

    suspend fun themeMode(): Int
    suspend fun setThemeMode(mode: Int)
    suspend fun themeColor(): Int
    suspend fun setThemeColor(index: Int)
    suspend fun dynamicColor(): Boolean
    suspend fun setDynamicColor(enabled: Boolean)
    suspend fun motionLevel(): Int
    suspend fun setMotionLevel(id: Int)
    suspend fun expressiveDesign(): Boolean
    suspend fun setExpressiveDesign(enabled: Boolean)
}

/** Bedtime's schedule and effects; backed by `BedtimeController` on a device. */
interface BedtimeStore {
    suspend fun config(): BedtimeConfig

    /**
     * Applies [config] the way the Bedtime page does. Throws [IllegalStateException] with the
     * page's message when a precondition is missing (Do Not Disturb access, exact alarms, the
     * Feldman System Integration companion, or Android 15).
     */
    suspend fun update(config: BedtimeConfig)
}

/**
 * Every setting the app's own settings screens offer, keyed for agents.
 *
 * Preference keys and stored representations match what the Compose settings pages write, so a
 * change made here shows up on those pages immediately (they observe the same preferences) and is
 * read by the alarm, timer and standby code exactly as if the user had made it.
 */
class SettingsCatalog(
    private val prefs: PreferenceStore,
    private val theme: ThemeStore,
    private val bedtime: BedtimeStore,
) {

    val definitions: List<SettingDefinition> = buildList {
        addAll(appearance())
        addAll(clock())
        addAll(worldClock())
        addAll(alarms())
        addAll(notifications())
        addAll(timers())
        addAll(stopwatch())
        addAll(standby())
        addAll(bedtime())
    }

    private val byKey = definitions.associateBy { it.key }

    val keys: List<String> get() = definitions.map { it.key }

    fun find(key: String): SettingDefinition = byKey[key.trim()]
        ?: throw UnknownSettingException(
            "Unknown setting \"$key\". Valid keys: ${keys.joinToString(", ")}."
        )

    suspend fun get(key: String): String = find(key).read()

    /** Validates, stores and returns the canonical value. */
    suspend fun set(key: String, value: String): String {
        val definition = find(key)
        val normalized = definition.validate(SettingCodec.normalize(definition, value))
        definition.write(normalized)
        return definition.read()
    }

    // ───────────────────────────── Appearance ─────────────────────────────

    private fun appearance() = listOf(
        enumSetting(
            key = "appearance.themeMode",
            title = "Theme mode",
            description = "",
            table = listOf("system" to 0, "light" to 1, "dark" to 2),
            load = { theme.themeMode() },
            store = { theme.setThemeMode(it) },
        ),
        SettingDefinition(
            key = "appearance.themeColor",
            title = "Theme color",
            description = "dynamic follows the wallpaper; a number picks that swatch of the palette",
            type = SettingCodec.ENUM,
            options = listOf(DYNAMIC) + (0 until theme.colorCount).map { it.toString() },
            read = {
                if (theme.dynamicColor()) DYNAMIC else theme.themeColor().toString()
            },
            write = { value ->
                if (value == DYNAMIC) {
                    theme.setDynamicColor(true)
                } else {
                    // Same order as the picker: choosing a swatch turns dynamic color off.
                    theme.setThemeColor(value.toInt())
                    theme.setDynamicColor(false)
                }
            },
        ),
        SettingDefinition(
            key = "appearance.expressiveDesign",
            title = "Expressive design",
            description = "",
            type = SettingCodec.BOOLEAN,
            read = { theme.expressiveDesign().toString() },
            write = { theme.setExpressiveDesign(it.toBoolean()) },
        ),
        enumSetting(
            key = "appearance.motion",
            title = "Motion",
            description = "How much the interface animates",
            table = listOf("none" to 0, "low" to 1, "medium" to 2, "high" to 3),
            load = { theme.motionLevel() },
            store = { theme.setMotionLevel(it) },
        ),
    )

    // ───────────────────────────── Clock ─────────────────────────────

    private fun clock() = listOf(
        stringEnum(
            key = "clock.timeFormat",
            title = "Time Format",
            description = "12h shows 1:00 PM, 24h shows 13:00",
            prefKey = "key_time_format",
            table = listOf("system" to "system", "12h" to "12", "24h" to "24"),
            default = "system",
        ),
        stringEnum(
            key = "clock.dateFormat",
            title = "Date Format",
            description = "Date pattern under the clock",
            prefKey = "key_date_format",
            table = CLOCK_DATE_FORMATS.map { it to it },
            default = CLOCK_DATE_FORMATS.first(),
        ),
        boolPref(
            key = "clock.showSeconds",
            title = "Display Seconds",
            description = "Show seconds in the digital clock",
            prefKey = "key_display_clock_seconds",
            default = true,
        ),
    )

    // ───────────────────────────── World clock ─────────────────────────────

    private fun worldClock() = listOf(
        stringEnum(
            key = "worldClock.sortCities",
            title = "Sort Cities",
            description = "",
            prefKey = "key_sort_cities",
            table = listOf(
                "ascendingTimeZone" to "0",
                "descendingTimeZone" to "1",
                "name" to "2",
                "manual" to "3",
            ),
            default = "0",
        ),
        boolPref(
            key = "worldClock.automaticHomeClock",
            title = "Automatic Home Clock",
            description = "Show the home clock when in another time zone",
            prefKey = "key_automatic_home_clock",
            default = true,
        ),
    )

    // ───────────────────────────── Alarms ─────────────────────────────

    private fun alarms() = listOf(
        boolPref(
            key = "alarm.flashlight",
            title = "Flashlight",
            description = "Pulse the camera flash while an alarm rings",
            prefKey = "key_turn_on_back_flash_for_triggered_alarm",
            default = false,
        ),
        boolPref(
            key = "alarm.autoOpenFiringScreen",
            title = "Auto open firing screen",
            description = "",
            prefKey = "key_auto_open_firing_screen",
            default = true,
        ),
        intEnum(
            key = "alarm.defaultSnooze",
            title = "Snooze duration",
            description = "Snooze length new alarms start with",
            prefKey = "key_alarm_snooze_duration",
            table = listOf(OFF to -1) + listOf(1, 3, 5, 10, 15, 20, 25, 30).map { minutes(it) to it },
            default = 10,
            encodeOther = { minutes(it) },
        ),
        intEnum(
            key = "alarm.defaultSilenceAfter",
            title = "Silence after",
            description = "How long new alarms ring before they count as missed",
            prefKey = "key_auto_silence_duration",
            table = listOf("endOfRingtone" to -2) +
                listOf(60, 300, 600, 900, 1200, 1500, 1800).map { SettingCodec.secondsToIso(it) to it } +
                listOf("never" to -1),
            default = 600,
            encodeOther = { SettingCodec.secondsToIso(it) },
        ),
        intEnum(
            key = "alarm.defaultVolumeRamp",
            title = "Increase volume gradually",
            description = "Volume ramp-up time new alarms start with",
            prefKey = "key_alarm_volume_crescendo_duration",
            table = listOf(OFF to 0) +
                listOf(5, 10, 15, 20, 30, 45, 60).map { SettingCodec.secondsToIso(it) to it },
            default = 0,
            encodeOther = { SettingCodec.secondsToIso(it) },
        ),
        boolPref(
            key = "alarm.perAlarm.snoozeAndSilence",
            title = "Snooze and silence duration",
            description = "Let each alarm override the snooze and silence defaults",
            prefKey = "key_enable_per_alarm_auto_silence",
            default = true,
        ),
        boolPref(
            key = "alarm.perAlarm.volumeRamp",
            title = "Gradual volume increase",
            description = "Let each alarm override the volume ramp",
            prefKey = "key_enable_per_alarm_volume_crescendo_duration",
            default = true,
        ),
        boolPref(
            key = "alarm.perAlarm.volume",
            title = "Alarm volume",
            description = "Let each alarm set its own volume",
            prefKey = "key_enable_per_alarm_volume",
            default = false,
        ),
        stringEnum(
            key = "alarm.flipAction",
            title = "Flip Action",
            description = "What flipping the phone over does to a ringing alarm",
            prefKey = "key_flip_action",
            table = QUICK_ACTIONS,
            default = "0",
        ),
        stringEnum(
            key = "alarm.shakeAction",
            title = "Shake Action",
            description = "What shaking the phone does to a ringing alarm",
            prefKey = "key_shake_action",
            table = QUICK_ACTIONS,
            default = "0",
        ),
        soundPref(
            key = "alarm.defaultSound",
            title = "Default Alarm Sound",
            prefKey = "key_default_alarm_ringtone",
        ),
    )

    // ───────────────────────────── Notifications ─────────────────────────────

    private fun notifications() = listOf(
        boolPref(
            key = "notifications.upcomingAlarm",
            title = "Upcoming Alarm Notification",
            description = "Notify before alarm fires",
            prefKey = "key_show_upcoming_alarm_notification",
            default = true,
        ),
        SettingDefinition(
            key = "notifications.reminderMinutes",
            title = "Reminder Time",
            description = "Minutes before an alarm that its upcoming notification appears; 0 turns the pre-alarm notification off",
            type = SettingCodec.INT,
            min = "0",
            max = "120",
            read = { prefs.getString(REMINDER_KEY, "30").toIntOrNull()?.toString() ?: "30" },
            // Both settings pages keep this as a numeric string.
            write = { prefs.putString(REMINDER_KEY, it) },
        ),
        boolPref(
            key = "notifications.missedAlarm",
            title = "Missed Alarm Notification",
            description = "Notify when alarm was missed",
            prefKey = "key_show_missed_alarm_notification",
            default = true,
        ),
    )

    // ───────────────────────────── Timers ─────────────────────────────

    private fun timers() = listOf(
        soundPref(
            key = "timer.sound",
            title = "Timer Sound",
            prefKey = "key_timer_ringtone",
        ),
        boolPref(
            key = "timer.vibrate",
            title = "Vibrate",
            description = "Vibrate when timer ends",
            prefKey = "key_timer_vibrate",
            default = false,
        ),
        // The Timers page stores these three as numeric strings; keep doing the same.
        intStringEnum(
            key = "timer.silenceAfter",
            title = "Auto-silence",
            description = "How long an expired timer rings",
            prefKey = "key_timer_auto_silence_duration",
            table = listOf(30, 60, 300, 600).map { SettingCodec.secondsToIso(it) to it } + listOf("never" to -1),
            default = 30,
        ),
        intStringEnum(
            key = "timer.volumeRamp",
            title = "Volume Crescendo",
            description = "Volume ramp-up time when a timer rings",
            prefKey = "key_timer_volume_crescendo_duration",
            table = listOf(OFF to 0) + listOf(5, 10, 30, 60).map { SettingCodec.secondsToIso(it) to it },
            default = 0,
        ),
        boolPref(
            key = "timer.flipToStop",
            title = "Flip to stop",
            description = "Flip the phone to stop the timer",
            prefKey = "key_timer_flip_action",
            default = false,
        ),
        boolPref(
            key = "timer.shakeToStop",
            title = "Shake to stop",
            description = "Shake the phone to stop the timer",
            prefKey = "key_timer_shake_action",
            default = false,
        ),
        intStringEnum(
            key = "timer.addTimeButton",
            title = "Add time button value",
            description = "Time the add button adds to a running timer",
            prefKey = "key_timer_add_time_button_value",
            table = listOf(15, 30, 60, 120, 300).map { SettingCodec.secondsToIso(it) to it },
            default = 60,
        ),
    )

    // ───────────────────────────── Stopwatch ─────────────────────────────

    private fun stopwatch() = listOf(
        stringEnum(
            key = "stopwatch.volumeButtons",
            title = "Volume Buttons",
            description = "What the volume buttons do",
            prefKey = "key_volume_button_setting",
            table = listOf(
                "changeVolume" to "0",
                "snooze" to "1",
                "dismiss" to "2",
                "nothing" to "-1",
            ),
            default = "-1",
        ),
    )

    // ───────────────────────────── Standby ─────────────────────────────

    private fun standby() = listOf(
        // ClockStyle ordinals: ANALOG 0, DIGITAL 2 (migrated to DIGITAL_SPLIT_24), DIGITAL_SPLIT_12 3, DIGITAL_SPLIT_24 4.
        SettingDefinition(
            key = "standby.clockStyle",
            title = "Clock style",
            description = "split12 is the 12h stacked clock, split24 the 24h side-by-side clock",
            type = SettingCodec.ENUM,
            options = listOf("split12", "split24", "analog"),
            read = {
                when (prefs.getInt("key_standby_clock_style", 2)) {
                    0 -> "analog"
                    3 -> "split12"
                    else -> "split24"
                }
            },
            write = {
                prefs.putInt(
                    "key_standby_clock_style",
                    when (it) {
                        "analog" -> 0
                        "split12" -> 3
                        else -> 4
                    },
                )
            },
        ),
        intEnum(
            key = "standby.layout",
            title = "Layout",
            description = "",
            prefKey = "key_standby_page_layout",
            table = listOf("pager" to 0, "split" to 1),
            default = 0,
        ),
        boolPref(
            key = "standby.showSeconds",
            title = "Show seconds",
            description = "Display seconds on the analog clock",
            prefKey = "key_display_standby_clock_seconds",
            default = false,
        ),
        boolPref(
            key = "standby.showDate",
            title = "Show day and date",
            description = "Dock the day and date below the split clock",
            prefKey = "key_standby_show_date",
            default = true,
        ),
        boolPref(
            key = "standby.showNextAlarm",
            title = "Show next alarm",
            description = "Show the next scheduled alarm below the split clock",
            prefKey = "key_standby_show_next_alarm",
            default = true,
        ),
        intEnum(
            key = "standby.rotation",
            title = "Rotation",
            description = "",
            prefKey = "key_standby_rotation_mode",
            table = listOf("auto" to 0, "portrait" to 1, "landscape" to 2),
            default = 0,
        ),
        boolPref(
            key = "standby.dynamicColor",
            title = "Dynamic color",
            description = "Analog clock follows the theme color instead of Color",
            prefKey = "key_standby_dynamic_color",
            default = true,
        ),
        colorPref(
            key = "standby.clockColor",
            title = "Color",
            description = "Analog clock color; setting it turns Dynamic color off",
            prefKey = "key_standby_clock_color_picker",
            default = WHITE,
            alsoTurnsOffDynamicColor = true,
        ),
        boolPref(
            key = "standby.vibrantColors",
            title = "Vibrant colors",
            description = "Use more saturated, expressive colors",
            prefKey = "key_standby_vibrant_palette",
            default = false,
        ),
        colorPref(
            key = "standby.hourColor",
            title = "Hour color",
            description = "Split clock hours",
            prefKey = "key_standby_hour_color_picker",
            default = PERIWINKLE,
        ),
        colorPref(
            key = "standby.minuteColor",
            title = "Minute color",
            description = "Split clock minutes",
            prefKey = "key_standby_minute_color_picker",
            default = WHITE,
        ),
        stringEnum(
            key = "standby.dateFormat",
            title = "Day and date format",
            description = "Date pattern under the split clock",
            prefKey = "key_standby_date_format",
            table = STANDBY_DATE_FORMATS.map { it to it },
            default = STANDBY_DATE_FORMATS.first(),
        ),
        colorPref(
            key = "standby.dateColor",
            title = "Day and date color",
            description = "",
            prefKey = "key_standby_date_color_picker",
            default = WHITE,
        ),
        intPref("standby.dateSize", "Date size", "Percent of the default size", "key_standby_date_size_percent", 100, 60, 140),
        intPref("standby.dateSpacing", "Space below time", "In dp", "key_standby_date_spacing_dp", 0, 0, 24),
        colorPref(
            key = "standby.nextAlarmColor",
            title = "Next alarm color",
            description = "",
            prefKey = "key_standby_next_alarm_color_picker",
            default = WHITE,
        ),
        intPref("standby.scale", "Overall size", "Percent", "key_standby_scale_percent", 100, 50, 150),
        intPref("standby.timeSpacing", "Time spacing", "In dp", "key_standby_time_spacing_dp", 0, 0, 24),
        intPref("standby.strokeWeight", "Stroke weight", "Percent", "key_standby_clock_weight_percent", 100, 70, 130),
        boolPref(
            key = "standby.automaticWidth",
            title = "Automatic width",
            description = "Fit the font width to the available clock space",
            prefKey = "key_standby_clock_width_auto",
            default = true,
        ),
        intPref(
            "standby.width",
            "Advanced width",
            "Font width when Automatic width is off; Thin is 50, Normal 100, Wide 190",
            "key_standby_clock_width_percent",
            100,
            25,
            190,
        ),
        intPref("standby.roundness", "Roundness", "Percent", "key_standby_clock_roundness_percent", 100, 0, 200),
    )

    // ───────────────────────────── Bedtime ─────────────────────────────

    private fun bedtime() = listOf(
        bedtimeBool("bedtime.enabled", "Own Bedtime", "Let Clock control the Bedtime schedule and system effects; needs Do Not Disturb access and Feldman System Integration", { enabled }) { copy(enabled = it) },
        bedtimeTime("bedtime.start", "Start", "When Bedtime begins", { startMinute }) { copy(startMinute = it) },
        bedtimeTime("bedtime.wakeUp", "Wake up", "When Bedtime ends", { endMinute }) { copy(endMinute = it) },
        SettingDefinition(
            key = "bedtime.days",
            title = "Days",
            description = "Comma-separated evenings Bedtime starts on: mon, tue, wed, thu, fri, sat, sun, or weekdays, weekends, everyday",
            type = SettingCodec.STRING,
            validate = { value ->
                val bits = AlarmMapping.daysToBits(value.split(','))
                if (bits == 0) throw InvalidSettingValueException("Bedtime needs at least one day.")
                AlarmMapping.bitsToDays(bits).joinToString(",")
            },
            read = { AlarmMapping.bitsToDays(bedtime.config().days).joinToString(",") },
            write = { value -> updateBedtime { copy(days = AlarmMapping.daysToBits(value.split(','))) } },
        ),
        bedtimeBool("bedtime.doNotDisturb", "Do Not Disturb", "Alarms remain allowed", { dnd }) { copy(dnd = it) },
        bedtimeBool("bedtime.grayscale", "Grayscale", "", { grayscale }) { copy(grayscale = it) },
        bedtimeBool("bedtime.dimWallpaper", "Dim wallpaper", "", { dimWallpaper }) { copy(dimWallpaper = it) },
        bedtimeBool("bedtime.darkTheme", "Dark theme", "", { darkTheme }) { copy(darkTheme = it) },
        bedtimeBool("bedtime.turnOffAlwaysOnDisplay", "Turn off always-on display", "", { suppressAod }) { copy(suppressAod = it) },
    )

    private suspend fun updateBedtime(change: BedtimeConfig.() -> BedtimeConfig) {
        val next = bedtime.config().change()
        try {
            next.schedule() // Same validation as the page: different times, at least one day.
        } catch (e: IllegalArgumentException) {
            throw InvalidSettingValueException(e.message ?: "Invalid Bedtime schedule.")
        }
        bedtime.update(next)
    }

    private fun bedtimeBool(
        key: String,
        title: String,
        description: String,
        load: BedtimeConfig.() -> Boolean,
        change: BedtimeConfig.(Boolean) -> BedtimeConfig,
    ) = SettingDefinition(
        key = key,
        title = title,
        description = description,
        type = SettingCodec.BOOLEAN,
        read = { bedtime.config().load().toString() },
        write = { value -> updateBedtime { change(value.toBoolean()) } },
    )

    private fun bedtimeTime(
        key: String,
        title: String,
        description: String,
        load: BedtimeConfig.() -> Int,
        change: BedtimeConfig.(Int) -> BedtimeConfig,
    ) = SettingDefinition(
        key = key,
        title = title,
        description = description,
        type = SettingCodec.TIME,
        read = { bedtime.config().load().let { SettingCodec.formatTime(it / 60, it % 60) } },
        write = { value ->
            val (hour, minute) = SettingCodec.parseTime(value)!!
            updateBedtime { change(hour * 60 + minute) }
        },
    )

    // ───────────────────────────── Builders ─────────────────────────────

    private fun boolPref(key: String, title: String, description: String, prefKey: String, default: Boolean) =
        SettingDefinition(
            key = key,
            title = title,
            description = description,
            type = SettingCodec.BOOLEAN,
            read = { prefs.getBoolean(prefKey, default).toString() },
            write = { prefs.putBoolean(prefKey, it.toBoolean()) },
        )

    private fun intPref(
        key: String,
        title: String,
        description: String,
        prefKey: String,
        default: Int,
        min: Int,
        max: Int,
    ) = SettingDefinition(
        key = key,
        title = title,
        description = description,
        type = SettingCodec.INT,
        min = min.toString(),
        max = max.toString(),
        read = { prefs.getInt(prefKey, default).toString() },
        write = { prefs.putInt(prefKey, it.toInt()) },
    )

    private fun colorPref(
        key: String,
        title: String,
        description: String,
        prefKey: String,
        default: Int,
        alsoTurnsOffDynamicColor: Boolean = false,
    ) = SettingDefinition(
        key = key,
        title = title,
        description = description,
        type = SettingCodec.COLOR,
        read = { SettingCodec.formatColor(prefs.getInt(prefKey, default)) },
        write = {
            prefs.putInt(prefKey, SettingCodec.parseColor(it)!!)
            if (alsoTurnsOffDynamicColor) prefs.putBoolean("key_standby_dynamic_color", false)
        },
    )

    private fun soundPref(key: String, title: String, prefKey: String) = SettingDefinition(
        key = key,
        title = title,
        description = "Ringtone URI such as content://media/internal/audio/media/12; " +
            "\"default\" for the system alarm sound; \"silent\" or empty for no sound",
        type = SettingCodec.STRING,
        validate = { normalizeSoundUri(it) },
        read = {
            prefs.getString(prefKey, SYSTEM_ALARM_SOUND).ifEmpty { SILENT }
        },
        // The pages store the picked URI, or an empty string for Silent.
        write = { prefs.putString(prefKey, if (it == SILENT) "" else it) },
    )

    /** An enum kept in preferences as an int (stored with putInt). */
    private fun intEnum(
        key: String,
        title: String,
        description: String,
        prefKey: String,
        table: List<Pair<String, Int>>,
        default: Int,
        encodeOther: (Int) -> String = { _ -> table.first { it.second == default }.first },
    ) = enumSetting(
        key = key,
        title = title,
        description = description,
        table = table,
        load = { prefs.getInt(prefKey, default) },
        store = { prefs.putInt(prefKey, it) },
        encodeOther = encodeOther,
    )

    /** An enum of ints that the settings page keeps as numeric strings. */
    private fun intStringEnum(
        key: String,
        title: String,
        description: String,
        prefKey: String,
        table: List<Pair<String, Int>>,
        default: Int,
    ) = enumSetting(
        key = key,
        title = title,
        description = description,
        table = table,
        load = { prefs.getString(prefKey, default.toString()).toIntOrNull() ?: default },
        store = { prefs.putString(prefKey, it.toString()) },
        encodeOther = { SettingCodec.secondsToIso(it) },
    )

    private fun stringEnum(
        key: String,
        title: String,
        description: String,
        prefKey: String,
        table: List<Pair<String, String>>,
        default: String,
    ) = enumSetting(
        key = key,
        title = title,
        description = description,
        table = table,
        load = { prefs.getString(prefKey, default) },
        store = { prefs.putString(prefKey, it) },
        encodeOther = { stored -> table.firstOrNull { it.second == default }?.first ?: stored },
    )

    private fun <T> enumSetting(
        key: String,
        title: String,
        description: String,
        table: List<Pair<String, T>>,
        load: suspend () -> T,
        store: suspend (T) -> Unit,
        encodeOther: (T) -> String = { table.first().first },
    ) = SettingDefinition(
        key = key,
        title = title,
        description = description,
        type = SettingCodec.ENUM,
        options = table.map { it.first },
        read = {
            val stored = load()
            table.firstOrNull { it.second == stored }?.first ?: encodeOther(stored)
        },
        write = { option -> store(table.first { it.first == option }.second) },
    )

    private fun minutes(value: Int) = SettingCodec.secondsToIso(value * 60)

    companion object {
        const val DYNAMIC = "dynamic"
        const val OFF = "off"
        const val SILENT = "silent"

        /** `RingtoneManager.getDefaultUri(TYPE_ALARM)`, the pages' default when nothing is stored. */
        const val SYSTEM_ALARM_SOUND = "content://settings/system/alarm_alert"

        private const val REMINDER_KEY = "key_alarm_notification_reminder_time"
        private const val WHITE = 0xFFFFFFFF.toInt()
        private const val PERIWINKLE = 0xFFB8C4FF.toInt()

        private val QUICK_ACTIONS = listOf("nothing" to "0", "snooze" to "1", "dismiss" to "2")

        /** Clock settings page date patterns, in its order. */
        val CLOCK_DATE_FORMATS = listOf(
            "E, MMM d",
            "E, MMM d, yyyy",
            "M/d/yyyy",
            "M/d",
            "d/M/yyyy",
            "yyyy-MM-dd",
        )

        /** Standby settings page date patterns, in its order. */
        val STANDBY_DATE_FORMATS = listOf(
            "EEE, MMM d",
            "EEEE, MMMM d",
            "EEE d MMMM",
            "EEE • dd/MM",
            "EEE • MM/dd",
            "yyyy-MM-dd",
        )

        /** "default", "silent", empty or a URI with a scheme; anything else is rejected. */
        fun normalizeSoundUri(value: String): String {
            val trimmed = value.trim()
            return when {
                trimmed.isEmpty() || trimmed.equals(SILENT, ignoreCase = true) -> SILENT
                trimmed.equals("default", ignoreCase = true) -> SYSTEM_ALARM_SOUND
                Regex("""^[a-zA-Z][a-zA-Z0-9+.-]*:.+""").matches(trimmed) -> trimmed
                else -> throw InvalidSettingValueException(
                    "Invalid sound \"$value\": expected a ringtone URI (content://…), \"default\" or \"silent\"."
                )
            }
        }
    }
}

package com.feldman.clock.appcontrol

import androidx.appfunctions.AppFunctionSerializable

/**
 * One setting an agent may read or change.
 *
 * @property key Stable dot-separated key, for example `standby.clockStyle`.
 * @property title The label the app's settings screen shows.
 * @property description One line; empty if the title says it all.
 * @property type boolean, int, float, string, enum, color, time or duration.
 * @property options Allowed values of an enum; empty otherwise.
 * @property min Lower bound of a number; empty when unbounded.
 * @property max Upper bound of a number; empty when unbounded.
 * @property value Current value, encoded as setSetting expects it.
 */
@AppFunctionSerializable(isDescribedByKDoc = true)
data class SettingInfo(
    val key: String,
    val title: String,
    val description: String,
    val type: String,
    val options: List<String>,
    val min: String,
    val max: String,
    val value: String,
)

/**
 * A setting's current value.
 *
 * @property key The setting key.
 * @property value The value, encoded as describeSettings' type says.
 */
@AppFunctionSerializable(isDescribedByKDoc = true)
data class SettingValue(val key: String, val value: String)

/**
 * An alarm.
 *
 * @property id Alarm id, as the other alarm functions take it.
 * @property time Ring time, HH:mm in 24-hour form.
 * @property days Repeat days among mon, tue, wed, thu, fri, sat, sun; empty for a one-time alarm.
 * @property date Fixed date (yyyy-MM-dd) of a one-time alarm; empty when it rings at the next occurrence of time.
 * @property label The alarm's label; empty when it has none.
 * @property enabled Whether the alarm is on.
 * @property sound Ringtone URI, or silent.
 * @property vibrate Whether the alarm vibrates.
 * @property nextTrigger When it next rings, ISO-8601 with offset; empty when the alarm is off.
 * @property nextTriggerEpochMillis nextTrigger in epoch milliseconds; 0 when the alarm is off.
 * @property snoozed True while the alarm is snoozed; nextTrigger is then the snooze end.
 * @property skipped True when its next occurrence was skipped with skipNextAlarm.
 */
@AppFunctionSerializable(isDescribedByKDoc = true)
data class AlarmInfo(
    val id: Long,
    val time: String,
    val days: List<String>,
    val date: String,
    val label: String,
    val enabled: Boolean,
    val sound: String,
    val vibrate: Boolean,
    val nextTrigger: String,
    val nextTriggerEpochMillis: Long,
    val snoozed: Boolean,
    val skipped: Boolean,
)

/**
 * What a call that removed something did.
 *
 * @property id Id of the item the call acted on.
 * @property message One line saying what happened.
 */
@AppFunctionSerializable(isDescribedByKDoc = true)
data class ActionResult(val id: String, val message: String)

/**
 * A countdown timer.
 *
 * @property id Timer id, as the other timer functions take it.
 * @property label The timer's label; empty when it has none.
 * @property state running, paused, reset (stopped at full length), expired (ringing) or missed.
 * @property duration Full length, ISO-8601 such as PT5M.
 * @property remaining Time left, ISO-8601; negative once expired.
 * @property remainingMillis Time left in milliseconds.
 * @property endsAt When a running timer ends, ISO-8601 with offset; empty otherwise.
 */
@AppFunctionSerializable(isDescribedByKDoc = true)
data class TimerInfo(
    val id: Int,
    val label: String,
    val state: String,
    val duration: String,
    val remaining: String,
    val remainingMillis: Long,
    val endsAt: String,
)

/**
 * The stopwatch.
 *
 * @property state reset, running or paused.
 * @property elapsed Total time, ISO-8601 such as PT1M23.4S.
 * @property elapsedMillis Total time in milliseconds.
 * @property laps Recorded lap times, ISO-8601, oldest first.
 */
@AppFunctionSerializable(isDescribedByKDoc = true)
data class StopwatchInfo(
    val state: String,
    val elapsed: String,
    val elapsedMillis: Long,
    val laps: List<String>,
)

/**
 * A city on the world clock.
 *
 * @property id World clock id, as removeWorldClock takes it.
 * @property name City name as shown.
 * @property timeZone IANA time zone, for example Europe/Paris.
 * @property country Country or region; may be empty.
 * @property localTime Current local time there, HH:mm.
 */
@AppFunctionSerializable(isDescribedByKDoc = true)
data class WorldClockInfo(
    val id: String,
    val name: String,
    val timeZone: String,
    val country: String,
    val localTime: String,
)

/**
 * A clock widget on the home screen and its own settings.
 *
 * @property id App widget id, as configureWidget takes it.
 * @property kind analog or digital.
 * @property settings The widget's options; keys and encodings as in the settings trio.
 */
@AppFunctionSerializable(isDescribedByKDoc = true)
data class WidgetInfo(
    val id: Int,
    val kind: String,
    val settings: List<SettingInfo>,
)

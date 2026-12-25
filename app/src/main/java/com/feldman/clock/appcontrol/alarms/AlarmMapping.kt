package com.feldman.clock.appcontrol.alarms

import com.feldman.clock.appcontrol.AlarmInfo
import com.feldman.clock.appcontrol.settings.SettingCodec
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException

/**
 * The parts of a stored alarm App Control reads and writes, free of Android types so the mapping
 * can be unit-tested. [month] is zero-based like `Calendar.MONTH`; [year] 0 means no fixed date.
 */
data class AlarmFields(
    val hour: Int,
    val minute: Int,
    val dayBits: Int,
    val label: String,
    val enabled: Boolean,
    /** Ringtone URI, or [AlarmMapping.SILENT]. */
    val sound: String,
    val vibrate: Boolean,
    val year: Int = 0,
    val month: Int = 0,
    val day: Int = 0,
)

/**
 * A partial change from `updateAlarm`: null leaves a field as it is. [date] uses an empty string
 * to clear a fixed date.
 */
data class AlarmPatch(
    val time: String? = null,
    val days: List<String>? = null,
    val label: String? = null,
    val enabled: Boolean? = null,
    val sound: String? = null,
    val vibrate: Boolean? = null,
    val date: String? = null,
) {
    val isEmpty: Boolean
        get() = time == null && days == null && label == null && enabled == null &&
            sound == null && vibrate == null && date == null
}

object AlarmMapping {

    const val SILENT = "silent"

    /** Day names in the order the app's `Weekdays` bits use: Monday is bit 0. */
    val DAY_NAMES = listOf("mon", "tue", "wed", "thu", "fri", "sat", "sun")

    private val FULL_NAMES = listOf("monday", "tuesday", "wednesday", "thursday", "friday", "saturday", "sunday")

    private val GROUPS = mapOf(
        "weekdays" to listOf(0, 1, 2, 3, 4),
        "weekends" to listOf(5, 6),
        "everyday" to (0..6).toList(),
        "daily" to (0..6).toList(),
    )

    fun daysToBits(days: List<String>): Int {
        var bits = 0
        for (raw in days) {
            val name = raw.trim().lowercase()
            if (name.isEmpty()) continue
            val indexes = GROUPS[name]
                ?: listOf(DAY_NAMES.indexOf(name).takeIf { it >= 0 } ?: FULL_NAMES.indexOf(name))
            if (indexes.any { it < 0 }) {
                invalid(
                    "Unknown day \"$raw\". Use ${DAY_NAMES.joinToString(", ")}, or weekdays, weekends, everyday; " +
                        "an empty list means the alarm does not repeat."
                )
            }
            indexes.forEach { bits = bits or (1 shl it) }
        }
        return bits
    }

    fun bitsToDays(bits: Int): List<String> = DAY_NAMES.filterIndexed { index, _ -> bits and (1 shl index) != 0 }

    fun parseTime(value: String): Pair<Int, Int> =
        SettingCodec.parseTime(value) ?: invalid("Invalid time \"$value\": expected HH:mm, 00:00 to 23:59.")

    /** `yyyy-MM-dd` to (year, zero-based month, day); rejects dates before [today]. */
    fun parseDate(value: String, today: LocalDate): Triple<Int, Int, Int> {
        val date = try {
            LocalDate.parse(value.trim())
        } catch (_: DateTimeParseException) {
            invalid("Invalid date \"$value\": expected yyyy-MM-dd.")
        }
        if (date.isBefore(today)) invalid("Date $value is in the past.")
        return Triple(date.year, date.monthValue - 1, date.dayOfMonth)
    }

    fun normalizeSound(value: String, defaultSound: String): String {
        val trimmed = value.trim()
        return when {
            trimmed.isEmpty() || trimmed.equals(SILENT, ignoreCase = true) -> SILENT
            trimmed.equals("default", ignoreCase = true) -> defaultSound
            Regex("""^[a-zA-Z][a-zA-Z0-9+.-]*:.+""").matches(trimmed) -> trimmed
            else -> invalid("Invalid sound \"$value\": expected a ringtone URI (content://…), \"default\" or \"silent\".")
        }
    }

    /** Applies [patch] to [current], validating every given field; fields left null keep their value. */
    fun applyPatch(current: AlarmFields, patch: AlarmPatch, today: LocalDate, defaultSound: String): AlarmFields {
        var next = current
        patch.time?.let { val (h, m) = parseTime(it); next = next.copy(hour = h, minute = m) }
        patch.days?.let { next = next.copy(dayBits = daysToBits(it)) }
        patch.label?.let { next = next.copy(label = it.trim()) }
        patch.enabled?.let { next = next.copy(enabled = it) }
        patch.sound?.let { next = next.copy(sound = normalizeSound(it, defaultSound)) }
        patch.vibrate?.let { next = next.copy(vibrate = it) }
        patch.date?.let {
            next = if (it.isBlank()) {
                next.copy(year = 0, month = 0, day = 0)
            } else {
                val (y, mo, d) = parseDate(it, today)
                next.copy(year = y, month = mo, day = d)
            }
        }
        if (next.dayBits != 0 && next.year != 0) {
            invalid("An alarm repeats on days or rings on one date, not both: clear date or days.")
        }
        return next
    }

    /**
     * @param nextTriggerMillis when the alarm next rings (snooze included), or null when it is off
     * @param skipped true when the next occurrence was dismissed ahead of time
     */
    fun toInfo(
        id: Long,
        fields: AlarmFields,
        nextTriggerMillis: Long?,
        snoozed: Boolean,
        skipped: Boolean,
        zone: ZoneId,
    ): AlarmInfo = AlarmInfo(
        id = id,
        time = SettingCodec.formatTime(fields.hour, fields.minute),
        days = bitsToDays(fields.dayBits),
        date = if (fields.year != 0) {
            "%04d-%02d-%02d".format(fields.year, fields.month + 1, fields.day)
        } else {
            ""
        },
        label = fields.label,
        enabled = fields.enabled,
        sound = fields.sound,
        vibrate = fields.vibrate,
        nextTrigger = nextTriggerMillis?.let {
            DateTimeFormatter.ISO_OFFSET_DATE_TIME.format(Instant.ofEpochMilli(it).atZone(zone).toOffsetDateTime())
        } ?: "",
        nextTriggerEpochMillis = nextTriggerMillis ?: 0L,
        snoozed = snoozed,
        skipped = skipped,
    )

    private fun invalid(message: String): Nothing = throw IllegalArgumentException(message)
}

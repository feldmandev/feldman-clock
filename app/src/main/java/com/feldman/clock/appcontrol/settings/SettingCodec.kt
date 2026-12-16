package com.feldman.clock.appcontrol.settings

import java.time.Duration

/**
 * Value encodings of the App Control settings trio.
 *
 * Every setting travels as a string. [normalize] checks an incoming value against the setting's
 * type and returns the canonical spelling that is stored and echoed back, or throws
 * [InvalidSettingValueException] with a message that names what is accepted.
 */
object SettingCodec {

    const val BOOLEAN = "boolean"
    const val INT = "int"
    const val FLOAT = "float"
    const val STRING = "string"
    const val ENUM = "enum"
    const val COLOR = "color"
    const val TIME = "time"
    const val DURATION = "duration"

    fun normalize(definition: SettingDefinition, raw: String): String {
        val value = raw.trim()
        return when (definition.type) {
            BOOLEAN -> when (value.lowercase()) {
                "true" -> "true"
                "false" -> "false"
                else -> invalid(definition, raw, "true or false")
            }

            INT -> {
                val number = value.toIntOrNull()
                    ?: invalid(definition, raw, "a whole number${definition.boundsText()}")
                definition.min.toIntOrNull()?.let { if (number < it) invalid(definition, raw, "at least $it") }
                definition.max.toIntOrNull()?.let { if (number > it) invalid(definition, raw, "at most $it") }
                number.toString()
            }

            ENUM -> definition.options.firstOrNull { it.equals(value, ignoreCase = true) }
                ?: invalid(definition, raw, "one of ${definition.options.joinToString(", ")}")

            COLOR -> formatColor(
                parseColor(value) ?: invalid(definition, raw, "#RRGGBB or #AARRGGBB")
            )

            TIME -> {
                val (hour, minute) = parseTime(value)
                    ?: invalid(definition, raw, "HH:mm, 00:00 to 23:59")
                formatTime(hour, minute)
            }

            DURATION -> parseDuration(value)?.toString()
                ?: invalid(definition, raw, "an ISO-8601 duration such as PT5M")

            else -> value
        }
    }

    /** `#RRGGBB` or `#AARRGGBB` to an ARGB int; `#RRGGBB` is fully opaque. */
    fun parseColor(value: String): Int? {
        val hex = value.trim().removePrefix("#")
        if (hex.length != 6 && hex.length != 8) return null
        val parsed = hex.toLongOrNull(16) ?: return null
        return if (hex.length == 6) (0xFF000000L or parsed).toInt() else parsed.toInt()
    }

    /** `#RRGGBB` for opaque colors, `#AARRGGBB` otherwise. */
    fun formatColor(argb: Int): String {
        val alpha = (argb ushr 24) and 0xFF
        return if (alpha == 0xFF) {
            "#%06X".format(argb and 0xFFFFFF)
        } else {
            "#%08X".format(argb.toLong() and 0xFFFFFFFFL)
        }
    }

    /** `HH:mm` (one-digit hours are accepted) to hour and minute. */
    fun parseTime(value: String): Pair<Int, Int>? {
        val match = Regex("""^(\d{1,2}):(\d{2})$""").matchEntire(value.trim()) ?: return null
        val hour = match.groupValues[1].toInt()
        val minute = match.groupValues[2].toInt()
        if (hour !in 0..23 || minute !in 0..59) return null
        return hour to minute
    }

    fun formatTime(hour: Int, minute: Int): String = "%02d:%02d".format(hour, minute)

    /** An ISO-8601 duration (`PT90S`, `PT1H30M`, `P1D`), or null. */
    fun parseDuration(value: String): Duration? = try {
        Duration.parse(value.trim().uppercase())
    } catch (_: Exception) {
        null
    }

    /** ISO-8601 spelling of a whole number of seconds, normalised (`PT1M`, not `PT60S`). */
    fun secondsToIso(seconds: Int): String = Duration.ofSeconds(seconds.toLong()).toString()

    private fun SettingDefinition.boundsText(): String = when {
        min.isNotEmpty() && max.isNotEmpty() -> " from $min to $max"
        min.isNotEmpty() -> " of at least $min"
        max.isNotEmpty() -> " of at most $max"
        else -> ""
    }

    private fun invalid(definition: SettingDefinition, raw: String, expected: String): Nothing =
        throw InvalidSettingValueException(
            "Invalid value \"$raw\" for ${definition.key} (${definition.type}): expected $expected."
        )
}

/** A value that does not fit the setting's type, options or bounds. */
class InvalidSettingValueException(message: String) : IllegalArgumentException(message)

/** A key that is not in the catalog. */
class UnknownSettingException(message: String) : NoSuchElementException(message)

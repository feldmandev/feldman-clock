package com.feldman.clock.appcontrol.timers

import com.feldman.clock.appcontrol.settings.SettingCodec

/** Timer lengths as agents give them: ISO-8601 durations within the range the timer UI allows. */
object TimerLength {

    const val MIN_MILLIS = 1_000L
    const val MAX_MILLIS = 24 * 60 * 60 * 1_000L

    /** ISO-8601 duration (PT5M, PT90S, PT1H30M) to milliseconds, from 1 second to 24 hours. */
    fun parse(duration: String): Long {
        val parsed = SettingCodec.parseDuration(duration)
            ?: throw IllegalArgumentException(
                "Invalid duration \"$duration\": expected ISO-8601 such as PT5M, PT90S or PT1H30M."
            )
        val millis = parsed.toMillis()
        require(millis in MIN_MILLIS..MAX_MILLIS) { "Timer length must be from PT1S to PT24H; got $duration." }
        return millis
    }
}

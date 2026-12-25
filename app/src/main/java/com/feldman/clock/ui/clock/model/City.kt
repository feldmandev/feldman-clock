package com.feldman.clock.ui.clock.model

import java.util.TimeZone
import kotlin.math.abs

data class City(
    val id: String,
    val name: String,
    val timeZone: String,
    val country: String = "",
    val state: String = ""
) {
    /** How far its clocks are ahead of the user's own at [now], summer time included: "+9 h", "−3:30 h". */
    fun aheadOfHere(now: Long = System.currentTimeMillis()): String {
        val minutes = (TimeZone.getTimeZone(timeZone).getOffset(now) - TimeZone.getDefault().getOffset(now)) / 60_000
        if (minutes == 0) return "Same time"
        val sign = if (minutes > 0) "+" else "−"
        val rest = abs(minutes) % 60
        return "$sign${abs(minutes) / 60}${if (rest > 0) ":%02d".format(rest) else ""} h"
    }
}

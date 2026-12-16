package com.feldman.clock.appcontrol

import androidx.appfunctions.AppFunctionContext
import androidx.appfunctions.AppFunctionElementNotFoundException
import androidx.appfunctions.AppFunctionInvalidArgumentException
import androidx.appfunctions.service.AppFunction
import com.feldman.clock.appcontrol.alarms.AlarmPatch
import com.feldman.clock.appcontrol.alarms.AlarmRepository

/** Alarm actions. Ids come from listAlarms. */
class AlarmFunctions(private val alarms: AlarmRepository) {

    /**
     * Lists every alarm with its time, repeat days, label, state, sound and next ring time.
     *
     * @param appFunctionContext The AppFunction execution context.
     * @return All alarms.
     */
    @AppFunction(isDescribedByKDoc = true)
    suspend fun listAlarms(appFunctionContext: AppFunctionContext): List<AlarmInfo> = alarms.list()

    /**
     * Creates an alarm and schedules it. Snooze, silence, volume ramp and flash start from the alarm defaults in settings.
     *
     * @param appFunctionContext The AppFunction execution context.
     * @param time Ring time, HH:mm in 24-hour form.
     * @param days Repeat days: mon, tue, wed, thu, fri, sat, sun, or weekdays, weekends, everyday. Omit or leave empty for a one-time alarm.
     * @param label Label shown on the alarm. Omit for none.
     * @param enabled Whether the alarm starts on. Default true.
     * @param sound Ringtone URI (content://…), default for the app's default alarm sound, or silent. Default: the app's default alarm sound.
     * @param vibrate Whether it vibrates. Default: the vibration default in settings.
     * @param date Fixed date yyyy-MM-dd for a one-time alarm. Omit to ring at the next occurrence of time.
     * @return The new alarm, with its id and next ring time.
     */
    @AppFunction(isDescribedByKDoc = true)
    suspend fun createAlarm(
        appFunctionContext: AppFunctionContext,
        time: String,
        days: List<String>? = null,
        label: String? = null,
        enabled: Boolean? = null,
        sound: String? = null,
        vibrate: Boolean? = null,
        date: String? = null,
    ): AlarmInfo = alarmErrors {
        alarms.create(AlarmPatch(time, days, label, enabled, sound, vibrate, date))
    }

    /**
     * Changes only the given fields of an alarm and reschedules it. Omitted parameters keep their value.
     *
     * @param appFunctionContext The AppFunction execution context.
     * @param alarmId Id from listAlarms.
     * @param time New ring time, HH:mm in 24-hour form.
     * @param days New repeat days (mon … sun, weekdays, weekends, everyday); an empty list makes it a one-time alarm.
     * @param label New label; empty removes it.
     * @param enabled Turns the alarm on or off.
     * @param sound Ringtone URI (content://…), default, or silent.
     * @param vibrate Whether it vibrates.
     * @param date Fixed date yyyy-MM-dd for a one-time alarm; empty clears it.
     * @return The alarm after the change.
     */
    @AppFunction(isDescribedByKDoc = true)
    suspend fun updateAlarm(
        appFunctionContext: AppFunctionContext,
        alarmId: Long,
        time: String? = null,
        days: List<String>? = null,
        label: String? = null,
        enabled: Boolean? = null,
        sound: String? = null,
        vibrate: Boolean? = null,
        date: String? = null,
    ): AlarmInfo = alarmErrors {
        val patch = AlarmPatch(time, days, label, enabled, sound, vibrate, date)
        if (patch.isEmpty) {
            throw IllegalArgumentException(
                "Nothing to change: pass at least one of time, days, label, enabled, sound, vibrate, date."
            )
        }
        alarms.update(alarmId, patch)
    }

    /**
     * Turns an alarm on (scheduling its next occurrence) or off.
     *
     * @param appFunctionContext The AppFunction execution context.
     * @param alarmId Id from listAlarms.
     * @param enabled True to turn it on, false to turn it off.
     * @return The alarm after the change.
     */
    @AppFunction(isDescribedByKDoc = true)
    suspend fun setAlarmEnabled(appFunctionContext: AppFunctionContext, alarmId: Long, enabled: Boolean): AlarmInfo =
        alarmErrors { alarms.setEnabled(alarmId, enabled) }

    /**
     * Destructive: deletes an alarm with its label, repeat days, sound and wake-up challenge. The app offers no way to bring it back.
     *
     * @param appFunctionContext The AppFunction execution context.
     * @param alarmId Id from listAlarms.
     * @return Which alarm was deleted.
     */
    @AppFunction(isDescribedByKDoc = true)
    suspend fun deleteAlarm(appFunctionContext: AppFunctionContext, alarmId: Long): ActionResult = alarmErrors {
        val removed = alarms.delete(alarmId)
        val name = removed.label.ifEmpty { "alarm" }
        ActionResult(removed.id.toString(), "Deleted $name at ${removed.time}.")
    }

    /**
     * Skips the next occurrence of an alarm, like Dismiss on the upcoming-alarm notification. A repeating alarm moves on to its following day; a one-time alarm turns off.
     *
     * @param appFunctionContext The AppFunction execution context.
     * @param alarmId Id from listAlarms.
     * @return The alarm after the skip, with its new next ring time.
     */
    @AppFunction(isDescribedByKDoc = true)
    suspend fun skipNextAlarm(appFunctionContext: AppFunctionContext, alarmId: Long): AlarmInfo =
        alarmErrors { alarms.skipNext(alarmId) }

    private inline fun <T> alarmErrors(block: () -> T): T = try {
        block()
    } catch (e: NoSuchElementException) {
        throw AppFunctionElementNotFoundException(e.message ?: "Unknown alarm")
    } catch (e: IllegalArgumentException) {
        throw AppFunctionInvalidArgumentException(e.message ?: "Invalid argument")
    }
}

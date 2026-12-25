package com.feldman.clock.appcontrol.alarms

import android.content.Context
import android.media.RingtoneManager
import android.net.Uri
import com.feldman.clock.alarm.AlarmStateManager
import com.feldman.clock.appcontrol.AlarmInfo
import com.feldman.clock.core.alarm.AlarmChallengePrefs
import com.feldman.clock.core.data.DataModel
import com.feldman.clock.core.data.Weekdays
import com.feldman.clock.core.storage.provider.Alarm
import com.feldman.clock.core.storage.provider.AlarmInstance
import com.feldman.clock.core.storage.provider.ClockContract.InstancesColumns
import com.feldman.clock.ui.alarm.applyDefaultAlarmSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.ZoneId
import java.util.Calendar

/**
 * Alarm operations for App Control, done the way the Alarms screen does them: rows go through
 * [Alarm] / [AlarmInstance] in the ClockProvider (whose content observers refresh the Alarms
 * screen), and every enabled alarm gets a fresh instance registered with [AlarmStateManager], which
 * schedules it with AlarmManager and updates the next-alarm indicator.
 */
class AlarmRepository(context: Context) {

    private val context = context.applicationContext
    private val resolver = this.context.contentResolver

    suspend fun list(): List<AlarmInfo> = withContext(Dispatchers.IO) {
        val instances = AlarmInstance.getInstances(resolver, null).groupBy { it.mAlarmId }
        Alarm.getAlarms(resolver, null).map { it.toInfo(instances[it.id].orEmpty()) }
    }

    suspend fun get(id: Long): AlarmInfo = withContext(Dispatchers.IO) {
        alarmOrThrow(id).toInfo(AlarmInstance.getInstancesByAlarmId(resolver, id))
    }

    /** Creates an alarm seeded from the alarm defaults, then applies [patch] (time is required). */
    suspend fun create(patch: AlarmPatch): AlarmInfo {
        val defaultSound = defaultSound()
        // Alarm() reads the default ringtone from DataModel, which only runs on the main thread.
        val alarm = withContext(Dispatchers.Main) { Alarm() }
        withContext(Dispatchers.IO) {
            alarm.enabled = true
            applyDefaultAlarmSettings(context, alarm)
            if (Uri.EMPTY == alarm.alert) {
                alarm.alert = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            }
            val fields = AlarmMapping.applyPatch(alarm.fields(), patch, LocalDate.now(), defaultSound)
            alarm.apply(fields)
            Alarm.addAlarm(resolver, alarm)
            if (alarm.enabled) schedule(alarm)
        }
        return get(alarm.id)
    }

    /** Changes only the fields [patch] names, then reschedules like the alarm editor does. */
    suspend fun update(id: Long, patch: AlarmPatch): AlarmInfo {
        val defaultSound = defaultSound()
        withContext(Dispatchers.IO) {
            val alarm = alarmOrThrow(id)
            val fields = AlarmMapping.applyPatch(alarm.fields(), patch, LocalDate.now(), defaultSound)
            alarm.apply(fields)
            saveAndReschedule(alarm)
        }
        return get(id)
    }

    suspend fun setEnabled(id: Long, enabled: Boolean): AlarmInfo {
        withContext(Dispatchers.IO) {
            val alarm = alarmOrThrow(id)
            alarm.enabled = enabled
            saveAndReschedule(alarm)
        }
        return get(id)
    }

    /** Deletes the alarm, its scheduled instances and its wake-up challenge. Returns what was removed. */
    suspend fun delete(id: Long): AlarmInfo = withContext(Dispatchers.IO) {
        val before = alarmOrThrow(id).toInfo(AlarmInstance.getInstancesByAlarmId(resolver, id))
        AlarmStateManager.deleteAllInstances(context, id)
        Alarm.deleteAlarm(resolver, id)
        AlarmChallengePrefs.clear(context, id)
        before
    }

    /**
     * Dismisses the next occurrence ahead of time, as the upcoming-alarm notification's Dismiss
     * does: a repeating alarm moves on to its following day, a one-time alarm turns off.
     */
    suspend fun skipNext(id: Long): AlarmInfo {
        withContext(Dispatchers.IO) {
            val alarm = alarmOrThrow(id)
            if (!alarm.enabled) throw IllegalArgumentException("Alarm $id is off; there is no occurrence to skip.")
            val upcoming = AlarmInstance.getInstancesByAlarmId(resolver, id)
                .filter { it.mAlarmState == InstancesColumns.SILENT_STATE || it.mAlarmState == InstancesColumns.NOTIFICATION_STATE }
                .minByOrNull { it.alarmTime.timeInMillis }
                ?: throw IllegalArgumentException(
                    "Alarm $id has no upcoming occurrence to skip (it may be ringing or snoozed)."
                )
            AlarmStateManager.setPreDismissState(context, upcoming)
        }
        return get(id)
    }

    private fun alarmOrThrow(id: Long): Alarm = Alarm.getAlarm(resolver, id)
        ?: throw NoSuchElementException(
            "No alarm with id $id. Existing ids: " +
                Alarm.getAlarms(resolver, null).joinToString(", ") { it.id.toString() }.ifEmpty { "none" } + "."
        )

    private fun saveAndReschedule(alarm: Alarm) {
        Alarm.updateAlarm(resolver, alarm)
        AlarmStateManager.deleteAllInstances(context, alarm.id)
        if (alarm.enabled) schedule(alarm)
    }

    private fun schedule(alarm: Alarm) {
        val instance = alarm.createInstanceAfter(Calendar.getInstance())
        AlarmInstance.addInstance(resolver, instance)
        AlarmStateManager.registerInstance(context, instance, true)
    }

    private suspend fun defaultSound(): String = withContext(Dispatchers.Main) {
        DataModel.dataModel.alarmRingtoneUriFromSettings.toString()
    }

    private fun Alarm.toInfo(instances: List<AlarmInstance>): AlarmInfo {
        val snoozedInstance = instances.firstOrNull { it.mAlarmState == InstancesColumns.SNOOZE_STATE }
        val pending = instances
            .filter { it.mAlarmState in PENDING_STATES }
            .minByOrNull { it.alarmTime.timeInMillis }
        val next = when {
            snoozedInstance != null -> snoozedInstance.alarmTime.timeInMillis
            pending != null -> pending.alarmTime.timeInMillis
            enabled -> getNextAlarmTime(Calendar.getInstance()).timeInMillis
            else -> null
        }
        return AlarmMapping.toInfo(
            id = id,
            fields = fields(),
            nextTriggerMillis = next,
            snoozed = snoozedInstance != null,
            skipped = instances.any { it.mAlarmState == InstancesColumns.PREDISMISSED_STATE },
            zone = ZoneId.systemDefault(),
        )
    }

    private fun Alarm.fields() = AlarmFields(
        hour = hour,
        minute = minutes,
        dayBits = daysOfWeek.mBits,
        label = label.orEmpty(),
        enabled = enabled,
        sound = alert?.takeUnless { it == Uri.EMPTY }?.toString() ?: AlarmMapping.SILENT,
        vibrate = vibrate,
        year = year,
        month = month,
        day = day,
    )

    private fun Alarm.apply(fields: AlarmFields) {
        hour = fields.hour
        minutes = fields.minute
        daysOfWeek = Weekdays.fromBits(fields.dayBits)
        label = fields.label
        enabled = fields.enabled
        alert = if (fields.sound == AlarmMapping.SILENT) Uri.EMPTY else Uri.parse(fields.sound)
        vibrate = fields.vibrate
        year = fields.year
        month = fields.month
        day = fields.day
    }

    private companion object {
        val PENDING_STATES = setOf(
            InstancesColumns.SILENT_STATE,
            InstancesColumns.NOTIFICATION_STATE,
            InstancesColumns.FIRED_STATE,
        )
    }
}

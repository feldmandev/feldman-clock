package com.feldman.clock.ui.alarm

import android.content.Context
import android.media.AudioManager
import com.feldman.clock.app.ClockApplication
import com.feldman.clock.core.storage.provider.Alarm
import com.feldman.clock.settings.SettingsDAO

/**
 * Fills [alarm] with the per-alarm settings a freshly created alarm should start from.
 *
 * Every value is seeded from the matching global setting, so whatever is configured in Alarm
 * settings is what a new alarm starts with. The per-alarm rows in the editor then override it
 * for that one alarm only. Shared by the Alarms screen and App Control's createAlarm.
 */
internal fun applyDefaultAlarmSettings(context: Context, alarm: Alarm) {
    val prefs = ClockApplication.getDefaultSharedPreferences(context)
    val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    alarm.vibrate = SettingsDAO.areAlarmVibrationsEnabledByDefault(prefs)
    alarm.flash = SettingsDAO.shouldTurnOnBackFlashForTriggeredAlarm(prefs)
    alarm.deleteAfterUse = SettingsDAO.isOccasionalAlarmDeletedByDefault(prefs)
    alarm.autoSilenceDuration = SettingsDAO.getAlarmTimeout(prefs)
    alarm.snoozeDuration = SettingsDAO.getSnoozeLength(prefs)
    alarm.missedAlarmRepeatLimit = SettingsDAO.getMissedAlarmRepeatLimit(prefs)
    alarm.crescendoDuration = SettingsDAO.getAlarmVolumeCrescendoDuration(prefs)
    alarm.alarmVolume = audioManager.getStreamVolume(AudioManager.STREAM_ALARM)
}

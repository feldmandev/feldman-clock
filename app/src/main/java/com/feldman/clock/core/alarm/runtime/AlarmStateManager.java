/*
 * Copyright (C) 2013 The Android Open Source Project
 * modified
 * SPDX-License-Identifier: Apache-2.0 AND GPL-3.0-only
 */

package com.feldman.clock.alarm;

import com.feldman.clock.app.MainActivity;

import static android.content.Context.ALARM_SERVICE;

import static com.feldman.clock.app.ClockApplication.getDefaultSharedPreferences;
import static com.feldman.clock.settings.PreferencesDefaultValues.ALARM_SNOOZE_DURATION_DISABLED;
import static com.feldman.clock.core.util.AlarmUtils.ACTION_NEXT_ALARM_CHANGED_BY_CLOCK;

import android.annotation.SuppressLint;
import android.app.AlarmManager;
import android.app.AlarmManager.AlarmClockInfo;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Build;
import android.os.UserManager;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.text.format.DateFormat;
import android.util.Log;
import android.widget.Toast;

import androidx.core.app.NotificationManagerCompat;

import com.feldman.clock.alarm.AlarmAlertWakeLock;
import com.feldman.clock.core.concurrent.AsyncHandler;

import com.feldman.clock.app.MainActivity;
import com.feldman.clock.R;
import com.feldman.clock.core.data.DataModel;
import com.feldman.clock.settings.SettingsDAO;
import com.feldman.clock.core.analytics.Events;
import com.feldman.clock.core.storage.provider.Alarm;
import com.feldman.clock.core.storage.provider.AlarmInstance;
import com.feldman.clock.core.util.AlarmUtils;
import com.feldman.clock.core.util.DeviceUtils;
import com.feldman.clock.core.util.FileLog;
import com.feldman.clock.core.util.RingtoneUtils;
import com.feldman.clock.core.util.Utils;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * This class handles all the state changes for alarm instances. You need to
 * register all alarm instances with the state manager if you want them to
 * be activated. If a major time change has occurred (ie. TIMEZONE_CHANGE, TIMESET_CHANGE),
 * then you must also re-register instances to fix their states.
 * <p>
 * Please see {@link #registerInstance) for special transitions when major time changes occur.
 * <p>
 * Following states:
 * <p>
 * SILENT_STATE:
 * This state is used when the alarm is activated, but doesn't need to display anything. It
 * is in charge of changing the alarm instance state to a NOTIFICATION_STATE.
 * <p>
 * NOTIFICATION_STATE:
 * This state is used to notify the user that the alarm will go off
 * It is in charge of triggering a FIRED_STATE or DISMISS_STATE
 * <p>
 * SNOOZED_STATE:
 * The SNOOZED_STATE behaves like a NOTIFICATION_STATE, but with a different message. It
 * also increments the alarm time in the instance to reflect the new snooze time.
 * <p>
 * FIRED_STATE:
 * The FIRED_STATE is used when the alarm is firing. It will start the AlarmService, and wait
 * until the user interacts with the alarm via SNOOZED_STATE or DISMISS_STATE change. If the user
 * doesn't then it might be change to MISSED_STATE if auto-silenced was enabled.
 * <p>
 * MISSED_STATE:
 * The MISSED_STATE is used when the alarm already fired, but the user could not interact with
 * it. At this point the alarm instance is dead and we check the parent alarm to see if we need
 * to disable or schedule a new alarm_instance. There is also a notification shown to the user
 * that he/she missed the alarm and that stays for
 * {@link AlarmInstance#MISSED_TIME_TO_LIVE_HOUR_OFFSET} or until the user acknownledges it.
 * <p>
 * DISMISS_STATE:
 * This is really a transient state that will properly delete the alarm instance. Use this state,
 * whenever you want to get rid of the alarm instance. This state will also check the alarm
 * parent to see if it should disable or schedule a new alarm instance.
 */
public final class AlarmStateManager extends BroadcastReceiver {

    // Intent action to trigger an instance state change.
    public static final String CHANGE_STATE_ACTION = "change_state";

    // Intent action to show the alarm and dismiss the instance
    public static final String SHOW_AND_DISMISS_ALARM_ACTION = "show_and_dismiss_alarm";

    // Extra key to set the desired state change.
    public static final String ALARM_STATE_EXTRA = "intent.extra.alarm.state";

    // Extra key to indicate the state change was launched from a notification.
    public static final String FROM_NOTIFICATION_EXTRA = "intent.extra.from.notification";

    // Intent category tags used to dismiss or snooze an alarm
    public static final String ALARM_DISMISS_TAG = "DISMISS_TAG";
    public static final String ALARM_SNOOZE_TAG = "SNOOZE_TAG";

    // Buffer time in seconds to fire alarm instead of marking it missed.
    public static final int ALARM_FIRE_BUFFER = 15;

    // Intent action for an AlarmManager alarm serving only to set the next alarm indicators
    private static final String INDICATOR_ACTION = "indicator";

    // Extra key to set the global broadcast id.
    private static final String ALARM_GLOBAL_ID_EXTRA = "intent.extra.alarm.global.id";

    // Intent category tag used when schedule state change intents in alarm manager.
    private static final String ALARM_MANAGER_TAG = "ALARM_MANAGER";

    // Scheduling slots. Every AlarmManager timer for an instance used to share one
    // PendingIntent (request code instance.hashCode(), identical filterEquals() intent, with
    // only the state extra differing -- and extras are ignored when matching). AlarmManager
    // could therefore hold just one pending transition per instance, so the fire time had to
    // be armed by the upcoming-notification broadcast that preceded it. A single dropped or
    // Doze-deferred broadcast silently lost the alarm. Each slot now resolves to its own
    // PendingIntent via a distinct request code and Intent identifier, so the fire time, the
    // upcoming notification and the auto-silence timeout are armed independently.
    private static final String SLOT_FIRE = "fire";
    private static final String SLOT_NOTIFICATION = "notification";
    private static final String SLOT_TIMEOUT = "timeout";
    private static final String[] ALL_SLOTS = {SLOT_FIRE, SLOT_NOTIFICATION, SLOT_TIMEOUT};

    private static String slotForState(int state) {
        return switch (state) {
            case AlarmInstance.FIRED_STATE -> SLOT_FIRE;
            case AlarmInstance.NOTIFICATION_STATE -> SLOT_NOTIFICATION;
            default -> SLOT_TIMEOUT;
        };
    }

    /**
     * Request code for one instance's slot. Must stay stable across processes and reboots or
     * the timer could never be cancelled again.
     */
    private static int requestCodeFor(AlarmInstance instance, String slot) {
        int slotIndex = 0;
        for (int i = 0; i < ALL_SLOTS.length; i++) {
            if (ALL_SLOTS[i].equals(slot)) {
                slotIndex = i + 1;
                break;
            }
        }
        return (int) (instance.mId * ALL_SLOTS.length + slotIndex);
    }
    private static final String ACTION_SET_POWEROFF_ALARM = "org.codeaurora.poweroffalarm.action.SET_ALARM";
    private static final String ACTION_CANCEL_POWEROFF_ALARM = "org.codeaurora.poweroffalarm.action.CANCEL_ALARM";
    private static final String POWER_OFF_ALARM_PACKAGE = "com.qualcomm.qti.poweroffalarm";
    private static final String TIME = "time";

    // Schedules alarm state transitions; can be mocked for testing purposes.
    private static final StateChangeScheduler sStateChangeScheduler = new AlarmManagerStateChangeScheduler();

    private static Calendar getCurrentTime() {
        return DataModel.getDataModel().getCalendar();
    }

    /**
     * Update the next alarm stored in framework.
     * This value is displayed:
     * <ul>
     *     <li>in the Clock app (alarm tab and standby)</li>
     *     <li>in the app's digital widgets (if accessible)</li>
     * </ul>
     * <p>
     * Note: This method performs operations that require access to credential-protected storage.
     * Therefore, if the user is currently locked (i.e., the device is in Direct Boot mode),
     * the update will be skipped to avoid runtime exceptions when accessing system services
     * like {@code AppWidgetManager}.</p>
     */
    private static void updateNextAlarm(Context context) {
        Context storageContext = Utils.getSafeStorageContext(context);

        // Important: Do not proceed if the user is locked (direct boot mode).
        // Updating widgets may fail because credential-protected storage
        // is not yet accessible, and AppWidgetManager.getAppWidgetIds() will throw an exception.
        // Fix https://github.com/BlackyHawky/Clock/issues/369#issuecomment-3344303993
        if (!DeviceUtils.isUserUnlocked(storageContext)) {
            return;
        }

        final AlarmInstance nextAlarm = getNextFiringAlarm(context);

        if (nextAlarm != null) {
            setPowerOffAlarm(context, nextAlarm);
        }

        updateNextAlarmInAlarmManager(context, nextAlarm);

        // Adding a Handler ensures better fluidity when activating/deactivating the alarm
        new Handler(context.getMainLooper()).postDelayed(() -> {
            Intent nextAlarmChangedIntent = new Intent(ACTION_NEXT_ALARM_CHANGED_BY_CLOCK);
            nextAlarmChangedIntent.setPackage(context.getPackageName());
            context.sendBroadcast(nextAlarmChangedIntent);

        }, 600);
    }

    /**
     * Returns an alarm instance of an alarm that's going to fire next.
     *
     * @param context application context
     * @return an alarm instance that will fire earliest relative to current time.
     */
    public static AlarmInstance getNextFiringAlarm(Context context) {
        final ContentResolver cr = context.getContentResolver();
        final String activeAlarmQuery = AlarmInstance.ALARM_STATE + "<" + AlarmInstance.FIRED_STATE;
        final List<AlarmInstance> alarmInstances = AlarmInstance.getInstances(cr, activeAlarmQuery);

        AlarmInstance nextAlarm = null;
        for (AlarmInstance instance : alarmInstances) {
            if (nextAlarm == null || instance.getAlarmTime().before(nextAlarm.getAlarmTime())) {
                nextAlarm = instance;
            }
        }
        return nextAlarm;
    }

    /**
     * Used in L and later devices where "next alarm" is stored in the Alarm Manager.
     */
    private static void updateNextAlarmInAlarmManager(Context context, AlarmInstance nextAlarm) {
        // Sets a surrogate alarm with alarm manager that provides the AlarmClockInfo for the
        // alarm that is going to fire next. The operation is constructed such that it is ignored
        // by AlarmStateManager.

        final AlarmManager alarmManager = (AlarmManager) context.getSystemService(ALARM_SERVICE);

        final int flags = (nextAlarm == null ? PendingIntent.FLAG_NO_CREATE : 0) | PendingIntent.FLAG_IMMUTABLE;
        final PendingIntent operation = PendingIntent.getBroadcast(context, 0,
                AlarmStateManager.createIndicatorIntent(context), flags);

        if (nextAlarm != null) {
            Log.i("AlarmService", "Setting upcoming AlarmClockInfo for alarm: " + nextAlarm.mId);
            long alarmTime = nextAlarm.getAlarmTime().getTimeInMillis();

            // Create an intent that can be used to show or edit details of the next alarm.
            PendingIntent viewIntent = PendingIntent.getActivity(context, nextAlarm.hashCode(),
                    AlarmNotifications.createViewAlarmIntent(context, nextAlarm),
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

            final AlarmClockInfo info = new AlarmClockInfo(alarmTime, viewIntent);
            updateNextAlarm(alarmManager, info, operation);
        } else if (operation != null) {
            Log.i("AlarmService", "Canceling upcoming AlarmClockInfo");
            alarmManager.cancel(operation);
        }
    }

    private static void updateNextAlarm(AlarmManager am, AlarmClockInfo info, PendingIntent op) {
        am.setAlarmClock(info, op);
    }

    /**
     * Used by dismissed and missed states, to update parent alarm. This will either
     * disable, delete or reschedule parent alarm.
     *
     * @param context  application context
     * @param instance to update parent for
     */
    private static void updateParentAlarm(Context context, AlarmInstance instance) {
        ContentResolver cr = context.getContentResolver();
        Alarm alarm = Alarm.getAlarm(cr, instance.mAlarmId);
        if (alarm == null) {
            Log.e("AlarmService", "Parent has been deleted with instance: " + instance);
            return;
        }

        if (!alarm.daysOfWeek.isRepeating()) {
            if (alarm.deleteAfterUse) {
                Log.i("AlarmService", "Deleting parent alarm: " + alarm.id);
                Alarm.deleteAlarm(cr, alarm.id);
                if (!DataModel.getDataModel().isApplicationInForeground()) {
                    final String time = DateFormat.getTimeFormat(context).format(instance.getAlarmTime().getTime());
                    Toast.makeText(context, context.getString(R.string.occasional_alarm_deleted, time),
                            Toast.LENGTH_LONG).show();
                }
            } else {
                Log.i("AlarmService", "Disabling parent alarm: " + alarm.id);
                alarm.enabled = false;
                Alarm.updateAlarm(cr, alarm);
            }
        } else {
            AlarmInstance nextRepeatedInstance;

            if (SettingsDAO.isDismissButtonDisplayedWhenAlarmEnabled(getDefaultSharedPreferences(context))) {
                // If the Dismiss button is permanently displayed, create the next instance only from the current instance.
                nextRepeatedInstance = alarm.createInstanceAfter(instance.getAlarmTime());
            } else {
                // Schedule the next repeating instance which may be before the current instance if a
                // time jump has occurred. Otherwise, if the current instance is the next instance
                // and has already been fired, schedule the subsequent instance.
                nextRepeatedInstance = alarm.createInstanceAfter(getCurrentTime());
                if (instance.mAlarmState > AlarmInstance.FIRED_STATE
                        && nextRepeatedInstance.getAlarmTime().equals(instance.getAlarmTime())) {
                    nextRepeatedInstance = alarm.createInstanceAfter(instance.getAlarmTime());
                }
            }

            Log.i("AlarmService", "Creating new instance for repeating alarm " + alarm.id + " at " +
                    AlarmUtils.getFormattedTime(context, nextRepeatedInstance.getAlarmTime()));
            AlarmInstance.addInstance(cr, nextRepeatedInstance);
            registerInstance(context, nextRepeatedInstance, true);
        }
    }

    /**
     * Utility method to create a proper change state intent.
     *
     * @param context  application context
     * @param tag      used to make intent differ from other state change intents.
     * @param instance to change state to
     * @param state    to change to.
     * @return intent that can be used to change an alarm instance state
     */
    public static Intent createStateChangeIntent(Context context, String tag,
                                                 AlarmInstance instance, Integer state) {
        // The reason is that evidence exists showing the jump between the
        // broadcast receiver (AlarmStateManager) and service (AlarmService) can be thwarted by the
        // Out Of Memory killer. If clock is killed during that jump, firing an alarm can fail to
        // occur. To be safer, the call begins in AlarmService, which has the power to display the
        // firing alarm if needed, so no jump is needed.
        
        // UPDATE: Targeting AlarmService directly fails on Android 10+ if app is in background.
        // We now target AlarmReceiver which acquires a WakeLock and starts the service in foreground.
        Intent intent = AlarmInstance.createIntent(context, AlarmReceiver.class, instance.mId);
        intent.setAction(CHANGE_STATE_ACTION);
        intent.addCategory(tag);
        intent.putExtra(ALARM_GLOBAL_ID_EXTRA, SettingsDAO.getGlobalIntentId(getDefaultSharedPreferences(context)));
        if (state != null) {
            // The identifier participates in Intent.filterEquals(); the state extra does not.
            // Setting it is what keeps each slot's PendingIntent distinct.
            intent.setIdentifier(slotForState(state));
            intent.putExtra(ALARM_STATE_EXTRA, state.intValue());
        }
        return intent;
    }

    /**
     * Schedule alarm instance state changes with {@link AlarmManager}.
     *
     * @param ctx      application context
     * @param time     to trigger state change
     * @param instance to change state to
     * @param newState to change to
     */
    private static void scheduleInstanceStateChange(Context ctx, Calendar time, AlarmInstance instance, int newState) {
        sStateChangeScheduler.scheduleInstanceStateChange(ctx, time, instance, newState);
    }

    /**
     * Cancel all {@link AlarmManager} timers for instance.
     *
     * @param ctx      application context
     * @param instance to disable all {@link AlarmManager} timers
     */
    private static void cancelScheduledInstanceStateChange(Context ctx, AlarmInstance instance) {
        sStateChangeScheduler.cancelScheduledInstanceStateChange(ctx, instance);
    }

    /**
     * This will set the alarm instance to the SILENT_STATE and update
     * the application notifications and schedule any state changes that need
     * to occur in the future.
     *
     * @param context  application context
     * @param instance to set state to
     */
    public static void setSilentState(Context context, AlarmInstance instance) {
        Log.i("AlarmService", "Setting silent state to instance " + instance.mId);

        // Update alarm in db
        ContentResolver contentResolver = context.getContentResolver();
        instance.mAlarmState = AlarmInstance.SILENT_STATE;
        AlarmInstance.updateInstance(contentResolver, instance);

        // Setup instance notification and scheduling timers
        AlarmNotifications.clearNotification(context, instance);
        armPendingInstance(context, instance);
    }

    /**
     * Arms the AlarmManager timers for an instance that has not fired yet.
     *
     * <p>The fire time is always armed directly, with {@code setAlarmClock}, and never depends on
     * the upcoming-notification broadcast having been delivered first. Previously the notification
     * broadcast was what armed the fire time, so an alarm more than
     * "notification reminder time" away was not registered with AlarmManager at all: if that one
     * broadcast was dropped, deferred by Doze or lost to a process kill, the alarm silently never
     * rang and the missing notification was the only symptom. Arming both independently means
     * losing the notification costs the notification and nothing else.</p>
     */
    private static void armPendingInstance(Context context, AlarmInstance instance) {
        scheduleInstanceStateChange(context, instance.getAlarmTime(), instance,
                AlarmInstance.FIRED_STATE);

        final Calendar notificationTime = instance.getNotificationTime(context);
        if (notificationTime.after(getCurrentTime())) {
            scheduleInstanceStateChange(context, notificationTime, instance,
                    AlarmInstance.NOTIFICATION_STATE);
        }
    }

    /**
     * This will set the alarm instance to the NOTIFICATION_STATE and update
     * the application notifications and schedule any state changes that need
     * to occur in the future.
     *
     * @param context  application context
     * @param instance to set state to
     */
    public static void setNotificationState(Context context, AlarmInstance instance) {
        Log.i("AlarmService", "Setting notification state to instance " + instance.mId);

        // Update alarm state in db
        ContentResolver contentResolver = context.getContentResolver();
        instance.mAlarmState = AlarmInstance.NOTIFICATION_STATE;
        AlarmInstance.updateInstance(contentResolver, instance);

        // Setup instance notification and scheduling timers
        AlarmNotifications.showUpcomingNotification(context, instance);
        // Re-arm rather than assume the fire timer set when the instance was registered is still
        // there; scheduling is idempotent, so this is a cheap self-heal on every wake-up.
        scheduleInstanceStateChange(context, instance.getAlarmTime(), instance, AlarmInstance.FIRED_STATE);
    }

    /**
     * This will set the alarm instance to the FIRED_STATE and update
     * the application notifications and schedule any state changes that need
     * to occur in the future.
     *
     * @param context  application context
     * @param instance to set state to
     */
    public static void setFiredState(Context context, AlarmInstance instance) {
        Log.i("AlarmService", "Setting fire state to instance " + instance.mId);
        FileLog.i("AlarmStateManager", "-> FIRED instance " + instance.mId);

        // Update alarm state in db
        ContentResolver contentResolver = context.getContentResolver();
        instance.mAlarmState = AlarmInstance.FIRED_STATE;

        // If the alarm ringtone is set to "Random", assign a random ringtone uri to the alarm.
        Alarm alarm = Alarm.getAlarm(context.getContentResolver(), instance.mAlarmId);
        if (alarm != null) {
            if (RingtoneUtils.isRandomRingtone(alarm.alert)) {
                instance.mRingtone = RingtoneUtils.getRandomRingtoneUri();
            } else if (RingtoneUtils.isRandomCustomRingtone(alarm.alert)) {
                instance.mRingtone = RingtoneUtils.getRandomCustomRingtoneUri();
            }
        }

        AlarmInstance.updateInstance(contentResolver, instance);

        if (instance.mAlarmId != null) {
            // if the time changed *backward* and pushed an instance from missed back to fired,
            // remove any other scheduled instances that may exist
            AlarmInstance.deleteOtherInstances(context, contentResolver, instance.mAlarmId, instance.mId);
        }

        Events.sendAlarmEvent(R.string.action_fire, 0);

        Calendar timeout = instance.getTimeout(context);
        if (timeout != null) {
            scheduleInstanceStateChange(context, timeout, instance, AlarmInstance.MISSED_STATE);
        }

        // Instance not valid anymore, so find next alarm that will fire and notify system
        updateNextAlarm(context);
    }

    /**
     * This will set the alarm instance to the SNOOZE_STATE and update
     * the application notifications and schedule any state changes that need
     * to occur in the future.
     *
     * @param context  application context
     * @param instance to set state to
     */
    public static void setSnoozeState(final Context context, AlarmInstance instance, boolean showToast) {
        final SharedPreferences prefs = getDefaultSharedPreferences(context);
        final int snoozeMinutes = instance.mSnoozeDuration;
        Calendar newAlarmTime = Calendar.getInstance();
        // If the "Snooze duration" setting has been set to "None" simply dismiss the alarm.
        if (snoozeMinutes == ALARM_SNOOZE_DURATION_DISABLED) {
            deleteInstanceAndUpdateParent(context, instance);
            return;
        }

        // Stop alarm if this instance is firing it; a double vibration will be performed if enabled in settings
        // to indicate that the alarm is correctly snoozed.
        if (SettingsDAO.areSnoozedOrDismissedAlarmVibrationsEnabled(prefs)) {
            AlarmService.stopAlarmWithDoubleVibration(context, instance);
        } else {
            AlarmService.stopAlarm(context, instance);
        }

        // Calculate the new snooze alarm time
        newAlarmTime.add(Calendar.MINUTE, snoozeMinutes);

        // Update alarm state and new alarm time in db.
        Log.i("AlarmService", "Setting snoozed state to instance " + instance.mId + " for "
                + AlarmUtils.getFormattedTime(context, newAlarmTime));
        instance.setAlarmTime(newAlarmTime);
        instance.mAlarmState = AlarmInstance.SNOOZE_STATE;
        AlarmInstance.updateInstance(context.getContentResolver(), instance);

        // Setup instance notification and scheduling timers
        AlarmNotifications.showSnoozeNotification(context, instance);
        // Drop the auto-silence timer armed by setFiredState. It shared a PendingIntent with the
        // fire timer before, so re-arming the fire below used to replace it; now it would survive
        // and mark the alarm missed partway through the snooze.
        cancelScheduledInstanceStateChange(context, instance);
        scheduleInstanceStateChange(context, instance.getAlarmTime(), instance, AlarmInstance.FIRED_STATE);

        // Display the snooze minutes in a toast.
        if (showToast) {
            final Handler mainHandler = new Handler(context.getMainLooper());
            final Runnable myRunnable = () -> {
                String displayTime = String.format(context.getResources()
                                .getQuantityText(R.plurals.alarm_alert_snooze_set, snoozeMinutes).toString(), snoozeMinutes);
                Toast.makeText(context, displayTime, Toast.LENGTH_LONG).show();
            };
            mainHandler.post(myRunnable);
        }

        // Instance time changed, so find next alarm that will fire and notify system
        updateNextAlarm(context);
    }

    /**
     * This will set the alarm instance to the MISSED_STATE and update
     * the application notifications and schedule any state changes that need
     * to occur in the future.
     *
     * @param context  application context
     * @param instance to set state to
     */
    public static void setMissedState(Context context, AlarmInstance instance) {
        Log.i("AlarmService", "Setting missed state to instance " + instance.mId);
        FileLog.i("AlarmStateManager", "-> MISSED instance " + instance.mId);

        ContentResolver contentResolver = context.getContentResolver();
        Alarm alarm = Alarm.getAlarm(contentResolver, instance.mAlarmId);
        boolean isDeleteAfterUse = alarm != null && !alarm.daysOfWeek.isRepeating() && alarm.deleteAfterUse;

        // If it's an occasional alarm, there's no need to mark it as missed; just delete it.
        if (isDeleteAfterUse) {
            deleteInstanceAndUpdateParent(context, instance);
            return;
        }

        final int maxMissedAlarmRepeatCount = instance.mMissedAlarmRepeatLimit;

        // If the "Silence after" or the "Repeat missed alarms" feature has been set to "Never"
        // in Settings or in the expanded alarm view, the alarm is snoozed instead of marked as missed.
        Log.i("AlarmService", "Marking instance as MISSED: " + instance.mId);

        // Stop alarm if this instance is firing it
        AlarmService.stopAlarm(context, instance);

        // Check parent if it needs to reschedule, disable or delete itself
        if (instance.mAlarmId != null) {
            updateParentAlarm(context, instance);
        }

        // Update alarm state
        instance.mAlarmState = AlarmInstance.MISSED_STATE;
        AlarmInstance.updateInstance(contentResolver, instance);

        // Setup instance notification and scheduling timers
        AlarmNotifications.showMissedNotification(context, instance);
        scheduleInstanceStateChange(
                context, instance.getMissedTimeToLive(), instance, AlarmInstance.DISMISSED_STATE);

        cancelPowerOffAlarm(context, instance);
        // Instance is not valid anymore, so find next alarm that will fire and notify system
        updateNextAlarm(context);
    }

    /**
     * This will set the alarm instance to the PREDISMISSED_STATE and schedule an instance state
     * change to DISMISSED_STATE at the regularly scheduled firing time.
     *
     * @param context  application context
     * @param instance to set state to
     */
    public static void setPreDismissState(Context context, AlarmInstance instance) {
        Log.i("AlarmService", "Setting predismissed state to instance " + instance.mId);

        // Stop alarm if this instance is firing it; a single vibration will be performed if enabled in settings
        // to indicate that the alarm is correctly dismissed.
        if (SettingsDAO.areSnoozedOrDismissedAlarmVibrationsEnabled(getDefaultSharedPreferences(context))) {
            AlarmService.stopAlarmWithSingleVibration(context, instance);
        }

        // Update alarm in database
        final ContentResolver contentResolver = context.getContentResolver();
        instance.mMissedAlarmCurrentCount = 0;
        instance.mAlarmState = AlarmInstance.PREDISMISSED_STATE;
        AlarmInstance.updateInstance(contentResolver, instance);

        // Setup instance notification and scheduling timers
        AlarmNotifications.clearNotification(context, instance);
        // Tear the pending fire and upcoming-notification timers down explicitly. They used to
        // share a single PendingIntent with the dismiss timer, so scheduling the dismiss below
        // happened to overwrite the fire; now that each slot is its own PendingIntent that
        // implicit replacement is gone, and leaving the fire armed would ring an alarm the user
        // has already dismissed.
        cancelScheduledInstanceStateChange(context, instance);
        scheduleInstanceStateChange(context, instance.getAlarmTime(), instance, AlarmInstance.DISMISSED_STATE);

        // Check parent if it needs to reschedule, disable or delete itself
        if (instance.mAlarmId != null) {
            updateParentAlarm(context, instance);
        }

        // When the alarm is dismissed from the notification and all days of the week are selected,
        // correctly display the next occurrence in the alarm item.
        final SharedPreferences prefs = getDefaultSharedPreferences(context);
        final Alarm alarm = Alarm.getAlarm(contentResolver, instance.mAlarmId);
        if (alarm != null && !alarm.isRepeatDayStyleEnabled(prefs)) {
            alarm.enableRepeatDayStyleIfAllDaysSelected(prefs);
        }

        cancelPowerOffAlarm(context, instance);
        updateNextAlarm(context);
    }

    /**
     * This just sets the alarm instance to DISMISSED_STATE.
     */
    public static void setDismissState(Context context, AlarmInstance instance) {
        Log.i("AlarmService", "Setting dismissed state to instance " + instance.mId);
        FileLog.i("AlarmStateManager", "-> DISMISSED instance " + instance.mId);
        instance.mMissedAlarmCurrentCount = 0;
        instance.mAlarmState = AlarmInstance.DISMISSED_STATE;
        final ContentResolver contentResolver = context.getContentResolver();
        AlarmInstance.updateInstance(contentResolver, instance);

        // Clean up styled repeat day if needed
        Alarm alarm = Alarm.getAlarm(contentResolver, instance.mAlarmId);
        final SharedPreferences prefs = getDefaultSharedPreferences(context);
        if (alarm != null && alarm.isRepeatDayStyleEnabled(prefs)) {
            alarm.removeRepeatDayStyle(prefs);
        }

        cancelPowerOffAlarm(context, instance);
    }

    /**
     * This will delete the alarm instance, update the application notifications, and schedule
     * any state changes that need to occur in the future.
     *
     * @param context  application context
     * @param instance to set state to
     */
    public static void deleteInstanceAndUpdateParent(Context context, AlarmInstance instance) {
        Log.i("AlarmService", "Deleting instance " + instance.mId + " and updating parent alarm.");

        // Stop alarm if this instance is firing it; a single vibration will be performed if enabled in settings
        // to indicate that the alarm is correctly dismissed.
        if (SettingsDAO.areSnoozedOrDismissedAlarmVibrationsEnabled(getDefaultSharedPreferences(context))) {
            AlarmService.stopAlarmWithSingleVibration(context, instance);
        } else {
            // Stop alarm if this instance is firing it
            AlarmService.stopAlarm(context, instance);
        }

        // Remove all other timers and notifications associated to it
        unregisterInstance(context, instance);

        // Check parent if it needs to reschedule, disable or delete itself
        if (instance.mAlarmId != null) {
            updateParentAlarm(context, instance);
        }

        // Delete instance as it is not needed anymore
        AlarmInstance.deleteInstance(context.getContentResolver(), instance.mId);

        // Instance is not valid anymore, so find next alarm that will fire and notify system
        updateNextAlarm(context);
    }

    /**
     * This will set the instance state to DISMISSED_STATE and remove its notifications and
     * alarm timers.
     *
     * @param context  application context
     * @param instance to unregister
     */
    public static void unregisterInstance(Context context, AlarmInstance instance) {
        Log.i("AlarmService", "Unregistering instance " + instance.mId);
        AlarmNotifications.clearNotification(context, instance);
        cancelScheduledInstanceStateChange(context, instance);
        setDismissState(context, instance);
    }

    /**
     * This registers the AlarmInstance to the state manager. This will look at the instance
     * and choose the most appropriate state to put it in. This is primarily used by new
     * alarms, but it can also be called when the system time changes.
     * <p>
     * Most state changes are handled by the states themselves, but during major time changes we
     * have to correct the alarm instance state. This means we have to handle special cases as
     * describe below:
     *
     * <ul>
     *     <li>Make sure all dismissed alarms are never re-activated</li>
     *     <li>Make sure pre-dismissed alarms stay predismissed</li>
     *     <li>Make sure firing alarms stayed fired unless they should be auto-silenced</li>
     *     <li>Missed instance that have parents should be re-enabled if we went back in time</li>
     *     <li>If alarm was SNOOZED, then show the notification but don't update time</li>
     *     <li>If low priority notification was hidden, then make sure it stays hidden</li>
     * </ul>
     * <p>
     * If none of these special case are found, then we just check the time and see what is the
     * proper state for the instance.
     *
     * @param context  application context
     * @param instance to register
     */
    public static void registerInstance(Context context, AlarmInstance instance, boolean updateNextAlarm) {
        Log.i("AlarmService", "Registering instance: " + instance.mId);
        final ContentResolver cr = context.getContentResolver();
        final Alarm alarm = Alarm.getAlarm(cr, instance.mAlarmId);
        final Calendar currentTime = getCurrentTime();
        final Calendar alarmTime = instance.getAlarmTime();
        final Calendar timeoutTime = instance.getTimeout(context);
        final Calendar notificationTime = instance.getNotificationTime(context);
        final Calendar missedTTL = instance.getMissedTimeToLive();

        // Handle special use cases here
        if (instance.mAlarmState == AlarmInstance.DISMISSED_STATE) {
            // This should never happen, but add a quick check here
            Log.e("AlarmService", "Alarm Instance is dismissed, but never deleted");
            deleteInstanceAndUpdateParent(context, instance);
            return;
        } else if (instance.mAlarmState == AlarmInstance.FIRED_STATE) {
            // Keep alarm firing, unless it should be timed out
            boolean hasTimeout = timeoutTime != null && currentTime.after(timeoutTime);
            if (!hasTimeout) {
                setFiredState(context, instance);
                return;
            }
        } else if (instance.mAlarmState == AlarmInstance.MISSED_STATE) {
            if (currentTime.before(alarmTime)) {
                if (instance.mAlarmId == null) {
                    Log.i("AlarmService", "Cannot restore missed instance for one-time alarm");
                    // This instance parent got deleted (ie. deleteAfterUse), so we should not re-activate it.
                    deleteInstanceAndUpdateParent(context, instance);
                    return;
                }

                // TODO: This will re-activate missed snoozed alarms, but will
                //  use our normal notifications. This is not ideal, but very rare use-case.
                //  We should look into fixing this in the future.

                // Make sure we re-enable the parent alarm of the instance
                // because it will get activated by by the below code
                Objects.requireNonNull(alarm).enabled = true;
                Alarm.updateAlarm(cr, alarm);
            }
        } else if (instance.mAlarmState == AlarmInstance.PREDISMISSED_STATE) {
            if (currentTime.before(alarmTime)) {
                setPreDismissState(context, instance);
            } else {
                deleteInstanceAndUpdateParent(context, instance);
            }
            return;
        }

        // Fix states that are time sensitive
        if (currentTime.after(missedTTL)) {
            // Alarm is so old, just dismiss it
            deleteInstanceAndUpdateParent(context, instance);
        } else if (currentTime.after(alarmTime)) {
            // There is a chance that the TIME_SET occurred right when the alarm should go off, so
            // we need to add a check to see if we should fire the alarm instead of marking it missed.
            Calendar alarmBuffer = Calendar.getInstance();
            alarmBuffer.setTime(alarmTime.getTime());
            alarmBuffer.add(Calendar.SECOND, ALARM_FIRE_BUFFER);
            if (currentTime.before(alarmBuffer)) {
                setFiredState(context, instance);
            } else {
                setMissedState(context, instance);
            }
        } else if (instance.mAlarmState == AlarmInstance.SNOOZE_STATE) {
            // We only want to display snooze notification and not update the time,
            // so handle showing the notification directly
            AlarmNotifications.showSnoozeNotification(context, instance);
            scheduleInstanceStateChange(context, instance.getAlarmTime(), instance, AlarmInstance.FIRED_STATE);
        } else if (currentTime.after(notificationTime)) {
            com.feldman.clock.core.util.FileLog.i("AlarmStateManager", "Notifications: Current time " + currentTime.getTime() + " is after notification time " + notificationTime.getTime() + ". Showing notification.");
            setNotificationState(context, instance);
        } else {
            com.feldman.clock.core.util.FileLog.i("AlarmStateManager", "Notifications: Current time " + currentTime.getTime() + " is before notification time " + notificationTime.getTime() + ". Scheduling silent state.");
            // Alarm is still active, so initialize as a silent alarm
            setSilentState(context, instance);
        }

        // The caller prefers to handle updateNextAlarm for optimization
        if (updateNextAlarm) {
            updateNextAlarm(context);
        }
    }

    /**
     * This will delete and unregister all instances associated with alarmId, without affect
     * the alarm itself. This should be used whenever modifying or deleting an alarm.
     *
     * @param context application context
     * @param alarmId to find instances to delete.
     */
    public static void deleteAllInstances(Context context, long alarmId) {
        Log.i("AlarmService", "Deleting all instances of alarm: " + alarmId);
        ContentResolver cr = context.getContentResolver();
        List<AlarmInstance> instances = AlarmInstance.getInstancesByAlarmId(cr, alarmId);
        for (AlarmInstance instance : instances) {
            // Unregistering cancels the timers, including the one that silences the alarm, but does
            // not stop the sound: turning off a ringing alarm would leave it ringing for good.
            if (instance.mAlarmState == AlarmInstance.FIRED_STATE) {
                AlarmService.stopAlarm(context, instance);
            }
            unregisterInstance(context, instance);
            AlarmInstance.deleteInstance(context.getContentResolver(), instance.mId);
        }
        updateNextAlarm(context);
    }

    /**
     * Re-arms every pending alarm instance from the database.
     *
     * <p>AlarmManager registrations are not durable: a dropped or Doze-deferred broadcast, a
     * process kill, a force-stop or a global-id bump can all leave an enabled alarm with nothing
     * armed, and until now nothing ever noticed -- the alarm just never rang. Scheduling is
     * idempotent, so running this whenever the app starts costs nothing and repairs that state.
     * It deliberately only re-arms; deciding that an instance is obsolete stays with
     * {@link #fixAlarmInstances}.</p>
     */
    public static void reArmPendingInstances(Context context) {
        // Never run while the user is locked. During direct boot only part of the storage is
        // readable, so an instance can look parentless purely because its alarm row cannot be
        // read yet -- acting on that would silently drop a real alarm.
        final UserManager userManager = context.getSystemService(UserManager.class);
        if (userManager != null && !userManager.isUserUnlocked()) {
            FileLog.i("AlarmStateManager", "Skipping re-arm sweep: user is locked");
            return;
        }
        try {
            final ContentResolver cr = context.getContentResolver();
            final Calendar now = getCurrentTime();
            int rearmed = 0;
            int disarmed = 0;
            int cleared = 0;
            final List<Long> overdue = new ArrayList<>();
            for (AlarmInstance instance : AlarmInstance.getInstances(cr, null)) {
                final int state = instance.mAlarmState;
                if (state == AlarmInstance.DISMISSED_STATE || state == AlarmInstance.MISSED_STATE
                        || state == AlarmInstance.PREDISMISSED_STATE) {
                    // These must never ring again, but a fire timer armed before they reached this
                    // state can still be sitting in AlarmManager -- that is exactly how a
                    // dismissed alarm goes off anyway. Tear the timers down without touching the
                    // row, which the normal dismiss/missed lifecycle still owns.
                    if (instance.getAlarmTime().after(now)) {
                        FileLog.i("AlarmStateManager", "Clearing stale timers for non-firing instance "
                                + instance.mId + " (state " + state + ")");
                        cancelScheduledInstanceStateChange(context, instance);
                        cleared++;
                    }
                    continue;
                }
                if (!now.before(instance.getAlarmTime())) {
                    // Already due or overdue. A pre-ring instance well past its time never fired:
                    // its timers were lost (for example to a crash mid-transition), and because a
                    // repeating alarm only gets its next instance once this one resolves, the
                    // alarm stays dead on every later day too. Hand it back to the state machine.
                    if (isStrandedOverdue(instance, now)) {
                        overdue.add(instance.mId);
                    }
                    continue;
                }

                // A surviving instance whose alarm the user switched off keeps a live timer and
                // rings an alarm they already dismissed, so its timers are dropped. Only the
                // timers: this sweep never deletes an instance or edits an alarm. It runs on
                // every process start, including the one that wakes the app to ring, so anything
                // destructive here would risk removing a real alarm on a transient bad read --
                // exactly the failure it exists to prevent. Row lifecycle stays with
                // fixAlarmInstances and the normal dismiss paths.
                //
                // A missing parent row is deliberately left alone. It usually does mean an
                // orphan, but it is also what a partial or failed read looks like, and
                // fixAlarmInstances already reaps orphans on boot where it can be sure.
                if (instance.mAlarmId != null) {
                    final Alarm parent = Alarm.getAlarm(cr, instance.mAlarmId);
                    if (parent == null) {
                        FileLog.w("AlarmStateManager", "Instance " + instance.mId + " has no parent "
                                + instance.mAlarmId + "; leaving it for fixAlarmInstances");
                    } else if (!parent.enabled) {
                        FileLog.i("AlarmStateManager", "Disarming instance " + instance.mId
                                + ": parent alarm " + instance.mAlarmId + " is disabled");
                        cancelScheduledInstanceStateChange(context, instance);
                        disarmed++;
                        continue;
                    }
                }

                if (state == AlarmInstance.SNOOZE_STATE) {
                    scheduleInstanceStateChange(context, instance.getAlarmTime(), instance,
                            AlarmInstance.FIRED_STATE);
                } else {
                    armPendingInstance(context, instance);
                }
                rearmed++;
            }
            FileLog.i("AlarmStateManager", "Re-arm sweep: armed " + rearmed + ", disarmed "
                    + disarmed + " (parent off), cleared " + cleared + " stale timer(s), "
                    + overdue.size() + " stranded overdue");
            updateNextAlarm(context);
            if (!overdue.isEmpty()) {
                // The state machine shows toasts and notifications, so run it where every other
                // transition runs: on the main thread.
                final Context appContext = context.getApplicationContext();
                new Handler(Looper.getMainLooper()).post(() -> resolveStrandedInstances(appContext, overdue));
            }
        } catch (Exception e) {
            FileLog.e("AlarmStateManager", "Failed to re-arm pending instances", e);
        }
    }

    /**
     * Minutes an unfired pre-ring instance must be overdue before the sweep treats it as
     * stranded. Generous, so it can never race the fire broadcast that is waking the process.
     */
    private static final int STRANDED_OVERDUE_MINUTES = 5;

    private static boolean isStrandedOverdue(AlarmInstance instance, Calendar now) {
        final int state = instance.mAlarmState;
        if (state != AlarmInstance.SILENT_STATE && state != AlarmInstance.NOTIFICATION_STATE) {
            return false;
        }
        final Calendar threshold = instance.getAlarmTime();
        threshold.add(Calendar.MINUTE, STRANDED_OVERDUE_MINUTES);
        return now.after(threshold);
    }

    /**
     * Resolves instances that should have rung but never did, so their alarms move on to the next
     * occurrence. {@link #registerInstance} marks each one missed, or deletes it when it is past
     * its missed time-to-live, and either way schedules the parent's next repeat.
     */
    private static void resolveStrandedInstances(Context context, List<Long> instanceIds) {
        final ContentResolver cr = context.getContentResolver();
        for (long id : instanceIds) {
            try {
                // Re-read: anything may have happened since the sweep looked.
                final AlarmInstance instance = AlarmInstance.getInstance(cr, id);
                if (instance == null || !isStrandedOverdue(instance, getCurrentTime())) {
                    continue;
                }
                // Same rule as the rest of the sweep: never act on an instance whose parent is
                // missing or switched off; that lifecycle belongs to fixAlarmInstances.
                if (instance.mAlarmId == null) {
                    continue;
                }
                final Alarm parent = Alarm.getAlarm(cr, instance.mAlarmId);
                if (parent == null || !parent.enabled) {
                    continue;
                }
                FileLog.i("AlarmStateManager", "Resolving stranded instance " + id + " of alarm "
                        + instance.mAlarmId + ", due " + instance.getAlarmTime().getTime());
                registerInstance(context, instance, false);
            } catch (Exception e) {
                FileLog.e("AlarmStateManager", "Failed to resolve stranded instance " + id, e);
            }
        }
        updateNextAlarm(context);
    }

    /**
     * Fix and update all alarm instance when a time change event occurs.
     *
     * @param context application context
     */
    public static void fixAlarmInstances(Context context) {
        Log.i("AlarmService", "Fixing alarm instances");
        // Register all instances after major time changes or when phone restarts
        final ContentResolver contentResolver = context.getContentResolver();
        final Calendar currentTime = getCurrentTime();

        // Sort the instances in reverse chronological order so that later instances are fixed or deleted
        // before re-scheduling prior instances (which may re-create or update the later instances).
        final List<AlarmInstance> instances = AlarmInstance.getInstances(contentResolver, null);
        Collections.sort(instances, (lhs, rhs) -> rhs.getAlarmTime().compareTo(lhs.getAlarmTime()));

        for (AlarmInstance instance : instances) {
            final Alarm alarm = Alarm.getAlarm(contentResolver, instance.mAlarmId);
            if (alarm == null) {
                unregisterInstance(context, instance);
                AlarmInstance.deleteInstance(contentResolver, instance.mId);
                Log.e("AlarmService", "Found instance without matching alarm; deleting instance %s");
                continue;
            }
            final Calendar priorAlarmTime = alarm.getPreviousAlarmTime(instance.getAlarmTime());
            final Calendar missedTTLTime = instance.getMissedTimeToLive();
            if (currentTime.before(priorAlarmTime) || currentTime.after(missedTTLTime)) {
                final Calendar oldAlarmTime = instance.getAlarmTime();
                final Calendar newAlarmTime = alarm.getNextAlarmTime(currentTime);
                final CharSequence oldTime = DateFormat.format("MM/dd/yyyy hh:mm a", oldAlarmTime);
                final CharSequence newTime = DateFormat.format("MM/dd/yyyy hh:mm a", newAlarmTime);
                Log.i("AlarmService", "A time change has caused an existing alarm scheduled to fire at %s to" +
                        " be replaced by a new alarm scheduled to fire at %s");

                // The time change is so dramatic the AlarmInstance doesn't make any sense;
                // remove it and schedule the new appropriate instance.
                AlarmStateManager.deleteInstanceAndUpdateParent(context, instance);
            } else {
                registerInstance(context, instance, false);
            }
        }

        updateNextAlarm(context);
    }

    /**
     * Utility method to set alarm instance state via constants.
     *
     * @param context  application context
     * @param instance to change state on
     * @param state    to change to
     */
    private static void setAlarmState(Context context, AlarmInstance instance, int state) {
        if (instance == null) {
            Log.e("AlarmService", "Null alarm instance while setting state to %d");
            return;
        }
        switch (state) {
            case AlarmInstance.SILENT_STATE -> setSilentState(context, instance);
            case AlarmInstance.NOTIFICATION_STATE -> setNotificationState(context, instance);
            case AlarmInstance.FIRED_STATE -> setFiredState(context, instance);
            case AlarmInstance.SNOOZE_STATE -> setSnoozeState(context, instance, true);
            case AlarmInstance.MISSED_STATE -> setMissedState(context, instance);
            case AlarmInstance.PREDISMISSED_STATE -> setPreDismissState(context, instance);
            case AlarmInstance.DISMISSED_STATE -> deleteInstanceAndUpdateParent(context, instance);
            default -> Log.e("AlarmService", "Trying to change to unknown alarm state: " + state);
        }
    }

    public static void handleIntent(Context context, Intent intent) {
        final String action = intent.getAction();
        Log.v("AlarmService", "AlarmStateManager received intent " + intent);
        if (CHANGE_STATE_ACTION.equals(action)) {
            Uri uri = intent.getData();
            AlarmInstance instance = AlarmInstance.getInstance(context.getContentResolver(), AlarmInstance.getId(uri));
            if (instance == null) {
                Log.e("AlarmService", "Can not change state for unknown instance: " + uri);
                return;
            }

            int globalId = SettingsDAO.getGlobalIntentId(getDefaultSharedPreferences(context));
            int intentId = intent.getIntExtra(ALARM_GLOBAL_ID_EXTRA, -1);
            int alarmState = intent.getIntExtra(ALARM_STATE_EXTRA, -1);
            if (intentId != globalId) {
                Log.i("AlarmService", "IntentId: " + intentId + " GlobalId: " + globalId + " AlarmState: " + alarmState);
                // The global id is bumped on every boot, time change, locale change and package
                // replace, which stales every already-armed PendingIntent until something
                // re-registers it. Dropping a fire on that basis silently loses the alarm -- and
                // loses all of them at once, since one bump stales the lot. A stale id means
                // "this was armed before the last environment change", not "this is bogus", so
                // only non-firing bookkeeping transitions may be discarded for it.
                final boolean isFiring = alarmState == AlarmInstance.FIRED_STATE;
                if (!isFiring && !intent.hasCategory(ALARM_DISMISS_TAG)
                        && !intent.hasCategory(ALARM_SNOOZE_TAG)) {
                    Log.i("AlarmService", "Ignoring old Intent");
                    return;
                }
                if (isFiring) {
                    FileLog.w("AlarmStateManager", "Firing instance " + instance.mId
                            + " from a stale intent (id " + intentId + " vs " + globalId
                            + "); honouring it rather than dropping the alarm");
                }
            }

            if (intent.getBooleanExtra(FROM_NOTIFICATION_EXTRA, false)) {
                if (intent.hasCategory(ALARM_DISMISS_TAG)) {
                    Events.sendAlarmEvent(R.string.action_dismiss, R.string.label_notification);
                } else if (intent.hasCategory(ALARM_SNOOZE_TAG)) {
                    Events.sendAlarmEvent(R.string.action_snooze, R.string.label_notification);
                }
            }

            if (alarmState >= 0) {
                setAlarmState(context, instance, alarmState);
            } else {
                registerInstance(context, instance, true);
            }
        } else if (SHOW_AND_DISMISS_ALARM_ACTION.equals(action)) {
            Uri uri = intent.getData();
            AlarmInstance instance = AlarmInstance.getInstance(context.getContentResolver(), AlarmInstance.getId(uri));

            if (instance == null) {
                Log.e("AlarmService", "Null AlarmInstance for SHOW_AND_DISMISS");
                // Dismiss the notification
                final int id = intent.getIntExtra(AlarmNotifications.EXTRA_NOTIFICATION_ID, -1);
                if (id != -1) {
                    NotificationManagerCompat.from(context).cancel(id);
                }
                return;
            }

            long alarmId = instance.mAlarmId == null ? Alarm.INVALID_ID : instance.mAlarmId;
            final Intent viewAlarmIntent = Alarm.createIntent(context, MainActivity.class, alarmId)
                    .putExtra(AlarmConstants.SCROLL_TO_ALARM_INTENT_EXTRA, alarmId)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);

            // Open DeskClock which is now positioned on the alarms tab.
            context.startActivity(viewAlarmIntent);

            deleteInstanceAndUpdateParent(context, instance);
        }
    }

    /**
     * Creates an intent that can be used to set an AlarmManager alarm to set the next alarm
     * indicators.
     */
    public static Intent createIndicatorIntent(Context context) {
        return new Intent(context, AlarmStateManager.class).setAction(INDICATOR_ACTION);
    }

    /**
     * Attempts to set a power-off alarm on supported devices.
     * <p>
     * On certain models (e.g., ZTE Libero 5G II), this action is blocked by the system.
     * This method performs a compatibility check before sending the broadcast.</p>
     */

    private static void setPowerOffAlarm(Context context, AlarmInstance instance) {
        if (DeviceUtils.isPowerOffAlarmUnSupported()) {
            return;
        }

        try {
            Log.i("AlarmService", "Set next power off alarm : instance id " + instance.mId);
            Intent intent = new Intent(ACTION_SET_POWEROFF_ALARM);
            intent.addFlags(Intent.FLAG_RECEIVER_FOREGROUND);
            intent.setPackage(POWER_OFF_ALARM_PACKAGE);
            intent.putExtra(TIME, instance.getAlarmTime().getTimeInMillis());
            context.sendBroadcast(intent);
        } catch (SecurityException e) {
            Log.e("AlarmService", "Failed to send power off alarm broadcast: " + e);
        }
    }

    /**
     * Attempts to cancel a previously set power-off alarm on supported devices.
     * <p>
     * Some manufacturers (e.g., ZTE Libero 5G II) do not support this broadcast,
     * in which case the method safely aborts and logs a warning.
     */
    private static void cancelPowerOffAlarm(Context context, AlarmInstance instance) {
        if (DeviceUtils.isPowerOffAlarmUnSupported()) {
            Log.w("AlarmService", "Power-off alarm cancel is not supported on this device.");
            return;
        }

        try {
            Intent intent = new Intent(ACTION_CANCEL_POWEROFF_ALARM);
            intent.addFlags(Intent.FLAG_RECEIVER_FOREGROUND);
            intent.putExtra(TIME, instance.getAlarmTime().getTimeInMillis());
            intent.setPackage(POWER_OFF_ALARM_PACKAGE);
            context.sendBroadcast(intent);
        } catch (SecurityException e) {
            Log.e("AlarmService", "Failed to cancel power off alarm broadcast: " + e);
        }
    }

    @SuppressLint({"WakelockTimeout", "Wakelock"})
    @Override
    public void onReceive(final Context context, final Intent intent) {
        if (INDICATOR_ACTION.equals(intent.getAction())) {
            return;
        }

        final PendingResult result = goAsync();
        final PowerManager.WakeLock wl = AlarmAlertWakeLock.createPartialWakeLock(context);
        wl.acquire();
        AsyncHandler.post(() -> {
            handleIntent(context, intent);
            result.finish();
            wl.release();
        });
    }

    /**
     * Abstracts away how state changes are scheduled. The {@link AlarmManagerStateChangeScheduler}
     * implementation schedules callbacks within the system AlarmManager. Alternate
     * implementations, such as test case mocks can subvert this behavior.
     */
    interface StateChangeScheduler {
        void scheduleInstanceStateChange(Context context, Calendar time, AlarmInstance instance, int newState);

        void cancelScheduledInstanceStateChange(Context context, AlarmInstance instance);
    }

    /**
     * Schedules state change callbacks within the AlarmManager.
     */
    private static class AlarmManagerStateChangeScheduler implements StateChangeScheduler {
        @Override
        public void scheduleInstanceStateChange(Context context, Calendar time, AlarmInstance instance, int newState) {
            final long timeInMillis = time.getTimeInMillis();
            Log.i("AlarmService", "Scheduling state change " + newState + " to instance "
                    + instance.mId + " at " + timeInMillis);
            final Intent stateChangeIntent = createStateChangeIntent(context, ALARM_MANAGER_TAG, instance, newState);
            // Treat alarm state change as high priority, use foreground broadcasts
            stateChangeIntent.addFlags(Intent.FLAG_RECEIVER_FOREGROUND);

            // We now use AlarmReceiver (BroadcastReceiver) to start the service, so we MUST use getBroadcast.
            // Using getService/getForegroundService with a BroadcastReceiver intent is invalid.
            PendingIntent pendingIntent = PendingIntent.getBroadcast(context,
                    requestCodeFor(instance, slotForState(newState)),
                    stateChangeIntent, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

            final AlarmManager am = (AlarmManager) context.getSystemService(ALARM_SERVICE);
            
            boolean isFiring = newState == AlarmInstance.FIRED_STATE;
            if (isFiring && Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                FileLog.i("AlarmStateManager", "Scheduling AlarmClock for instance " + instance.mId + " at " + timeInMillis);
                Intent showIntent = new Intent(context, com.feldman.clock.app.MainActivity.class);
                showIntent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
                PendingIntent showPendingIntent = PendingIntent.getActivity(context, instance.hashCode(), showIntent, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
                
                AlarmManager.AlarmClockInfo info = new AlarmManager.AlarmClockInfo(timeInMillis, showPendingIntent);
                am.setAlarmClock(info, pendingIntent);
                return;
            }

            // Fix: Check for exact alarm permission on Android 12+ to avoid crashes
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                if (!am.canScheduleExactAlarms()) {
                    Log.w("AlarmService", "Cannot schedule exact alarm - permission denied. Falling back to setAndAllowWhileIdle");
                    FileLog.w("AlarmStateManager", "Permission denied for exact alarm. Falling back to inexact for instance " + instance.mId);
                    am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, timeInMillis, pendingIntent);
                    return;
                }
            }
            
            try {
                // Ensure the alarm fires even if the device is dozing.
                FileLog.i("AlarmStateManager", "Scheduling ExactAndAllowWhileIdle for instance " + instance.mId + " at " + timeInMillis);
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, timeInMillis, pendingIntent);
            } catch (SecurityException e) {
                Log.e("AlarmService", "Failed to schedule exact alarm: " + e.getMessage());
                FileLog.e("AlarmStateManager", "SecurityException scheduling exact alarm", e);
                // Fallback attempt
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, timeInMillis, pendingIntent);
            }
        }

        @Override
        public void cancelScheduledInstanceStateChange(Context context, AlarmInstance instance) {
            FileLog.i("AlarmStateManager", "Canceling all timers for instance " + instance.mId);
            final AlarmManager am = (AlarmManager) context.getSystemService(ALARM_SERVICE);

            // Every slot has to be cancelled individually now that they are distinct
            // PendingIntents. Missing one would strand a live alarm in AlarmManager with
            // nothing in the app referencing it -- it would still fire after being dismissed.
            for (String slot : ALL_SLOTS) {
                final Intent slotIntent =
                        AlarmInstance.createIntent(context, AlarmReceiver.class, instance.mId);
                slotIntent.setAction(CHANGE_STATE_ACTION);
                slotIntent.addCategory(ALARM_MANAGER_TAG);
                slotIntent.setIdentifier(slot);
                cancel(am, PendingIntent.getBroadcast(context, requestCodeFor(instance, slot),
                        slotIntent, PendingIntent.FLAG_NO_CREATE | PendingIntent.FLAG_IMMUTABLE));
            }

            // Registrations written by earlier versions used a single identifier-less
            // PendingIntent keyed on instance.hashCode(). Cancel that shape too, otherwise
            // upgrading leaves those alarms permanently stranded and they keep firing.
            cancel(am, PendingIntent.getBroadcast(context, instance.hashCode(),
                    createStateChangeIntent(context, ALARM_MANAGER_TAG, instance, null),
                    PendingIntent.FLAG_NO_CREATE | PendingIntent.FLAG_IMMUTABLE));
        }

        private void cancel(AlarmManager am, PendingIntent pendingIntent) {
            if (pendingIntent != null) {
                am.cancel(pendingIntent);
                pendingIntent.cancel();
            }
        }
    }
}

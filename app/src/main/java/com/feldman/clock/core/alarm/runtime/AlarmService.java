/*
 * Copyright (C) 2013 The Android Open Source Project
 * modified
 * SPDX-License-Identifier: Apache-2.0 AND GPL-3.0-only
 */

package com.feldman.clock.alarm;

import com.feldman.clock.app.ClockApplication;

import static com.feldman.clock.app.ClockApplication.getDefaultSharedPreferences;

import android.annotation.SuppressLint;
import android.app.Notification;
import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.hardware.camera2.CameraAccessException;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraManager;
import android.os.Binder;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.util.Log;

import com.feldman.clock.alarm.AlarmAlertWakeLock;
import com.feldman.clock.R;
import com.feldman.clock.settings.SettingsDAO;
import com.feldman.clock.core.analytics.Events;
import com.feldman.clock.core.storage.provider.AlarmInstance;
import com.feldman.clock.core.util.AlarmUtils;
import com.feldman.clock.core.util.FileLog;
import com.feldman.clock.core.util.NotificationUtils;
import androidx.core.app.NotificationCompat;

import java.util.Arrays;
import java.util.Objects;

/**
 * This service is in charge of starting/stopping the alarm. It will bring up and manage the
 * <p>
 * Registers a broadcast receiver to listen for snooze/dismiss intents, whether or not the ringing
 * screen is showing. That screen closes on {@link #ALARM_DONE_ACTION}.
 */
public class AlarmService extends Service {


    /**
     * AlarmActivity and AlarmService (when unbound) listen for this broadcast intent
     * so that other applications can snooze the alarm (after ALARM_ALERT_ACTION and before
     * ALARM_DONE_ACTION).
     */
    public static final String ALARM_SNOOZE_ACTION = "com.feldman.clock.ALARM_SNOOZE";

    /**
     * AlarmActivity and AlarmService listen for this broadcast intent so that other
     * applications can dismiss the alarm (after ALARM_ALERT_ACTION and before ALARM_DONE_ACTION).
     */
    public static final String ALARM_DISMISS_ACTION = "com.feldman.clock.ALARM_DISMISS";

    /**
     * A public action sent by AlarmService when the alarm has started.
     */
    public static final String ALARM_ALERT_ACTION = "com.feldman.clock.ALARM_ALERT";

    /**
     * A public action sent by AlarmService when the alarm has stopped for any reason.
     */
    public static final String ALARM_DONE_ACTION = "com.feldman.clock.ALARM_DONE";

    /**
     * Id of the alarm instance that {@link #ALARM_DONE_ACTION} is about.
     */
    public static final String EXTRA_INSTANCE_ID = "com.feldman.clock.extra.INSTANCE_ID";

    /**
     * Private action used to stop an alarm with this service.
     */
    public static final String STOP_ALARM_ACTION = "STOP_ALARM";

    /**
     * Private action used to stop an alarm with a double vibrations when the alarm is snoozed with this service.
     */
    public static final String STOP_ALARM_WITH_DOUBLE_VIBRATION_ACTION = "STOP_ALARM_WITH_DOUBLE_VIBRATION";

    /**
     * Private action used to stop an alarm with a single vibration when the alarm is dismissed with this service.
     */
    public static final String STOP_ALARM_WITH_SINGLE_VIBRATION_ACTION = "STOP_ALARM_WITH_SINGLE_VIBRATION";

    /**
     * Constant for No action
     */
    private static final int ALARM_NO_ACTION = 0;

    /**
     * Constant for Snooze
     */
    private static final int ALARM_SNOOZE = 1;

    /**
     * Constant for Dismiss
     */
    private static final int ALARM_DISMISS = 2;

    /**
     * Binder given to AlarmActivity.
     */
    private final IBinder mBinder = new Binder();
    
    /**
     * Whether the receiver is currently registered
     */
    private boolean mIsRegistered = false;

    private SharedPreferences mPrefs;
    private Vibrator mVibrator;
    private CameraManager mCameraManager;
    private String mCameraId;
    private boolean mFlashState = false;
    private Handler mHandler;
    private Runnable mFlashRunnable;

    private AlarmInstance mCurrentAlarm = null;
    // Whether we already hold foreground state, and therefore already have a notification
    // posted under ALARM_FIRING_NOTIFICATION_ID that must not be overwritten.
    private boolean mInForeground = false;

    private final BroadcastReceiver mActionsReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            final String action = intent.getAction();
            Log.i("AlarmService received intent %s", action);
            if (mCurrentAlarm == null || mCurrentAlarm.mAlarmState != AlarmInstance.FIRED_STATE) {
                Log.i("AlarmService", "No valid firing alarm");
                return;
            }

            if (action != null) {
                switch (action) {
                    case ALARM_SNOOZE_ACTION -> {
                        // Set the alarm state to snoozed.
                        AlarmStateManager.setSnoozeState(context, mCurrentAlarm, true);
                        Events.sendAlarmEvent(R.string.action_snooze, R.string.label_intent);
                    }
                    case ALARM_DISMISS_ACTION -> {
                        // Set the alarm state to dismissed.
                        AlarmStateManager.deleteInstanceAndUpdateParent(context, mCurrentAlarm);
                        Events.sendAlarmEvent(R.string.action_dismiss, R.string.label_intent);
                    }
                }
            }
        }
    };

    private SensorManager mSensorManager;
    private int mFlipAction;
    private final ResettableSensorEventListener mFlipListener = new ResettableSensorEventListener() {
                // Accelerometers are not quite accurate.
                private static final float GRAVITY_UPPER_THRESHOLD = 1.3f * SensorManager.STANDARD_GRAVITY;
                private static final float GRAVITY_LOWER_THRESHOLD = 0.7f * SensorManager.STANDARD_GRAVITY;
                private static final int SENSOR_SAMPLES = 3;
                private final boolean[] mSamples = new boolean[SENSOR_SAMPLES];
                private boolean mStopped;
                private boolean mWasFaceUp;
                private int mSampleIndex;

                @Override
                public void onAccuracyChanged(Sensor sensor, int acc) {
                }

                @Override
                public void reset() {
                    mWasFaceUp = false;
                    mStopped = false;
                    Arrays.fill(mSamples, false);
                }

                private boolean filterSamples() {
                    boolean allPass = true;
                    for (boolean sample : mSamples) {
                        allPass = allPass && sample;
                    }
                    return allPass;
                }

                @Override
                public void onSensorChanged(SensorEvent event) {
                    // Add a sample overwriting the oldest one. Several samples are used to avoid
                    // the erroneous values the sensor sometimes returns.
                    float z = event.values[2];

                    if (mStopped) {
                        return;
                    }

                    if (!mWasFaceUp) {
                        // Check if its face up enough.
                        mSamples[mSampleIndex] = (z > GRAVITY_LOWER_THRESHOLD) &&
                                (z < GRAVITY_UPPER_THRESHOLD);

                        // Face up
                        if (filterSamples()) {
                            mWasFaceUp = true;
                            Arrays.fill(mSamples, false);
                        }
                    } else {
                        // Check if its face down enough.
                        mSamples[mSampleIndex] = (z < -GRAVITY_LOWER_THRESHOLD) &&
                                (z > -GRAVITY_UPPER_THRESHOLD);

                        // Face down
                        if (filterSamples()) {
                            mStopped = true;
                            handleAction(mFlipAction);
                        }
                    }

                    mSampleIndex = ((mSampleIndex + 1) % SENSOR_SAMPLES);
                }
            };

    private int mShakeAction;
    private final SensorEventListener mShakeListener = new SensorEventListener() {
        private static final int BUFFER = 5;
        private final float[] gravity = new float[3];
        private float average = 0;
        private int fill = 0;

        @Override
        public void onAccuracyChanged(Sensor sensor, int acc) {
        }

        public void onSensorChanged(SensorEvent event) {
            final float alpha = 0.8F;

            for (int i = 0; i < 3; i++) {
                gravity[i] = alpha * gravity[i] + (1 - alpha) * event.values[i];
            }

            float x = event.values[0] - gravity[0];
            float y = event.values[1] - gravity[1];
            float z = event.values[2] - gravity[2];

            float sensitivity = SettingsDAO.getShakeIntensity(mPrefs);

            if (fill <= BUFFER) {
                average += Math.abs(x) + Math.abs(y) + Math.abs(z);
                fill++;
            } else {
                if (average / BUFFER >= sensitivity) {
                    handleAction(mShakeAction);
                }
                average = 0;
                fill = 0;
            }
        }
    };

    @Override
    public IBinder onBind(Intent intent) {
        return mBinder;
    }

    @SuppressLint("UnspecifiedRegisterReceiverFlag")
    @Override
    public void onCreate() {
        super.onCreate();

        mPrefs = getDefaultSharedPreferences(this);
        // Register the broadcast receiver
        final IntentFilter filter = new IntentFilter(ALARM_SNOOZE_ACTION);
        filter.addAction(ALARM_DISMISS_ACTION);
        registerReceiver(mActionsReceiver, filter, Context.RECEIVER_EXPORTED);

        mIsRegistered = true;

        // Setup for flip and shake actions
        mSensorManager = (SensorManager) getSystemService(Context.SENSOR_SERVICE);
        mFlipAction = SettingsDAO.getFlipAction(mPrefs);
        mShakeAction = SettingsDAO.getShakeAction(mPrefs);

        mVibrator = getSystemService(Vibrator.class);
        mCameraManager = (CameraManager) getSystemService(Context.CAMERA_SERVICE);

        getBackCameraId();

        mHandler = new Handler(Looper.getMainLooper());
        mFlashRunnable = new Runnable() {
            @Override
            public void run() {
                // Toggle flash state
                mFlashState = !mFlashState;
                toggleFlash(mFlashState);

                // Repeat action after 500ms
                mHandler.postDelayed(this, 500);
            }
        };
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent == null) {
            com.feldman.clock.core.util.FileLog.e("AlarmService", "onStartCommand received null intent");
            return Service.START_NOT_STICKY;
        }

        Log.v("AlarmService", "onStartCommand() with " + intent);
        FileLog.i("AlarmService", "onStartCommand: " + intent);

        // AlarmReceiver always starts us with startForegroundService(), which contractually
        // requires startForeground() within a few seconds on pain of
        // ForegroundServiceDidNotStartInTimeException killing the process. Only the firing path
        // used to call it, so every ordinary state transition -- including the one that arms the
        // next alarm -- ran on a timer it could be killed for. Claim foreground state up front;
        // the firing path replaces this placeholder with the real alarm notification.
        startForegroundPlaceholder();


        final long instanceId = AlarmInstance.getId(intent.getData());
        try {
            switch (Objects.requireNonNull(intent.getAction())) {
                case AlarmStateManager.CHANGE_STATE_ACTION -> {
                    Log.i("AlarmService", "onStartCommand received CHANGE_STATE_ACTION: " + intent);
                    AlarmStateManager.handleIntent(this, intent);

                    // If state is changed to firing, actually fire the alarm!
                    final int alarmState = intent.getIntExtra(AlarmStateManager.ALARM_STATE_EXTRA, -1);
                    if (alarmState == AlarmInstance.FIRED_STATE) {
                        final ContentResolver cr = this.getContentResolver();
                        final AlarmInstance instance = AlarmInstance.getInstance(cr, instanceId);
                        if (instance == null) {
                            Log.e("AlarmService", "No instance found to start alarm: " + instanceId);
                            com.feldman.clock.core.util.FileLog.e("AlarmService", "No instance found to start alarm: " + instanceId);
                            if (mCurrentAlarm != null) {
                                // Only release lock if we are not firing alarm
                                AlarmAlertWakeLock.releaseCpuLock();
                            }
                            stopSelf();
                            break;
                        }

                        if (mCurrentAlarm != null && mCurrentAlarm.mId == instanceId) {
                            Log.e("AlarmService", "Alarm already started for instance: %d");
                            break;
                        }
                        startAlarm(instance);
                    }
                }
                case STOP_ALARM_ACTION -> {
                    if (mCurrentAlarm != null && mCurrentAlarm.mId != instanceId) {
                        Log.e("AlarmService", "Can't stop alarm for instance: %d because current alarm is: %d");
                        break;
                    }
                    stopCurrentAlarm();
                    stopSelf();
                }
                case STOP_ALARM_WITH_DOUBLE_VIBRATION_ACTION -> {
                    if (mCurrentAlarm != null && mCurrentAlarm.mId != instanceId) {
                        Log.e("AlarmService", "Can't perform double vibration and stop alarm for instance: %d ");
                        break;
                    }
                    performDoubleVibration();
                    stopSelf();
                }
                case STOP_ALARM_WITH_SINGLE_VIBRATION_ACTION -> {
                    if (mCurrentAlarm != null && mCurrentAlarm.mId != instanceId) {
                        Log.e("AlarmService", "Can't perform single vibration and stop alarm for instance: %d " +
                                        "because current alarm is: %d");
                        break;
                    }
                    performSingleVibration();
                    stopSelf();
                }
            }
        } catch (Exception e) {
            Log.e("AlarmService", "Error in onStartCommand", e);
            com.feldman.clock.core.util.FileLog.e("AlarmService", "Error in onStartCommand", e);
            stopSelf();
        }

        if (mCurrentAlarm == null) {
            stopSelf();
        }

        // If the system kills us mid-ring, come back and re-deliver the intent rather than
        // leaving the alarm silently stopped.
        return Service.START_REDELIVER_INTENT;
    }

    /**
     * Enters the foreground immediately so the startForegroundService() contract is satisfied on
     * every code path, not just the firing one.
     */
    private void startForegroundPlaceholder() {
        // Only ever needed to enter foreground state; once we are there the notification under
        // this id belongs to whatever posted it. Re-posting would replace a ringing alarm's
        // notification -- which carries the only Snooze and Dismiss buttons the user has -- with
        // this actionless one, leaving an alarm that cannot be stopped. That happens easily: any
        // second state-change broadcast arriving while an alarm rings re-enters onStartCommand.
        if (mInForeground) {
            return;
        }
        try {
            // A low-importance, silent channel: most transitions are bookkeeping that finishes in
            // milliseconds, and should not flash a heads-up alarm notification at the user.
            NotificationUtils.createChannel(this, NotificationUtils.ALARM_UPCOMING_NOTIFICATION_CHANNEL_ID);
            final Notification placeholder =
                    new NotificationCompat.Builder(this, NotificationUtils.ALARM_UPCOMING_NOTIFICATION_CHANNEL_ID)
                            .setSilent(true)
                            .setSmallIcon(R.drawable.ic_tab_alarm_static)
                            .setContentTitle(getString(R.string.menu_alarm))
                            .setPriority(NotificationCompat.PRIORITY_LOW)
                            .setCategory(NotificationCompat.CATEGORY_ALARM)
                            .setOngoing(true)
                            .build();
            startForeground(AlarmNotifications.ALARM_FIRING_NOTIFICATION_ID, placeholder);
            mInForeground = true;
        } catch (Exception e) {
            // Never let bookkeeping stop an alarm from ringing.
            FileLog.e("AlarmService", "Failed to enter foreground", e);
        }
    }

    @Override
    public void onDestroy() {
        Log.v("AlarmService", "AlarmService.onDestroy() called");
        mInForeground = false;
        super.onDestroy();
        if (mCurrentAlarm != null) {
            stopCurrentAlarm();
        }

        mHandler.removeCallbacks(mFlashRunnable);
        if (AlarmUtils.hasBackFlash(this)) {
            toggleFlash(false);
        }

        if (mIsRegistered) {
            unregisterReceiver(mActionsReceiver);
            mIsRegistered = false;
        }
    }

    private void startAlarm(AlarmInstance instance) {
        Log.v("AlarmService", "AlarmService.start with instance: " + instance.mId);
        if (mCurrentAlarm != null) {
            AlarmStateManager.setMissedState(this, mCurrentAlarm);
            stopCurrentAlarm();
        }

        AlarmAlertWakeLock.acquireScreenCpuWakeLock(this);

        mCurrentAlarm = instance;
        try {
            AlarmNotifications.showAlarmNotification(this, mCurrentAlarm);
        } catch (Exception e) {
             Log.e("AlarmService", "Failed to show alarm notification", e);
             com.feldman.clock.core.util.FileLog.e("AlarmService", "Failed to show alarm notification", e);
             // Keep going, maybe Activity will show up
        }

        try {
            AlarmRinger.start(this, mPrefs, mCurrentAlarm);
        } catch (Exception e) {
             Log.e("AlarmService", "Failed to start ringer", e);
             com.feldman.clock.core.util.FileLog.e("AlarmService", "Failed to start ringer", e);
        }

        boolean globalFlash = SettingsDAO.shouldTurnOnBackFlashForTriggeredAlarm(mPrefs);
        // The global setting is the master switch: it enables the feature and seeds newly created
        // alarms. When it is on, each alarm's own "Flashlight" toggle decides whether it pulses.
        if (globalFlash && mCurrentAlarm.mFlash) {
            mHandler.post(mFlashRunnable);
        }
        sendBroadcast(new Intent(ALARM_ALERT_ACTION));
        
        // Refresh settings before attaching listeners to ensure we use the latest user preferences
        mFlipAction = SettingsDAO.getFlipAction(mPrefs);
        mShakeAction = SettingsDAO.getShakeAction(mPrefs);
        Log.i("AlarmService", "Refreshed sensor actions: flip=" + mFlipAction + ", shake=" + mShakeAction);
        
        attachListeners();
    }

    private void stopCurrentAlarm() {
        if (mCurrentAlarm == null) {
            Log.v("AlarmService", "There is no current alarm to stop");
            return;
        }

        final long instanceId = mCurrentAlarm.mId;
        Log.v("AlarmService.stop with instance: %s", String.valueOf(instanceId));

        AlarmRinger.stop(this, mPrefs);

        AlarmRinger.deactivateRingtonePlayback(mPrefs);

        sendBroadcast(new Intent(ALARM_DONE_ACTION).putExtra(EXTRA_INSTANCE_ID, instanceId));

        stopForeground(Service.STOP_FOREGROUND_REMOVE);
        // The ringing screen can keep this service alive, so the next start must enter the
        // foreground again.
        mInForeground = false;

        mCurrentAlarm = null;
        detachListeners();
        AlarmAlertWakeLock.releaseCpuLock();
    }

    private void performSingleVibration() {
        if (mCurrentAlarm == null) {
            Log.v("AlarmService", "There is no current alarm to stop so it's impossible to perform a single vibration");
            return;
        }

        final long instanceId = mCurrentAlarm.mId;
        Log.v("AlarmService.stop with single vibration with instance: %s", String.valueOf(instanceId));

        AlarmRinger.stop(this, mPrefs);

        AlarmRinger.deactivateRingtonePlayback(mPrefs);

        mVibrator.vibrate(VibrationEffect.createWaveform(new long[]{700, 500}, VibrationEffect.DEFAULT_AMPLITUDE));


        sendBroadcast(new Intent(ALARM_DONE_ACTION).putExtra(EXTRA_INSTANCE_ID, instanceId));

        stopForeground(Service.STOP_FOREGROUND_REMOVE);
        // The ringing screen can keep this service alive, so the next start must enter the
        // foreground again.
        mInForeground = false;


        mCurrentAlarm = null;
        detachListeners();
        AlarmAlertWakeLock.releaseCpuLock();
    }

    private void performDoubleVibration() {
        if (mCurrentAlarm == null) {
            Log.v("AlarmService", "There is no current alarm to stop so it's impossible to perform a double vibration");
            return;
        }

        final long instanceId = mCurrentAlarm.mId;
        Log.v("AlarmService.stop with double vibration with instance: %s", String.valueOf(instanceId));

        AlarmRinger.stop(this, mPrefs);

        AlarmRinger.deactivateRingtonePlayback(mPrefs);

        mVibrator.vibrate(VibrationEffect.createWaveform(new long[]{700, 200, 100, 500}, VibrationEffect.DEFAULT_AMPLITUDE));


        sendBroadcast(new Intent(ALARM_DONE_ACTION).putExtra(EXTRA_INSTANCE_ID, instanceId));

        stopForeground(Service.STOP_FOREGROUND_REMOVE);
        // The ringing screen can keep this service alive, so the next start must enter the
        // foreground again.
        mInForeground = false;


        mCurrentAlarm = null;
        detachListeners();
        AlarmAlertWakeLock.releaseCpuLock();
    }

    private void getBackCameraId() {
        try {
            for (String id : mCameraManager.getCameraIdList()) {
                CameraCharacteristics characteristics = mCameraManager.getCameraCharacteristics(id);
                Integer lensFacing = characteristics.get(CameraCharacteristics.LENS_FACING);
                // Check if it is the rear camera
                if (lensFacing != null && lensFacing == CameraCharacteristics.LENS_FACING_BACK) {
                    mCameraId = id;
                    break;
                }
            }

            if (mCameraId == null) {
                Log.e("AlarmService", "mCameraId is null");
            }
        } catch (CameraAccessException | RuntimeException e) {
            Log.e("AlarmService", "AlarmService.onCreate - Failed to access the flash unit", e);
        }
    }

    private void toggleFlash(boolean state) {
        try {
            if (AlarmUtils.hasBackFlash(this) && mCameraId != null) {
                mCameraManager.setTorchMode(mCameraId, state);
            }
        } catch (CameraAccessException | RuntimeException e) {
            // The flash is an extra: whatever goes wrong with it, the alarm must keep ringing.
            Log.e("AlarmService", "AlarmService.toggleFlash - Failed to access the flash unit", e);
        }
    }

    /**
     * Utility method to help stop an alarm properly. Nothing will happen, if alarm is not firing
     * or using a different instance.
     *
     * @param context  application context
     * @param instance you are trying to stop
     */
    /**
     * Delivers a stop request. A ringing alarm keeps this service in the foreground, which also
     * lets the app start services; when the system refuses the start because the app is in the
     * background, no alarm is ringing and there is nothing to stop. Throwing there used to abort
     * whatever state transition asked for the stop, including the one that schedules the next
     * repeat of the alarm.
     */
    private static void startStopIntent(Context context, Intent intent) {
        try {
            context.startService(intent);
        } catch (IllegalStateException e) {
            FileLog.i("AlarmService", "No running alarm to stop (" + intent.getAction() + ")");
        }
    }

    public static void stopAlarm(Context context, AlarmInstance instance) {
        final Intent intent = AlarmInstance.createIntent(context, AlarmService.class, instance.mId)
                .setAction(STOP_ALARM_ACTION);

        // We don't need a wake lock here, since we are trying to kill an alarm
        startStopIntent(context, intent);
    }

    /**
     * Utility method to help stop an alarm properly and perform a double vibration when the alarm is snoozed.
     * Nothing will happen, if alarm is not firing or using a different instance.
     *
     * @param context  application context
     * @param instance you are trying to stop
     */
    public static void stopAlarmWithDoubleVibration(Context context, AlarmInstance instance) {
        final Intent intent = AlarmInstance.createIntent(context, AlarmService.class, instance.mId);
        intent.setAction(STOP_ALARM_WITH_DOUBLE_VIBRATION_ACTION);

        // We don't need a wake lock here, since we are trying to kill an alarm
        startStopIntent(context, intent);
    }

    /**
     * Utility method to help stop an alarm properly and perform a single vibration when the alarm is dismissed.
     * Nothing will happen, if alarm is not firing or using a different instance.
     *
     * @param context  application context
     * @param instance you are trying to stop
     */
    public static void stopAlarmWithSingleVibration(Context context, AlarmInstance instance) {
        final Intent intent = AlarmInstance.createIntent(context, AlarmService.class, instance.mId);
        intent.setAction(STOP_ALARM_WITH_SINGLE_VIBRATION_ACTION);

        // We don't need a wake lock here, since we are trying to kill an alarm
        startStopIntent(context, intent);
    }

    private void attachListeners() {
        Log.i("AlarmService", "Attaching sensor listeners. Flip: " + mFlipAction + ", Shake: " + mShakeAction);
        if (mFlipAction != ALARM_NO_ACTION) {
            mFlipListener.reset();
            mSensorManager.registerListener(mFlipListener,
                    mSensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER),
                    SensorManager.SENSOR_DELAY_NORMAL, 300 * 1000); // Batch every 300 milliseconds
            Log.i("AlarmService", "Flip listener registered");
        }

        if (mShakeAction != ALARM_NO_ACTION) {
            mSensorManager.registerListener(mShakeListener,
                    mSensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER),
                    SensorManager.SENSOR_DELAY_GAME, 50 * 1000); // Batch every 50 milliseconds
            Log.i("AlarmService", "Shake listener registered");
        }
    }

    private void detachListeners() {
        if (mFlipAction != ALARM_NO_ACTION) {
            mSensorManager.unregisterListener(mFlipListener);
        }
        if (mShakeAction != ALARM_NO_ACTION) {
            mSensorManager.unregisterListener(mShakeListener);
        }
    }

    private void handleAction(int action) {
        if (mCurrentAlarm == null) {
            return;
        }
        if (action == ALARM_SNOOZE) { // Setup Snooze Action
            Log.i("AlarmService", "Handling action: SNOOZE (" + action + ")");
            // The intent targets AlarmReceiver, so it has to be broadcast.
            detachListeners();
            sendBroadcast(AlarmStateManager.createStateChangeIntent(this,
                    AlarmStateManager.ALARM_SNOOZE_TAG, mCurrentAlarm, AlarmInstance.SNOOZE_STATE));
        } else if (action == ALARM_DISMISS) { // Setup Dismiss Action
            Log.i("AlarmService", "Handling action: DISMISS (" + action + ")");
            // The intent targets AlarmReceiver, so it has to be broadcast.
            detachListeners();
            sendBroadcast(AlarmStateManager.createStateChangeIntent(this,
                    AlarmStateManager.ALARM_DISMISS_TAG, mCurrentAlarm, AlarmInstance.DISMISSED_STATE));
        } else {
            Log.i("AlarmService", "Handling unknown action: " + action);
        }
    }

    private interface ResettableSensorEventListener extends SensorEventListener {
        void reset();
    }
}

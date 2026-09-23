package com.feldman.clock.alarm

import android.app.Application
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.lifecycle.ViewModelStore
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.feldman.clock.core.data.Weekdays
import com.feldman.clock.core.storage.provider.Alarm
import com.feldman.clock.core.storage.provider.AlarmInstance
import com.feldman.clock.core.storage.provider.ClockContract.InstancesColumns.*
import com.feldman.clock.core.util.RingtoneUtils
import com.feldman.clock.ui.alarm.AlarmViewModel
import com.feldman.clock.ui.alarm.model.AlarmUi
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.util.Calendar
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

@RunWith(AndroidJUnit4::class)
class AlarmDismissTest {
    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val alarmIds = mutableListOf<Long>()
    private val viewModels = ViewModelStore()

    @After
    fun cleanup() {
        instrumentation.runOnMainSync { viewModels.clear() }
        app.stopService(Intent(app, AlarmService::class.java))
        alarmIds.forEach {
            AlarmStateManager.deleteAllInstances(app, it)
            Alarm.deleteAlarm(app.contentResolver, it)
        }
    }

    private fun occurrence(minutesFromNow: Int): Pair<Alarm, AlarmInstance> {
        val time = Calendar.getInstance().apply { add(Calendar.MINUTE, minutesFromNow) }
        lateinit var alarm: Alarm
        instrumentation.runOnMainSync { alarm = Alarm() }
        alarm.apply {
            enabled = true
            hour = time.get(Calendar.HOUR_OF_DAY)
            minutes = time.get(Calendar.MINUTE)
            daysOfWeek = Weekdays.fromBits(0x7f)
            label = "Dismiss regression"
            alert = RingtoneUtils.RINGTONE_SILENT
            vibrate = false
            flash = false
        }
        Alarm.addAlarm(app.contentResolver, alarm)
        alarmIds.add(alarm.id)
        val instance = AlarmInstance(time, alarm.id).apply {
            mRingtone = RingtoneUtils.RINGTONE_SILENT
            mAutoSilenceDuration = 3600
        }
        AlarmInstance.addInstance(app.contentResolver, instance)
        return alarm to instance
    }

    private fun state(instance: AlarmInstance) =
        AlarmInstance.getInstance(app.contentResolver, instance.mId)?.mAlarmState

    private fun awaitCondition(condition: () -> Boolean) {
        val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5)
        while (!condition() && System.nanoTime() < deadline) Thread.sleep(50)
        assertTrue("Expected alarm state was not reached", condition())
    }

    @Test
    fun appDismissCancelsFireAndSchedulesNextOccurrence() {
        val (alarm, instance) = occurrence(60)
        AlarmStateManager.registerInstance(app, instance, true)
        val fire = PendingIntent.getBroadcast(app, (instance.mId * 3 + 1).toInt(),
            AlarmStateManager.createStateChangeIntent(app, "ALARM_MANAGER", instance, FIRED_STATE),
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE)
        assertNotNull(fire)
        lateinit var model: AlarmViewModel
        instrumentation.runOnMainSync {
            model = AlarmViewModel(app)
            viewModels.put("alarm", model)
            model.dismissUpcoming(AlarmUi(alarm.id, alarm.hour, alarm.minutes, alarm.label,
                true, alarm.daysOfWeek, false))
        }
        awaitCondition {
            state(instance) == PREDISMISSED_STATE &&
                AlarmInstance.getInstancesByAlarmId(app.contentResolver, alarm.id).any {
                    it.mId != instance.mId && it.alarmTime.after(instance.alarmTime)
                }
        }
        try {
            fire!!.send()
            fail("Dismiss left the original fire PendingIntent usable")
        } catch (_: PendingIntent.CanceledException) {
            // The app must cancel the system alarm, not just change the database row.
        }
    }

    @Test
    fun notificationDismissSurvivesGlobalIdChangeThroughReceiver() {
        val (_, instance) = occurrence(60)
        AlarmStateManager.registerInstance(app, instance, true)
        val dismiss = AlarmStateManager.createStateChangeIntent(app,
            AlarmStateManager.ALARM_DISMISS_TAG, instance, PREDISMISSED_STATE)
            .putExtra("intent.extra.alarm.global.id", -1)
            .putExtra(AlarmStateManager.FROM_NOTIFICATION_EXTRA, true)
        instrumentation.runOnMainSync { AlarmReceiver().onReceive(app, dismiss) }
        awaitCondition { state(instance) == PREDISMISSED_STATE }
    }

    @Test
    fun queuedFireCannotReviveCompletedOrDisabledAlarm() {
        val (alarm, instance) = occurrence(-1)
        for (completedState in listOf(PREDISMISSED_STATE, DISMISSED_STATE, MISSED_STATE)) {
            instance.mAlarmState = completedState
            AlarmInstance.updateInstance(app.contentResolver, instance)
            AlarmStateManager.handleIntent(app, AlarmStateManager.createStateChangeIntent(
                app, "ALARM_MANAGER", instance, FIRED_STATE))
            assertEquals(completedState, state(instance))
        }
        instance.mAlarmState = SILENT_STATE
        AlarmInstance.updateInstance(app.contentResolver, instance)
        alarm.enabled = false
        Alarm.updateAlarm(app.contentResolver, alarm)
        AlarmStateManager.handleIntent(app, AlarmStateManager.createStateChangeIntent(
            app, "ALARM_MANAGER", instance, FIRED_STATE))
        assertEquals(SILENT_STATE, state(instance))
    }

    @Test
    fun queuedNotificationAndTimeoutCannotUndoSnooze() {
        val (_, instance) = occurrence(10)
        instance.mAlarmState = SNOOZE_STATE
        AlarmInstance.updateInstance(app.contentResolver, instance)
        for (oldState in listOf(NOTIFICATION_STATE, MISSED_STATE, FIRED_STATE)) {
            AlarmStateManager.handleIntent(app, AlarmStateManager.createStateChangeIntent(
                app, "ALARM_MANAGER", instance, oldState))
            assertEquals(SNOOZE_STATE, state(instance))
        }
    }

    @Test
    fun serviceDoesNotRingRejectedFireButStillRingsValidFire() {
        val (_, instance) = occurrence(-1)
        instance.mAlarmState = PREDISMISSED_STATE
        AlarmInstance.updateInstance(app.contentResolver, instance)
        val ringing = CountDownLatch(1)
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) { ringing.countDown() }
        }
        app.registerReceiver(receiver, IntentFilter(AlarmService.ALARM_ALERT_ACTION),
            Context.RECEIVER_EXPORTED)
        try {
            val fire = AlarmStateManager.createStateChangeIntent(app, "ALARM_MANAGER", instance, FIRED_STATE)
            instrumentation.runOnMainSync { AlarmReceiver().onReceive(app, fire) }
            assertFalse("Dismissed alarm rang", ringing.await(1, TimeUnit.SECONDS))
            assertEquals(PREDISMISSED_STATE, state(instance))
            instance.mAlarmState = SILENT_STATE
            AlarmInstance.updateInstance(app.contentResolver, instance)
            instrumentation.runOnMainSync { AlarmReceiver().onReceive(app, fire) }
            assertTrue("Valid alarm did not ring", ringing.await(5, TimeUnit.SECONDS))
            assertEquals(FIRED_STATE, state(instance))

            // A colliding notification hop and a deleted alarm's callback must leave this
            // alarm ringing with its real notification actions intact.
            val stopped = CountDownLatch(1)
            val stopReceiver = object : BroadcastReceiver() {
                override fun onReceive(context: Context, intent: Intent) { stopped.countDown() }
            }
            app.registerReceiver(stopReceiver, IntentFilter(AlarmService.ALARM_DONE_ACTION),
                Context.RECEIVER_EXPORTED)
            try {
                val (_, other) = occurrence(60)
                val hop = AlarmStateManager.createStateChangeIntent(app, "ALARM_MANAGER",
                    other, NOTIFICATION_STATE)
                instrumentation.runOnMainSync { AlarmReceiver().onReceive(app, hop) }
                awaitCondition { state(other) == NOTIFICATION_STATE }
                AlarmInstance.deleteInstance(app.contentResolver, other.mId)
                val deletedFire = AlarmStateManager.createStateChangeIntent(app, "ALARM_MANAGER",
                    other, FIRED_STATE)
                instrumentation.runOnMainSync { AlarmReceiver().onReceive(app, deletedFire) }
                assertFalse("Unrelated callback stopped the alarm", stopped.await(1, TimeUnit.SECONDS))
                val notification = app.getSystemService(NotificationManager::class.java)
                    .activeNotifications.single { it.id == AlarmNotifications.ALARM_FIRING_NOTIFICATION_ID }
                    .notification
                assertEquals(2, notification.actions.size)
                notification.actions.last().actionIntent.send()
                assertTrue("Notification dismiss did not stop ringing", stopped.await(5, TimeUnit.SECONDS))
                awaitCondition { state(instance) == null }
            } finally {
                app.unregisterReceiver(stopReceiver)
            }
        } finally {
            app.unregisterReceiver(receiver)
        }
    }
}

package com.feldman.clock.bedtime

import android.app.AlarmManager
import android.app.AutomaticZenRule
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.service.notification.Condition
import android.service.notification.ZenDeviceEffects
import android.service.notification.ZenPolicy
import androidx.annotation.RequiresApi
import androidx.core.content.edit
import com.feldman.clock.app.ClockApplication
import java.time.ZonedDateTime

data class BedtimeConfig(
    val enabled: Boolean = false,
    val startMinute: Int = 22 * 60,
    val endMinute: Int = 7 * 60,
    val days: Int = 127,
    val dnd: Boolean = true,
    val grayscale: Boolean = true,
    val dimWallpaper: Boolean = true,
    val darkTheme: Boolean = false,
    val suppressAod: Boolean = false
) {
    fun schedule() = BedtimeSchedule(startMinute, endMinute, days)
}

/** Called on IO; Android's rule owns effects, and one exact alarm handles each schedule edge. */
object BedtimeController {
    private val bridge = Uri.parse("content://com.feldman.system.bedtime")
    private fun prefs(context: Context) = ClockApplication.getDefaultSharedPreferences(context)
    private fun manager(context: Context) = context.getSystemService(NotificationManager::class.java)
    private fun conditionId(context: Context) = Uri.parse("condition://${context.packageName}/bedtime")

    fun config(context: Context): BedtimeConfig = prefs(context).let {
        BedtimeConfig(
            it.getBoolean("bedtime_enabled", false), it.getInt("bedtime_start", 22 * 60),
            it.getInt("bedtime_end", 7 * 60), it.getInt("bedtime_days", 127),
            it.getBoolean("bedtime_dnd", true), it.getBoolean("bedtime_grayscale", true),
            it.getBoolean("bedtime_dim_wallpaper", true), it.getBoolean("bedtime_dark_theme", false),
            it.getBoolean("bedtime_suppress_aod", false)
        )
    }

    fun status(context: Context): Bundle = try {
        context.contentResolver.call(bridge, "status", null, null)
            ?: Bundle().apply { putString("error", "Install Feldman System Integration") }
    } catch (e: IllegalArgumentException) {
        Bundle().apply { putString("error", "Install Feldman System Integration") }
    } catch (e: SecurityException) {
        Bundle().apply { putString("error", "Clock and System Integration signing identities do not match") }
    }

    private fun request(context: Context, method: String, rule: String? = null) {
        val result = context.contentResolver.call(bridge, method, null,
            Bundle().apply { if (rule != null) putString("rule", rule) })
        check(result?.getBoolean("ok") == true) {
            result?.getString("error") ?: "Feldman System Integration is unavailable"
        }
    }

    private fun save(context: Context, config: BedtimeConfig) {
        prefs(context).edit(commit = true) {
            putBoolean("bedtime_enabled", config.enabled)
            putInt("bedtime_start", config.startMinute)
            putInt("bedtime_end", config.endMinute)
            putInt("bedtime_days", config.days)
            putBoolean("bedtime_dnd", config.dnd)
            putBoolean("bedtime_grayscale", config.grayscale)
            putBoolean("bedtime_dim_wallpaper", config.dimWallpaper)
            putBoolean("bedtime_dark_theme", config.darkTheme)
            putBoolean("bedtime_suppress_aod", config.suppressAod)
        }
    }

    @RequiresApi(35)
    @Synchronized
    fun update(context: Context, config: BedtimeConfig) {
        config.schedule()
        val old = config(context)
        if (!config.enabled) {
            save(context, config)
            cancelAlarm(context)
            BedtimeNotifications.cancel(context)
            // Removing Clock's rule also releases the native stock-rule exclusion if the
            // companion was disabled/uninstalled and cannot answer the disable request.
            runCatching { request(context, "disable") }
            val id = prefs(context).getString("bedtime_rule", null)
            if (id != null && manager(context).isNotificationPolicyAccessGranted) {
                manager(context).removeAutomaticZenRule(id)
            }
            prefs(context).edit { remove("bedtime_rule"); remove("bedtime_override_until"); remove("bedtime_pause_until") }
            return
        }
        check(manager(context).isNotificationPolicyAccessGranted) { "Allow Clock to manage Do Not Disturb first" }
        check(context.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()) {
            "Allow exact alarms for Clock first"
        }
        request(context, "enroll")
        var id: String? = null
        try {
            id = updateRule(context, config)
            request(context, "enable", id)
            save(context, config)
            sync(context)
        } catch (e: Exception) {
            if (!old.enabled) {
                runCatching { request(context, "disable") }
                if (id != null) manager(context).removeAutomaticZenRule(id)
                prefs(context).edit { remove("bedtime_rule") }
            }
            throw e
        }
    }

    @RequiresApi(35)
    private fun updateRule(context: Context, config: BedtimeConfig): String {
        val rule = AutomaticZenRule.Builder("Bedtime", conditionId(context))
            .setType(AutomaticZenRule.TYPE_BEDTIME)
            .setConfigurationActivity(ComponentName(context, BedtimeActivity::class.java))
            .setManualInvocationAllowed(true)
            .setEnabled(true)
            .setInterruptionFilter(if (config.dnd) NotificationManager.INTERRUPTION_FILTER_PRIORITY
                else NotificationManager.INTERRUPTION_FILTER_ALL)
            .setZenPolicy(if (config.dnd) ZenPolicy.Builder().allowAlarms(true).build() else null)
            .setDeviceEffects(ZenDeviceEffects.Builder()
                .setShouldDisplayGrayscale(config.grayscale)
                .setShouldDimWallpaper(config.dimWallpaper)
                .setShouldUseNightMode(config.darkTheme)
                .setShouldSuppressAmbientDisplay(config.suppressAod).build())
            .build()
        val id = prefs(context).getString("bedtime_rule", null)
        if (id != null && manager(context).getAutomaticZenRule(id) != null) {
            check(manager(context).updateAutomaticZenRule(id, rule)) { "Could not update Bedtime" }
            return id
        }
        return manager(context).addAutomaticZenRule(rule).also {
            prefs(context).edit(commit = true) { putString("bedtime_rule", it) }
        }
    }

    @RequiresApi(35)
    @Synchronized
    fun sync(context: Context) {
        val config = config(context)
        if (!config.enabled) {
            BedtimeNotifications.cancel(context)
            return
        }
        val id = prefs(context).getString("bedtime_rule", null) ?: run {
            BedtimeNotifications.cancel(context)
            return
        }
        val status = status(context)
        if (!status.getBoolean("ok") || !status.getBoolean("enabled") || !status.getBoolean("clock_rule")) {
            // An unavailable patch cannot silently leave an unmaintained Clock mode active.
            manager(context).removeAutomaticZenRule(id)
            prefs(context).edit { remove("bedtime_rule") }
            cancelAlarm(context)
            BedtimeNotifications.cancel(context)
            return
        }
        val now = ZonedDateTime.now()
        val overrideUntil = prefs(context).getLong("bedtime_override_until", 0)
        val nowMillis = now.toInstant().toEpochMilli()
        val requestedActive = if (nowMillis < overrideUntil) {
            prefs(context).getBoolean("bedtime_override_active", false)
        } else config.schedule().isActive(now)
        val pauseUntil = prefs(context).getLong("bedtime_pause_until", 0)
            .takeIf { requestedActive && it > nowMillis } ?: 0L
        if (pauseUntil == 0L) prefs(context).edit { remove("bedtime_pause_until") }
        val active = requestedActive && pauseUntil == 0L
        manager(context).setAutomaticZenRuleState(id, Condition(conditionId(context), "Bedtime",
            if (active) Condition.STATE_TRUE else Condition.STATE_FALSE, Condition.FLAG_RELEVANT_ALWAYS))
        val boundary = config.schedule().nextBoundary(now).toInstant().toEpochMilli()
        context.getSystemService(AlarmManager::class.java).setExactAndAllowWhileIdle(
            AlarmManager.RTC_WAKEUP, if (pauseUntil != 0L) minOf(boundary, pauseUntil) else boundary, alarm(context))
        BedtimeNotifications.update(context, active, pauseUntil)
    }

    @RequiresApi(35)
    @Synchronized
    fun setActive(context: Context, active: Boolean) {
        val config = config(context)
        check(config.enabled) { "Enable Clock Bedtime ownership first" }
        prefs(context).edit(commit = true) {
            remove("bedtime_pause_until")
            putBoolean("bedtime_override_active", active)
            putLong("bedtime_override_until", config.schedule().nextBoundary(ZonedDateTime.now()).toInstant().toEpochMilli())
        }
        sync(context)
    }

    @RequiresApi(35)
    @Synchronized
    fun pause(context: Context) {
        check(active(context)) { "Bedtime is not active" }
        prefs(context).edit(commit = true) {
            putLong("bedtime_pause_until", System.currentTimeMillis() + 30 * 60 * 1000L)
        }
        sync(context)
    }

    fun active(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < 35 || !manager(context).isNotificationPolicyAccessGranted) return false
        val id = prefs(context).getString("bedtime_rule", null) ?: return false
        return try { manager(context).getAutomaticZenRuleState(id) == Condition.STATE_TRUE }
        catch (e: SecurityException) { false }
    }

    private fun alarm(context: Context) = PendingIntent.getBroadcast(context, 0,
        Intent(context, BedtimeReceiver::class.java).setAction("com.feldman.clock.bedtime.SCHEDULE"),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

    private fun cancelAlarm(context: Context) = context.getSystemService(AlarmManager::class.java).cancel(alarm(context))
}

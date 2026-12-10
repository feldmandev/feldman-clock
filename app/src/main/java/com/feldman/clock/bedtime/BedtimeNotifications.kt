package com.feldman.clock.bedtime

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.text.format.DateFormat
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.feldman.clock.R
import java.util.Date

internal object BedtimeNotifications {
    private const val CHANNEL = "bedtime"
    private const val ID = 1003

    fun cancel(context: Context) = context.getSystemService(NotificationManager::class.java).cancel(CHANNEL, ID)

    fun update(context: Context, active: Boolean, pauseUntil: Long) {
        if (!active && pauseUntil == 0L) {
            cancel(context)
            return
        }
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(
                context, Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED) return
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel(
            CHANNEL, context.getString(R.string.bedtime_notification_channel), NotificationManager.IMPORTANCE_LOW
        ))
        val paused = pauseUntil != 0L
        val notification = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_night)
            .setContentTitle(context.getString(if (paused) R.string.bedtime_notification_paused else R.string.bedtime_notification_on))
            .setContentIntent(PendingIntent.getActivity(context, ID,
                Intent(context, BedtimeActivity::class.java), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))
            .setOngoing(true)
            .setSilent(true)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .addAction(if (paused) R.drawable.ic_play_arrow else R.drawable.ic_pause,
                context.getString(if (paused) R.string.bedtime_notification_resume else R.string.bedtime_notification_pause),
                action(context, if (paused) BedtimeReceiver.RESUME else BedtimeReceiver.PAUSE))
            .addAction(R.drawable.ic_stop, context.getString(R.string.bedtime_notification_off),
                action(context, BedtimeReceiver.OFF))
        if (paused) notification.setContentText(context.getString(R.string.bedtime_notification_resumes,
            DateFormat.getTimeFormat(context).format(Date(pauseUntil))))
        manager.notify(CHANNEL, ID, notification.build())
    }

    private fun action(context: Context, action: String) = PendingIntent.getBroadcast(context, ID,
        Intent(context, BedtimeReceiver::class.java).setAction(action),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
}

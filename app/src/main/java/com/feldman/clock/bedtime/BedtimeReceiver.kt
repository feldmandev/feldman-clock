package com.feldman.clock.bedtime

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class BedtimeReceiver : BroadcastReceiver() {
    companion object {
        const val PAUSE = "com.feldman.clock.bedtime.PAUSE"
        const val RESUME = "com.feldman.clock.bedtime.RESUME"
        const val OFF = "com.feldman.clock.bedtime.OFF"
    }
    override fun onReceive(context: Context, intent: Intent) {
        if (Build.VERSION.SDK_INT < 35 || !BedtimeController.config(context).enabled) return
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                when (intent.action) {
                    PAUSE -> BedtimeController.pause(context)
                    RESUME -> BedtimeController.setActive(context, true)
                    OFF -> BedtimeController.setActive(context, false)
                    "com.feldman.clock.bedtime.TOGGLE" -> BedtimeController.setActive(context, !BedtimeController.active(context))
                    else -> BedtimeController.sync(context)
                }
            } catch (e: Exception) { Log.e("ClockBedtime", "Could not update Bedtime", e) }
            finally { pending.finish() }
        }
    }
}

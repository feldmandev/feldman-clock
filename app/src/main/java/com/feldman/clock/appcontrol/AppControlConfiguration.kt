package com.feldman.clock.appcontrol

import android.content.Context
import androidx.appfunctions.service.AppFunctionConfiguration
import com.feldman.clock.appcontrol.alarms.AlarmRepository
import com.feldman.clock.appcontrol.settings.deviceSettingsCatalog

/**
 * Registers every App Control function class with its real dependencies. The AppFunctions runtime
 * cannot construct classes that take constructor arguments on its own; without these factories
 * each call fails with "Unable to instantiate class" (code 3000).
 */
fun appControlConfiguration(context: Context): AppFunctionConfiguration {
    val app = context.applicationContext
    return AppFunctionConfiguration.Builder()
        .addEnclosingClassFactory(AlarmFunctions::class.java) { AlarmFunctions(AlarmRepository(app)) }
        .addEnclosingClassFactory(TimerFunctions::class.java) { TimerFunctions(app) }
        .addEnclosingClassFactory(WorldClockFunctions::class.java) { WorldClockFunctions(app) }
        .addEnclosingClassFactory(SettingsFunctions::class.java) { SettingsFunctions { deviceSettingsCatalog(app) } }
        .addEnclosingClassFactory(WidgetFunctions::class.java) { WidgetFunctions(app) }
        .build()
}

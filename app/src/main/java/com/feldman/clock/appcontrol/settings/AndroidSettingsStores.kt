package com.feldman.clock.appcontrol.settings

import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import androidx.core.content.edit
import com.feldman.clock.app.ClockApplication
import com.feldman.clock.bedtime.BedtimeConfig
import com.feldman.clock.bedtime.BedtimeController
import com.feldman.clock.settings.SettingsDAO
import com.feldman.motion.MotionLevel
import com.feldman.motion.MotionThemeRepository
import com.feldman.motion.MotionThemeDefaults
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

/**
 * [PreferenceStore] over the app's default (device-protected) SharedPreferences, the same instance
 * the settings pages observe, so their switches and dropdowns move as soon as a value is written.
 */
class SharedPreferencesStore(private val prefs: SharedPreferences) : PreferenceStore {

    override fun getBoolean(key: String, default: Boolean): Boolean = try {
        prefs.getBoolean(key, default)
    } catch (_: ClassCastException) {
        default
    }

    override fun putBoolean(key: String, value: Boolean) = prefs.edit { putBoolean(key, value) }

    override fun getInt(key: String, default: Int): Int = try {
        prefs.getInt(key, default)
    } catch (_: ClassCastException) {
        prefs.getString(key, null)?.toIntOrNull() ?: default
    }

    override fun putInt(key: String, value: Int) = prefs.edit { putInt(key, value) }

    override fun getString(key: String, default: String): String = try {
        prefs.getString(key, default) ?: default
    } catch (_: ClassCastException) {
        prefs.getInt(key, default.toIntOrNull() ?: 0).toString()
    }

    override fun putString(key: String, value: String) = prefs.edit { putString(key, value) }
}

/** [ThemeStore] over Motion's theme DataStore, which the app theme and Appearance page collect. */
class MotionThemeStore(context: Context) : ThemeStore {

    private val repository = MotionThemeRepository(context.applicationContext)

    override val colorCount: Int get() = MotionThemeDefaults.SeedColors.size

    override suspend fun themeMode(): Int = repository.themeMode.first()
    override suspend fun setThemeMode(mode: Int) = repository.setThemeMode(mode)
    override suspend fun themeColor(): Int = repository.themeColor.first()
    override suspend fun setThemeColor(index: Int) = repository.setThemeColor(index)
    override suspend fun dynamicColor(): Boolean = repository.dynamicColor.first()
    override suspend fun setDynamicColor(enabled: Boolean) = repository.setDynamicColor(enabled)
    override suspend fun motionLevel(): Int = repository.motionLevel.first().id
    override suspend fun setMotionLevel(id: Int) =
        repository.setMotionLevel(MotionLevel.entries.first { it.id == id })
    override suspend fun expressiveDesign(): Boolean = repository.expressiveDesign.first()
    override suspend fun setExpressiveDesign(enabled: Boolean) = repository.setExpressiveDesign(enabled)
}

/** [BedtimeStore] over [BedtimeController], the same calls the Bedtime page's view model makes. */
class DeviceBedtimeStore(context: Context) : BedtimeStore {

    private val context = context.applicationContext

    override suspend fun config(): BedtimeConfig = BedtimeController.config(context)

    override suspend fun update(config: BedtimeConfig) = withContext(Dispatchers.IO) {
        check(Build.VERSION.SDK_INT >= 35) { "Bedtime requires Android 15 or later" }
        BedtimeController.update(context, config)
    }
}

/** The catalog wired to this device's real preference stores. */
fun deviceSettingsCatalog(context: Context): SettingsCatalog {
    val prefs = ClockApplication.getDefaultSharedPreferences(context)
    // Run the one-time hour/minute colour swap and the DIGITAL style migration first, so the raw
    // values the catalog reads are the ones the standby screen shows.
    SettingsDAO.getStandbyHourColorPicker(prefs)
    SettingsDAO.getStandbyClockStyle(prefs)
    return SettingsCatalog(SharedPreferencesStore(prefs), MotionThemeStore(context), DeviceBedtimeStore(context))
}

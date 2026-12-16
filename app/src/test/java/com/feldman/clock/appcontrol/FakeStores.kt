package com.feldman.clock.appcontrol

import com.feldman.clock.appcontrol.settings.BedtimeStore
import com.feldman.clock.appcontrol.settings.PreferenceStore
import com.feldman.clock.appcontrol.settings.ThemeStore
import com.feldman.clock.bedtime.BedtimeConfig

/** In-memory preferences that keep each value's stored type, like SharedPreferences. */
class FakePreferenceStore : PreferenceStore {
    val values = mutableMapOf<String, Any>()

    override fun getBoolean(key: String, default: Boolean) = values[key] as? Boolean ?: default
    override fun putBoolean(key: String, value: Boolean) { values[key] = value }
    override fun getInt(key: String, default: Int) = when (val v = values[key]) {
        is Int -> v
        is String -> v.toIntOrNull() ?: default
        else -> default
    }
    override fun putInt(key: String, value: Int) { values[key] = value }
    override fun getString(key: String, default: String) = values[key]?.toString() ?: default
    override fun putString(key: String, value: String) { values[key] = value }
}

class FakeThemeStore(override val colorCount: Int = 5) : ThemeStore {
    var mode = 0
    var color = 2
    var dynamic = true
    var motion = 2
    var expressive = true

    override suspend fun themeMode() = mode
    override suspend fun setThemeMode(mode: Int) { this.mode = mode }
    override suspend fun themeColor() = color
    override suspend fun setThemeColor(index: Int) { color = index }
    override suspend fun dynamicColor() = dynamic
    override suspend fun setDynamicColor(enabled: Boolean) { dynamic = enabled }
    override suspend fun motionLevel() = motion
    override suspend fun setMotionLevel(id: Int) { motion = id }
    override suspend fun expressiveDesign() = expressive
    override suspend fun setExpressiveDesign(enabled: Boolean) { expressive = enabled }
}

/** Bedtime config held in memory; [failure] simulates a missing precondition on update. */
class FakeBedtimeStore : BedtimeStore {
    var current = BedtimeConfig()
    var failure: String? = null

    override suspend fun config() = current
    override suspend fun update(config: BedtimeConfig) {
        failure?.let { throw IllegalStateException(it) }
        current = config
    }
}

package com.feldman.clock.appcontrol

import androidx.appfunctions.AppFunctionContext
import androidx.appfunctions.AppFunctionElementNotFoundException
import androidx.appfunctions.AppFunctionInvalidArgumentException
import androidx.appfunctions.AppFunctionNotSupportedException
import androidx.appfunctions.service.AppFunction
import com.feldman.clock.appcontrol.settings.InvalidSettingValueException
import com.feldman.clock.appcontrol.settings.SettingDefinition
import com.feldman.clock.appcontrol.settings.SettingsCatalog
import com.feldman.clock.appcontrol.settings.UnknownSettingException

/** The App Control settings trio over [SettingsCatalog]. */
class SettingsFunctions(private val catalog: () -> SettingsCatalog) {

    /**
     * Lists every setting the agent may read or change, with its type, allowed values and current value.
     *
     * @param appFunctionContext The AppFunction execution context.
     * @return Every setting of the app's settings screens.
     */
    @AppFunction(isDescribedByKDoc = true)
    suspend fun describeSettings(appFunctionContext: AppFunctionContext): List<SettingInfo> =
        catalog().definitions.map { it.toInfo() }

    /**
     * Reads settings.
     *
     * @param appFunctionContext The AppFunction execution context.
     * @param keys Setting keys from describeSettings; omit for all.
     * @return The current value of each requested setting.
     */
    @AppFunction(isDescribedByKDoc = true)
    suspend fun getSettings(appFunctionContext: AppFunctionContext, keys: List<String>? = null): List<SettingValue> {
        val settings = catalog()
        val wanted = keys.orEmpty().map { it.trim() }.filter { it.isNotEmpty() }
        return translateErrors {
            if (wanted.isEmpty()) {
                settings.definitions.map { SettingValue(it.key, it.read()) }
            } else {
                wanted.map { SettingValue(it, settings.get(it)) }
            }
        }
    }

    /**
     * Changes one setting, exactly as the app's settings screen would.
     *
     * @param appFunctionContext The AppFunction execution context.
     * @param key A key from describeSettings.
     * @param value The new value, as describeSettings' type says: true/false, a decimal number, one of the options, #RRGGBB, HH:mm or an ISO-8601 duration.
     * @return The setting's value after the change.
     */
    @AppFunction(isDescribedByKDoc = true)
    suspend fun setSetting(appFunctionContext: AppFunctionContext, key: String, value: String): SettingValue =
        translateErrors { SettingValue(key.trim(), catalog().set(key, value)) }
}

internal suspend fun SettingDefinition.toInfo() = SettingInfo(
    key = key,
    title = title,
    description = description,
    type = type,
    options = options,
    min = min,
    max = max,
    value = read(),
)

/** Maps catalog and validation errors to the AppFunction exceptions the spec asks for. */
internal inline fun <T> translateErrors(block: () -> T): T = try {
    block()
} catch (e: UnknownSettingException) {
    throw AppFunctionElementNotFoundException(e.message ?: "Unknown setting")
} catch (e: InvalidSettingValueException) {
    throw AppFunctionInvalidArgumentException(e.message ?: "Invalid value")
} catch (e: IllegalArgumentException) {
    throw AppFunctionInvalidArgumentException(e.message ?: "Invalid argument")
} catch (e: IllegalStateException) {
    // A precondition the app's own page would also refuse, e.g. Bedtime without DND access.
    throw AppFunctionNotSupportedException(e.message ?: "Not possible right now")
}

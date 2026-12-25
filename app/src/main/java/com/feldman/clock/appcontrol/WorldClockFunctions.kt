package com.feldman.clock.appcontrol

import android.content.Context
import android.text.format.DateFormat
import androidx.appfunctions.AppFunctionContext
import androidx.appfunctions.AppFunctionElementAlreadyExistsException
import androidx.appfunctions.AppFunctionElementNotFoundException
import androidx.appfunctions.AppFunctionInvalidArgumentException
import androidx.appfunctions.service.AppFunction
import androidx.core.content.edit
import com.feldman.clock.ui.clock.ClockViewModel
import com.feldman.clock.ui.clock.model.City
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import java.util.Calendar
import java.util.TimeZone

/**
 * World clock actions on the list the Clock screen shows. The list lives in the
 * `world_clock_prefs` file that [ClockViewModel] reads and observes.
 */
class WorldClockFunctions(context: Context) {

    private val prefs = context.applicationContext
        .getSharedPreferences(ClockViewModel.WORLD_CLOCK_PREFS, Context.MODE_PRIVATE)
    private val gson = Gson()

    /**
     * Lists the cities on the world clock with their current local time.
     *
     * @param appFunctionContext The AppFunction execution context.
     * @return The world clock cities, in the order the Clock screen shows them.
     */
    @AppFunction(isDescribedByKDoc = true)
    suspend fun listWorldClocks(appFunctionContext: AppFunctionContext): List<WorldClockInfo> =
        load().map { it.toInfo() }

    /**
     * Adds a city to the world clock.
     *
     * @param appFunctionContext The AppFunction execution context.
     * @param timeZone IANA time zone id, for example Asia/Tokyo or America/New_York.
     * @param name Name to show. Default: the city part of the time zone id.
     * @param country Country or region to show under the name. Omit for none.
     * @return The added world clock.
     */
    @AppFunction(isDescribedByKDoc = true)
    suspend fun addWorldClock(
        appFunctionContext: AppFunctionContext,
        timeZone: String,
        name: String? = null,
        country: String? = null,
    ): WorldClockInfo {
        val zone = timeZone.trim()
        if (zone !in TimeZone.getAvailableIDs()) {
            throw AppFunctionInvalidArgumentException(
                "Unknown time zone \"$timeZone\": use an IANA id such as Europe/London or Asia/Tokyo."
            )
        }
        val city = City(
            id = cityId(zone, name),
            name = name?.trim()?.takeIf { it.isNotEmpty() } ?: zone.substringAfterLast('/').replace('_', ' '),
            timeZone = zone,
            country = country?.trim().orEmpty(),
        )
        val cities = load()
        if (cities.any { it.id == city.id }) {
            throw AppFunctionElementAlreadyExistsException("${city.name} (${city.id}) is already on the world clock.")
        }
        save(cities + city)
        return city.toInfo()
    }

    /**
     * Removes a city from the world clock.
     *
     * @param appFunctionContext The AppFunction execution context.
     * @param worldClockId Id from listWorldClocks.
     * @return Which city was removed.
     */
    @AppFunction(isDescribedByKDoc = true)
    suspend fun removeWorldClock(appFunctionContext: AppFunctionContext, worldClockId: String): ActionResult {
        val cities = load()
        val city = cities.firstOrNull { it.id == worldClockId.trim() }
            ?: throw AppFunctionElementNotFoundException(
                "No world clock with id \"$worldClockId\". Existing ids: " +
                    cities.joinToString(", ") { it.id }.ifEmpty { "none" } + "."
            )
        save(cities - city)
        return ActionResult(city.id, "Removed ${city.name} from the world clock.")
    }

    private fun load(): List<City> {
        val json = prefs.getString(ClockViewModel.CITIES_KEY, null) ?: return emptyList()
        return gson.fromJson<List<City>>(json, object : TypeToken<List<City>>() {}.type).orEmpty()
    }

    private fun save(cities: List<City>) = prefs.edit { putString(ClockViewModel.CITIES_KEY, gson.toJson(cities)) }

    private fun City.toInfo(): WorldClockInfo {
        val calendar = Calendar.getInstance(TimeZone.getTimeZone(timeZone))
        return WorldClockInfo(
            id = id,
            name = name,
            timeZone = timeZone,
            country = country,
            localTime = DateFormat.format("HH:mm", calendar).toString(),
        )
    }

    /** Same id scheme as the city picker's time zone entries, so picker and agent never duplicate a city. */
    private fun cityId(zone: String, name: String?): String {
        val base = zone.replace("/", "_").replace("-", "_").lowercase()
        val custom = name?.trim()?.takeIf { it.isNotEmpty() }
            ?: return base
        val defaultName = zone.substringAfterLast('/').replace('_', ' ')
        return if (custom.equals(defaultName, ignoreCase = true)) base else "${base}_${custom.lowercase().replace(" ", "_")}"
    }
}

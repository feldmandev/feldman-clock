package com.feldman.clock.core.network

import com.feldman.clock.R

import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.GET

/**
 * City Database Service - loads comprehensive city list from JSON
 * NO API KEY REQUIRED - uses static data from GitHub
 * 
 * Database: kevinroberts/city-timezones - comprehensive worldwide city data with timezones
 * Source: https://github.com/kevinroberts/city-timezones
 */
interface CityDatabaseService {
    @GET("master/data/cityMap.json")
    suspend fun getCities(): List<JsonCity>

    companion object {
        // Using city-timezones database from GitHub (includes timezone data!)
        private const val BASE_URL = "https://raw.githubusercontent.com/kevinroberts/city-timezones/"
        
        fun create(): CityDatabaseService {
            val retrofit = Retrofit.Builder()
                .baseUrl(BASE_URL)
                .addConverterFactory(GsonConverterFactory.create())
                .build()
            
            return retrofit.create(CityDatabaseService::class.java)
        }
    }
}

data class JsonCity(
    val city: String,
    val country: String,
    val province: String?,
    val timezone: String,
    val city_ascii: String? = null,
    val pop: Double? = null
)

/**
 * The cities matching [query], best first: the city itself, then names that start with it or
 * contain it, then places in a matching province or country. Bigger cities win a tie.
 */
internal fun List<JsonCity>.matching(query: String): List<JsonCity> {
    val wanted = query.trim()
    fun rank(city: JsonCity): Int? {
        val names = listOfNotNull(city.city, city.city_ascii)
        return when {
            names.any { it.equals(wanted, ignoreCase = true) } -> 0
            names.any { it.startsWith(wanted, ignoreCase = true) } -> 1
            names.any { it.contains(wanted, ignoreCase = true) } -> 2
            city.province?.contains(wanted, ignoreCase = true) == true -> 3
            city.country.contains(wanted, ignoreCase = true) -> 3
            else -> null
        }
    }
    return mapNotNull { city -> rank(city)?.let { it to city } }
        .sortedWith(compareBy<Pair<Int, JsonCity>> { it.first }.thenByDescending { it.second.pop ?: 0.0 })
        .map { it.second }
}

package com.feldman.clock.core.network

import org.junit.Assert.assertEquals
import org.junit.Test

class CitySearchTest {
    private val cities = listOf(
        JsonCity("Binghamton", "United States of America", "New York", "America/New_York", pop = 100_000.0),
        JsonCity("London", "Canada", "Ontario", "America/Toronto", pop = 340_900.0),
        JsonCity("East London", "South Africa", "Eastern Cape", "Africa/Johannesburg", pop = 338_627.0),
        JsonCity("New York", "United States of America", "New York", "America/New_York", pop = 13_524_139.0),
        JsonCity("London", "United Kingdom", "Westminster", "Europe/London", pop = 7_994_104.0),
        JsonCity("São Paulo", "Brazil", "São Paulo", "America/Sao_Paulo", "Sao Paulo", 14_433_147.0)
    )

    @Test
    fun theCityItselfComesBeforeItsProvince() {
        assertEquals(listOf("New York", "Binghamton"), cities.matching("new york").map { it.city })
    }

    @Test
    fun theBiggerCityWinsATie() {
        assertEquals(
            listOf("United Kingdom", "Canada", "South Africa"),
            cities.matching("London").map { it.country }
        )
    }

    @Test
    fun accentsAndSpacesAreOptional() {
        assertEquals(listOf("São Paulo"), cities.matching("sao paulo ").map { it.city })
    }
}

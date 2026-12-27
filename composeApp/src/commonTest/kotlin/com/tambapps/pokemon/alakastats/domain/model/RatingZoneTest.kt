package com.tambapps.pokemon.alakastats.domain.model

import kotlin.test.Test
import kotlin.test.assertEquals

class RatingZoneTest {

    private fun zonesOf(iso: String?) = RatingZone.entries.filter { iso in it }

    @Test
    fun aCountryIsInOneZoneAtMost() {
        for (first in 'a'..'z') for (second in 'a'..'z') {
            val iso = "$first$second"
            assertEquals(true, zonesOf(iso).size <= 1, "$iso is in ${zonesOf(iso)}")
        }
    }

    @Test
    fun theZonesAreThoseOfPlayPokemonRatherThanTheContinents() {
        assertEquals(listOf(RatingZone.NORTH_AMERICA), zonesOf("pr"))
        assertEquals(listOf(RatingZone.LATIN_AMERICA), zonesOf("mx"))
        assertEquals(listOf(RatingZone.EUROPE), zonesOf("tr"))
        assertEquals(emptyList(), zonesOf("ru"))
        assertEquals(emptyList(), zonesOf("il"))
        assertEquals(emptyList(), zonesOf("jp"))
    }

    @Test
    fun theCaseOfTheCodeDoesntMatter() {
        assertEquals(listOf(RatingZone.EUROPE), zonesOf("FR"))
    }

    @Test
    fun aRegionWithoutACodeIsInNoZone() {
        assertEquals(emptyList(), zonesOf(null))
    }
}

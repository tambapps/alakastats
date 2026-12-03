package com.tambapps.pokemon.alakastats.infrastructure.repository

import com.tambapps.pokemon.alakastats.domain.model.Format
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertTrue

/** The popular Pokémon, teams and common filters of each regulation, e.g. for the speed scale */
class FormatDataFileTest {

    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun everyRegulationHasItsFile() = runTest {
        declareBundledFormats()
        val repository = LocalFormatDataRepository(json)
        val baseStats = LocalPokemonBaseStatsRepository(json)
        for (format in Format.entries - Format.NONE) {
            val data = repository.get(format).getOrNull()
            assertTrue(data != null && data.popularPokemons.isNotEmpty(), "$format has its format data")
            // a Pokémon without base stats would have a speed of 0 on the speed scale
            val withoutStats = baseStats.getBaseStats(data.popularPokemons).getOrNull()!!
                .filterValues { it.speed == 0 }.keys
            assertTrue(withoutStats.isEmpty(), "$format's popular Pokémon without base stats: $withoutStats")
        }
    }
}

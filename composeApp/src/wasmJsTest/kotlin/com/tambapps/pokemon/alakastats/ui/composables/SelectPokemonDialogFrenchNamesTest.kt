package com.tambapps.pokemon.alakastats.ui.composables

import com.tambapps.pokemon.PokemonName
import com.tambapps.pokemon.alakastats.infrastructure.repository.LocalPokedexRepository
import com.tambapps.pokemon.alakastats.ui.screen.damagecalc.PICKABLE_POKEMON_NAMES
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The French names of the Pokémon picker, from the bundled Pokédex: wasmJs only, like the tests reading bundled files */
class SelectPokemonDialogFrenchNamesTest {

    // the damage calc's pickable Pokémon are named after its own dex (e.g. Gourgeist-Average)
    @Test
    fun theDamageCalcsPokemonHaveTheirFrenchName() = runTest {
        val pokedex = LocalPokedexRepository(Json { ignoreUnknownKeys = true }).getPokedex().getOrNull()!!
        val missing = PICKABLE_POKEMON_NAMES.filter { pokedex.frenchNameOf(it) == null }
        assertEquals(emptyList(), missing)
        assertEquals("Dracaufeu", pokedex.frenchNameOf(PokemonName("Charizard")))
        assertTrue(PICKABLE_POKEMON_NAMES.any { pokedex.frenchNameOf(it) == "Banshitrouye" })
    }
}

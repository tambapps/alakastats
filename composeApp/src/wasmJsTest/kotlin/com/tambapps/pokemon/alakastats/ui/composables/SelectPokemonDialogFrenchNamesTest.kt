package com.tambapps.pokemon.alakastats.ui.composables

import com.tambapps.pokemon.PokemonName
import com.tambapps.pokemon.alakastats.domain.model.Format
import com.tambapps.pokemon.alakastats.infrastructure.repository.LocalPokedexRepository
import com.tambapps.pokemon.alakastats.infrastructure.repository.LocalStaticFormatDataRepository
import com.tambapps.pokemon.alakastats.infrastructure.repository.declareBundledFormats
import com.tambapps.pokemon.alakastats.ui.screen.damagecalc.legalPickablePokemonNames
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The French names of the Pokémon picker, from the bundled Pokédex: wasmJs only, like the tests reading bundled files */
class SelectPokemonDialogFrenchNamesTest {

    private val json = Json { ignoreUnknownKeys = true }

    // the damage calc's pickable Pokémon are named after its own dex (e.g. Gourgeist-Average)
    @Test
    fun theDamageCalcsPokemonHaveTheirFrenchName() = runTest {
        declareBundledFormats()
        val pokedex = LocalPokedexRepository(json).getPokedex().getOrNull()!!
        // the ones it offers: of the current regulation, the Pokédex's
        val pickable = legalPickablePokemonNames(LocalStaticFormatDataRepository(json).get(Format.CURRENT).legalPokemons)
        val missing = pickable.filter { pokedex.frenchNameOf(it) == null }
        assertEquals(emptyList(), missing)
        assertEquals("Dracaufeu", pokedex.frenchNameOf(PokemonName("Charizard")))
        assertTrue(pickable.any { pokedex.frenchNameOf(it) == "Banshitrouye" })
    }
}

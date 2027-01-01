package com.tambapps.pokemon.alakastats.ui.screen.pokedex

import com.tambapps.pokemon.alakastats.domain.model.Pokedex
import com.tambapps.pokemon.alakastats.infrastructure.repository.LocalPokedexRepository
import com.tambapps.pokemon.alakastats.ui.navigation.AppRoute
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The search of the whole Pokédex, on the bundled one */
class PokedexSearchTest {

    private val repository = LocalPokedexRepository(Json { ignoreUnknownKeys = true })

    private suspend fun pokedex(): Pokedex = repository.getPokedex().getOrNull()!!

    private fun Pokedex.routes(query: String) = searchSheets(query).map { it.sheetRoute }

    @Test
    fun allTheKindsOfSheetsAreSearched() = runTest {
        val pokedex = pokedex()
        assertEquals(AppRoute.PokedexPokemon("charizard"), pokedex.routes("dracaufeu").first())
        assertEquals(AppRoute.PokedexMove("trick-room"), pokedex.routes("trick room").first())
        assertEquals(AppRoute.PokedexAbility("intimidate"), pokedex.routes("intimidate").first())
    }

    @Test
    fun theMegasAreSearched() = runTest {
        assertTrue(AppRoute.PokedexPokemon("charizard-mega-y") in pokedex().routes("charizard"))
    }

    @Test
    fun whatHasNoSheetIsLeftOut() = runTest {
        val pokedex = pokedex()
        for (item in pokedex.items) {
            assertTrue(item !in pokedex.searchSheets(item.name.en), item.id)
        }
        val morpeko = pokedex.routes("morpeko")
        assertTrue(AppRoute.PokedexPokemon("morpeko") in morpeko)
        assertTrue(AppRoute.PokedexPokemon("morpeko-hangry") !in morpeko)
    }

    @Test
    fun aSingleLetterIsTooShort() = runTest {
        val pokedex = pokedex()
        assertEquals(emptyList(), pokedex.searchSheets("c "))
        assertTrue(pokedex.searchSheets("ch").isNotEmpty())
    }
}

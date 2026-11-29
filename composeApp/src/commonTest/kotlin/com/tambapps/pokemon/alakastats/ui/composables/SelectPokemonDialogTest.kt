package com.tambapps.pokemon.alakastats.ui.composables

import com.tambapps.pokemon.PokemonName
import com.tambapps.pokemon.alakastats.infrastructure.repository.LocalPokedexRepository
import com.tambapps.pokemon.alakastats.ui.screen.damagecalc.PICKABLE_POKEMON_NAMES
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The search of the Pokémon picker, by English or French name */
class SelectPokemonDialogTest {

    private val charizard = PokemonName("Charizard")
    private val mrRime = PokemonName("Mr. Rime")
    private val incineroar = PokemonName("Incineroar")
    private val pokemons = listOf(charizard, mrRime, incineroar)
    private val frenchNames = mapOf(charizard to "Dracaufeu", mrRime to "M. Glaquette", incineroar to "Félinferno")

    private fun search(query: String) = matchingPokemons(pokemons, query, frenchNames::get)

    @Test
    fun aPokemonIsSearchedByItsEnglishOrFrenchName() {
        assertEquals(listOf(charizard), search("chari"))
        assertEquals(listOf(charizard), search("Dracau"))
        assertEquals(listOf(incineroar), search("felinferno"))
    }

    @Test
    fun theCaseAccentsAndPunctuationAreIgnored() {
        assertEquals(listOf(mrRime), search("mr rime"))
        assertEquals(listOf(mrRime), search("M. GLAQUETTE"))
        assertEquals(listOf(incineroar), search("Félin"))
    }

    // the fewer, the sooner the wheel shows
    @Test
    fun theNamesStartingWithTheQueryComeAlone() {
        val garchomp = PokemonName("Garchomp")
        val kingambit = PokemonName("Kingambit")
        val all = listOf(garchomp, kingambit, charizard)
        assertEquals(listOf(garchomp), matchingPokemons(all, "ga") { null })
        // a word of the name
        assertEquals(listOf(mrRime), search("rime"))
        assertEquals(listOf(mrRime), search("glaq"))
    }

    @Test
    fun withoutNameStartingWithTheQueryTheNamesContainingItCome() {
        assertEquals(listOf(charizard), search("zard"))
        assertEquals(listOf(charizard), search("caufeu"))
    }

    @Test
    fun onlyTheLegalPokemonAreListed() {
        val sirfetchd = PokemonName("sirfetch-d")
        val all = pokemons + sirfetchd
        // the legal names written otherwise
        val legal = listOf(PokemonName("charizard"), PokemonName("Sirfetch’d"))
        assertEquals(listOf(charizard, sirfetchd), legalOnly(all, legal))
        // unknown legal Pokémon: all of them
        assertEquals(all, legalOnly(all, emptyList()))
    }

    // what Enter selects on desktop
    @Test
    fun theFirstResultThatCanBeSelectedIsHighlighted() {
        assertEquals(0, firstSelectable(pokemons) { false })
        assertEquals(1, firstSelectable(pokemons) { it == charizard })
        assertEquals(-1, firstSelectable(pokemons) { true })
    }

    @Test
    fun noQueryGivesThemAll() {
        assertEquals(pokemons, search(""))
        assertEquals(pokemons, search("  "))
    }

    @Test
    fun aPokemonWithoutFrenchNameIsSearchedByItsEnglishOne() {
        assertEquals(listOf(charizard), matchingPokemons(pokemons, "chari") { null })
    }

    // the damage calc's pickable Pokémon are named after its own dex (e.g. Gourgeist-Average)
    @Test
    fun theDamageCalcsPokemonHaveTheirFrenchName() = runTest {
        val pokedex = LocalPokedexRepository(Json { ignoreUnknownKeys = true }).getPokedex().getOrNull()!!
        val missing = PICKABLE_POKEMON_NAMES.filter { pokedex.frenchNameOf(it) == null }
        assertEquals(emptyList(), missing)
        assertEquals("Dracaufeu", pokedex.frenchNameOf(charizard))
        assertTrue(PICKABLE_POKEMON_NAMES.any { pokedex.frenchNameOf(it) == "Banshitrouye" })
    }
}

package com.tambapps.pokemon.alakastats.ui.screen.damagecalc

import com.tambapps.pokemon.PokemonName
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SuggestionCatalogTest {

    private val catalog = SuggestionCatalog(listOf("Moonblast", "Fake Out"))

    @Test
    fun aValueIsMatchedWithTheCatalogSpelling() {
        assertEquals("Moonblast", catalog.match("moonblast"))
        assertEquals("Fake Out", catalog.match("  fake out "))
    }

    @Test
    fun anUnknownValueIsNotMatched() {
        assertNull(catalog.match("Moon"))
    }

    @Test
    fun aBlankValueOnlyMatchesWhenAllowed() {
        assertNull(catalog.match(" "))
        assertEquals("", SuggestionCatalog(listOf("Leftovers"), allowBlank = true).match(" "))
    }

    @Test
    fun anEmptyMoveSlotAndNoItemAreAllowedButNoAbility() {
        assertEquals("", MOVE_CATALOG.match(""))
        assertEquals("", ITEM_CATALOG.match(""))
        assertNull(ABILITY_CATALOG.match(""))
    }

    // the items a newer regulation allows: e.g. the stone the mega form of a Pokémon not legal yet gets
    @Test
    fun theItemsNotInChampionsYetAreItems() {
        assertEquals("Darkranite", ITEM_CATALOG.match("darkranite"))
        assertEquals("Choice Band", ITEM_CATALOG.match("choice band"))
        assertEquals("Leftovers", ITEM_CATALOG.match("leftovers"))
    }

    // the abilities a newer regulation allows
    @Test
    fun theAbilitiesNotInChampionsYetAreAbilities() {
        assertEquals("Gorilla Tactics", ABILITY_CATALOG.match("gorilla tactics"))
        assertEquals("Intimidate", ABILITY_CATALOG.match("intimidate"))
    }

    @Test
    fun thePickablePokemonAreTheRegulationsOnes() {
        // named after Showdown, the dex's being named after the source calculator (e.g. Lycanroc-Midday, Mega Charizard X)
        val legal = listOf("incineroar", "lycanroc", "gourgeist", "charizard", "charizard-mega-x").map(::PokemonName)
        val pickable = legalPickablePokemonNames(legal).map { it.value }
        // Gourgeist's sizes too, which are the same Pokémon
        assertEquals(
            listOf("Charizard", "Gourgeist-Average", "Gourgeist-Large", "Gourgeist-Small", "Gourgeist-Super", "Incineroar", "Lycanroc-Midday"),
            pickable,
        )
    }

    // no regulation, no legal Pokémon: none is left out
    @Test
    fun everyPokemonIsPickableWithoutRegulation() {
        assertEquals(PICKABLE_POKEMON_NAMES, legalPickablePokemonNames(emptyList()))
        assertTrue(PICKABLE_POKEMON_NAMES.any { it.value == "Darkrai" })
    }
}

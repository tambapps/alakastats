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

    // the mega form of a Pokémon a newer regulation allows gets its stone, which must then be accepted
    @Test
    fun theStoneOfAMegaNotLegalYetIsAnItem() {
        assertEquals("Darkranite", ITEM_CATALOG.match("darkranite"))
        assertEquals("Leftovers", ITEM_CATALOG.match("leftovers"))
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

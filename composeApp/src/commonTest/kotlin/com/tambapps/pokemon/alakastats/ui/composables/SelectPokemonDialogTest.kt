package com.tambapps.pokemon.alakastats.ui.composables

import com.tambapps.pokemon.PokemonName
import kotlin.test.Test
import kotlin.test.assertEquals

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

    // e.g. the Megas the sprites' mapping doesn't have
    @Test
    fun theLegalPokemonAreListedWhenKnown() {
        val megaRaichuX = PokemonName("raichu-mega-x")
        val vivillon = PokemonName("vivillon")
        val vivillonPolar = PokemonName("vivillon-polar")
        val hangry = PokemonName("morpeko-hangry")
        val legal = listOf(charizard, megaRaichuX, vivillon, vivillonPolar, hangry)
        // without the cosmetic forms, the same Pokémon, nor the forms only taken in battle
        assertEquals(
            listOf(charizard, megaRaichuX, vivillon),
            selectablePokemons(pokemons, legal, battleOnlyForms = listOf(hangry), cosmeticForms = listOf(PokemonName("Vivillon-Polar"))),
        )
    }

    @Test
    fun allThePokemonAreListedWhenTheLegalOnesArentKnown() {
        val hangry = PokemonName("morpeko-hangry")
        assertEquals(pokemons, selectablePokemons(pokemons + hangry, emptyList(), listOf(hangry), emptyList()))
    }

    @Test
    fun theFormsOnlyTakenInBattleAreLeftOut() {
        val morpeko = PokemonName("morpeko")
        val hangry = PokemonName("morpeko-hangry")
        assertEquals(listOf(morpeko), withoutForms(listOf(morpeko, hangry), listOf(PokemonName("Morpeko-Hangry"))))
        assertEquals(listOf(morpeko, hangry), withoutForms(listOf(morpeko, hangry), emptyList()))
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
}

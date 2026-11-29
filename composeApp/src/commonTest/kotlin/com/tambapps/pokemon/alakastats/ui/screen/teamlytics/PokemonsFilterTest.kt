package com.tambapps.pokemon.alakastats.ui.screen.teamlytics

import com.tambapps.pokemon.PokemonName
import com.tambapps.pokemon.alakastats.ui.model.PokemonFilter
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** The rules of the Pokémon filters' dialog: how many Pokémon can be added, which can lead */
class PokemonsFilterTest {

    private val selection = PokemonsFilter("Selection", "Selection", emptyList(), allowLead = true, max = 4)
    private val team = PokemonsFilter("Team", "Team", emptyList(), allowLead = false, max = 6)

    private fun pokemon(name: String, asLead: Boolean = false) = PokemonFilter(PokemonName(name), asLead)

    private val incineroar = pokemon("incineroar")
    private val rillaboom = pokemon("rillaboom")
    private val urshifu = pokemon("urshifu")
    private val amoonguss = pokemon("amoonguss")

    @Test
    fun canAddUntilTheMax() {
        assertTrue(selection.canAdd(listOf(incineroar, rillaboom, urshifu)))
        assertFalse(selection.canAdd(listOf(incineroar, rillaboom, urshifu, amoonguss)))
    }

    // a 5th Pokémon could be added as lead, the filter then never matching a selection of 4
    @Test
    fun noPokemonCanBeAddedPastTheMaxEvenWithoutLeads() {
        val full = listOf(incineroar, rillaboom, urshifu, amoonguss)
        assertEquals(0, selection.leadCount(full))
        assertFalse(selection.canAdd(full))
    }

    @Test
    fun aPokemonIsSetAsLead() {
        val pokemons = listOf(incineroar, rillaboom)
        assertEquals(listOf(incineroar.copy(asLead = true), rillaboom), selection.toggleLead(pokemons, incineroar))
    }

    @Test
    fun aLeadIsUnset() {
        val lead = incineroar.copy(asLead = true)
        assertEquals(listOf(incineroar, rillaboom), selection.toggleLead(listOf(lead, rillaboom), lead))
    }

    @Test
    fun aThirdLeadIsRefused() {
        val leads = listOf(incineroar.copy(asLead = true), rillaboom.copy(asLead = true), urshifu)
        assertFalse(selection.canToggleLead(leads, urshifu))
        assertEquals(leads, selection.toggleLead(leads, urshifu))
    }

    @Test
    fun aLeadCanBeUnsetWith2Leads() {
        val lead = incineroar.copy(asLead = true)
        val leads = listOf(lead, rillaboom.copy(asLead = true), urshifu)
        assertTrue(selection.canToggleLead(leads, lead))
        assertEquals(1, selection.leadCount(selection.toggleLead(leads, lead)))
    }

    @Test
    fun spritesAreOnBalancedRows() {
        assertEquals(listOf(1, 2, 3, 2, 3, 3), (1..6).map(::spriteGridColumns))
    }

    @Test
    fun noLeadInAFilterWithoutLeads() {
        val pokemons = listOf(incineroar, rillaboom)
        assertFalse(team.canToggleLead(pokemons, incineroar))
        assertEquals(pokemons, team.toggleLead(pokemons, incineroar))
    }
}

package com.tambapps.pokemon.alakastats.ui.screen.damagecalc

import com.tambapps.pokemon.PokemonName
import com.tambapps.pokemon.champions.engine.Status
import kotlin.test.Test
import kotlin.test.assertEquals

/** Like the source calculator, Flame Orb and Toxic Orb set the status they give, which the user can still change */
class DamageCalcOrbStatusTest {

    private fun pokemon() = DamageCalcViewModel().attacker.apply {
        selectSpecies(PokemonName("Ursaluna"))
        item = "Leftovers"
    }

    @Test
    fun anOrbSetsItsStatus() {
        val pokemon = pokemon()
        pokemon.item = "Flame Orb"
        assertEquals(Status.BURNED, pokemon.status)
        assertEquals(Status.BURNED, pokemon.toBattlePokemon()!!.status)
        pokemon.item = "Toxic Orb"
        assertEquals(Status.BADLY_POISONED, pokemon.status)
    }

    @Test
    fun anotherItemGivesBackTheStatusSetBefore() {
        val pokemon = pokemon()
        pokemon.item = "Flame Orb"
        pokemon.item = "Life Orb"
        assertEquals(Status.HEALTHY, pokemon.status)

        pokemon.status = Status.PARALYZED
        pokemon.item = "Toxic Orb"
        assertEquals(Status.BADLY_POISONED, pokemon.status)
        pokemon.item = ""
        assertEquals(Status.PARALYZED, pokemon.status)
    }

    @Test
    fun theUserCanStillChangeTheStatus() {
        val pokemon = pokemon()
        pokemon.item = "Flame Orb"
        pokemon.status = Status.HEALTHY
        assertEquals(Status.HEALTHY, pokemon.status)
        // kept when the item changes
        pokemon.item = "Leftovers"
        assertEquals(Status.HEALTHY, pokemon.status)
    }

    @Test
    fun anItemWithoutStatusKeepsTheUsersOne() {
        val pokemon = pokemon()
        pokemon.status = Status.POISONED
        pokemon.item = "Sitrus Berry"
        assertEquals(Status.POISONED, pokemon.status)
    }
}

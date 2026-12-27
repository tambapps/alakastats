package com.tambapps.pokemon.alakastats.domain.model

import com.tambapps.pokemon.AbilityName
import com.tambapps.pokemon.ItemName
import com.tambapps.pokemon.MoveName
import com.tambapps.pokemon.PokeType
import com.tambapps.pokemon.PokemonName
import com.tambapps.pokemon.alakastats.infrastructure.showdown.parsePackedTeam
import com.tambapps.pokemon.alakastats.infrastructure.showdown.withNamesOf
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class PokedexNamesTest {

    private val pokedex = Pokedex(
        formatId = "test",
        species = emptyList(),
        moves = listOf("U-turn", "Will-O-Wisp", "King's Shield", "Light of Ruin", "Fake Out").map(::move),
        abilities = listOf("Good as Gold", "Intimidate").map(::ability),
        items = listOf("King's Rock", "Sitrus Berry").map(::item),
        types = emptyList(),
    )

    private fun move(name: String) = PokedexMove(
        id = MoveName(name).normalized.value, name = LocalizedName(name, name), type = PokeType.NORMAL,
        damageClass = DamageClass.PHYSICAL, basePower = 0, accuracy = null, pp = 8, priority = 0, target = "normal",
        makesContact = false, classifications = emptySet(), shortDesc = null, desc = null, descFr = null,
        championsModified = false,
    )

    private fun ability(name: String) =
        PokedexAbility(AbilityName(name).normalized.value, LocalizedName(name, name), null, null, null, false)

    private fun item(name: String) =
        PokedexItem(ItemName(name).normalized.value, LocalizedName(name, name), emptyList(), null, null, null, false)

    @Test
    fun namesAReplaysSheet() {
        // as the replay parser rebuilds them
        val sheet = OpenTeamSheet(
            listOf(
                OtsPokemon(
                    PokemonName("Gholdengo"), ItemName("Kings Rock"), AbilityName("Goodas Gold"),
                    listOf("Uturn", "Will O Wisp", "Lightof Ruin", "Unknown Move").map(::MoveName), 50, null, null,
                )
            )
        ).withNamesOf(pokedex).pokemons.single()
        assertEquals("King's Rock", sheet.item.value)
        assertEquals("Good as Gold", sheet.ability.value)
        // a move the Pokédex doesn't have is kept
        assertEquals(listOf("U-turn", "Will-O-Wisp", "Light of Ruin", "Unknown Move"), sheet.moves.map { it.value })
    }

    @Test
    fun namesABattlesSheet() {
        val sheet = parsePackedTeam("Incineroar||SitrusBerry|Intimidate|FakeOut,Uturn,WillOWisp,KingsShield|Careful||||||")
            .single().withNamesOf(pokedex)
        assertEquals("Sitrus Berry", sheet.item)
        assertEquals("Intimidate", sheet.ability)
        assertEquals(listOf("Fake Out", "U-turn", "Will-O-Wisp", "King's Shield"), sheet.moves)
    }

    @Test
    fun showsTheDashesOnceThePokedexIsLoaded() {
        assertEquals("U-turn", pokedex.displayNameOf(MoveName("u-turn")))
        val loading: Pokedex? = null
        assertEquals("U Turn", loading.displayNameOf(MoveName("u-turn")))
        assertEquals("Trick Room", pokedex.displayNameOf(MoveName("trick-room")))
    }

    @Test
    fun aSheetWithoutItemHasNoneInItsPokepaste() {
        val pokemon = OtsPokemon(PokemonName("Gholdengo"), ItemName(""), AbilityName("Good as Gold"), emptyList(), 50, null, null)
        assertNull(OpenTeamSheet(listOf(pokemon)).withNamesOf(pokedex).toPokepaste().pokemons.single().item)
    }
}

package com.tambapps.pokemon.alakastats.domain.model

import com.tambapps.pokemon.AbilityName
import com.tambapps.pokemon.ItemName
import com.tambapps.pokemon.MoveName

/*
 * The names as the games write them. Showdown's team sheets have them without spaces nor punctuation (WillOWisp,
 * GoodasGold), which can't be put back without the Pokédex. A name the Pokédex doesn't have is kept as it is
 */

fun Pokedex.nameOf(move: MoveName): MoveName = move(move)?.let { MoveName(it.name.en) } ?: move
fun Pokedex.nameOf(ability: AbilityName): AbilityName = ability(ability)?.abilityName ?: ability
fun Pokedex.nameOf(item: ItemName): ItemName = item(item)?.itemName ?: item

/** The sheet with the names of the Pokédex */
fun OpenTeamSheet.withNamesOf(pokedex: Pokedex): OpenTeamSheet = copy(
    pokemons = pokemons.map { pokemon ->
        pokemon.copy(
            item = pokedex.nameOf(pokemon.item),
            ability = pokedex.nameOf(pokemon.ability),
            moves = pokemon.moves.map(pokedex::nameOf),
        )
    }
)

/** The name to show, which keeps its dashes (U-turn) unlike [MoveName.pretty], used while the Pokédex isn't loaded */
fun Pokedex?.displayNameOf(move: MoveName): String = this?.move(move)?.name?.en ?: move.pretty
fun Pokedex?.displayNameOf(ability: AbilityName): String = this?.ability(ability)?.name?.en ?: ability.pretty
fun Pokedex?.displayNameOf(item: ItemName): String = this?.item(item)?.name?.en ?: item.pretty

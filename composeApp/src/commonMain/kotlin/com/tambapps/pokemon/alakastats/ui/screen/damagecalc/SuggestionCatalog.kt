package com.tambapps.pokemon.alakastats.ui.screen.damagecalc

import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.tambapps.pokemon.PokemonName
import com.tambapps.pokemon.alakastats.domain.model.Format
import com.tambapps.pokemon.alakastats.domain.model.Teamlytics
import com.tambapps.pokemon.alakastats.domain.repository.PokedexRepository
import com.tambapps.pokemon.alakastats.domain.repository.StaticFormatDataRepository
import com.tambapps.pokemon.alakastats.ui.service.PokemonSprite
import com.tambapps.pokemon.champions.data.Ability
import com.tambapps.pokemon.champions.data.ChampionsDex
import com.tambapps.pokemon.champions.data.Item
import org.koin.compose.koinInject

/**
 * The values a text field suggests and accepts, with how they're shown, shared by the desktop layout's text fields and
 * the mobile layout's dialogs so that both behave and look the same
 *
 * @param allowBlank whether an empty value can be applied (e.g. no item)
 * @param suggestionLeadingContent what's shown before a suggested value (e.g. a move's type icon)
 */
internal class SuggestionCatalog(
    val values: List<String>,
    val allowBlank: Boolean = false,
    val suggestionLeadingContent: (@Composable (String) -> Unit)? = null,
) {

    /**
     * The value [input] stands for, with the catalog's spelling (e.g. "Moonblast" for "moonblast "), "" for a blank
     * input if [allowBlank], null if it's none of [values]
     */
    fun match(input: String): String? =
        if (input.isBlank()) "".takeIf { allowBlank }
        else values.firstOrNull { it.equals(input.trim(), ignoreCase = true) }
}

/**
 * The pokemon the damage calc offers: the species of its dex legal in [team]'s regulation, forms being selected
 * separately. All of them without a regulation (a team without one, the calc without a team), until the regulation's
 * legal Pokémon are read, or if they can't be
 */
@Composable
internal fun rememberPickablePokemonNames(team: Teamlytics?): List<PokemonName> {
    val format = team?.format ?: Format.NONE
    val staticFormatDataRepository = koinInject<StaticFormatDataRepository>()
    val pickable by produceState(PICKABLE_POKEMON_NAMES, format) {
        value = PICKABLE_POKEMON_NAMES
        if (format == Format.NONE) return@produceState
        runCatching { staticFormatDataRepository.get(format).legalPokemons }
            .onSuccess { value = legalPickablePokemonNames(it) }
    }
    return pickable
}

// the species legal in [team]'s regulation, all of them without one, forms being selected separately
@Composable
internal fun rememberPokemonCatalog(team: Teamlytics?): SuggestionCatalog {
    val pickable = rememberPickablePokemonNames(team)
    return remember(pickable) {
        SuggestionCatalog(
            values = pickable.map { it.value },
            suggestionLeadingContent = { PokemonSprite(PokemonName(it), Modifier.size(32.dp)) },
        )
    }
}

// the abilities of the engine, the ones not in Champions yet included (e.g. Gorilla Tactics)
internal val ABILITY_CATALOG by lazy {
    SuggestionCatalog(Ability.entries.filter { it != Ability.NO_ABILITY }.map { it.displayName })
}

/**
 * The abilities of the engine, and the Pokédex's, which could have one the engine doesn't know yet (Showdown knowing it
 * before the source calculator): the engine ignores it
 */
@Composable
internal fun rememberAbilityCatalog(): SuggestionCatalog {
    val pokedexRepository = koinInject<PokedexRepository>()
    val pokedexAbilities by produceState(emptyList<String>()) {
        value = pokedexRepository.getPokedex().getOrNull()?.abilities?.map { it.name.en }.orEmpty()
    }
    return remember(pokedexAbilities) {
        if (pokedexAbilities.isEmpty()) ABILITY_CATALOG
        else SuggestionCatalog((ABILITY_CATALOG.values + pokedexAbilities).distinctBy { it.lowercase() }.sorted())
    }
}

/**
 * The items of the engine, the ones not in Champions yet included (e.g. Choice Band, Darkranite, the stone a mega form
 * gets). No item is allowed
 */
internal val ITEM_CATALOG by lazy {
    SuggestionCatalog(
        values = Item.entries.map { it.displayName },
        allowBlank = true,
        suggestionLeadingContent = { DamageCalcItemIcon(it, Modifier.size(32.dp)) },
    )
}

// an empty move slot is allowed
internal val MOVE_CATALOG by lazy {
    SuggestionCatalog(
        values = ChampionsDex.allMoves.map { it.name.value }.sorted(),
        allowBlank = true,
        suggestionLeadingContent = { MoveSuggestionTypeIcon(it) },
    )
}

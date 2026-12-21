package com.tambapps.pokemon.alakastats.ui.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.navigation3.runtime.NavKey
import com.tambapps.pokemon.AbilityName
import com.tambapps.pokemon.MoveName
import com.tambapps.pokemon.PokemonName
import com.tambapps.pokemon.alakastats.domain.model.Pokedex
import com.tambapps.pokemon.alakastats.domain.repository.PokedexRepository
import com.tambapps.pokemon.alakastats.ui.screen.championsusage.UsageNames
import kotlinx.browser.document
import org.koin.compose.koinInject

private const val APP_NAME = "Alakastats"

/**
 * The titles of the browser's tab: what the current screen shows when it says something, followed by the app's name
 */
internal object PageTitles {

    /** The title of the tab for a back stack, its last screen being the one shown */
    fun titleOf(backStack: List<NavKey>, pokedex: Pokedex?): String =
        backStack.lastOrNull()?.let { descriptionOf(it, pokedex) }?.let { "$it | $APP_NAME" } ?: APP_NAME

    /** Whether the description of a screen has a name found in the Pokédex */
    fun needsPokedex(route: NavKey): Boolean = when (route) {
        is AppRoute.PokedexPokemon -> route.form != null
        is AppRoute.PokedexMove, is AppRoute.PokedexAbility, is AppRoute.ChampionsUsagePokemon, is AppRoute.PokemonDetails -> true
        else -> false
    }

    /**
     * What a screen shows, null for the ones keeping the app's name alone
     *
     * @param pokedex where the names of the Pokémon, moves and abilities are found, null while it's loading: their name
     * is then made from their id
     */
    private fun descriptionOf(route: NavKey, pokedex: Pokedex?): String? = when (route) {
        AppRoute.DamageCalc -> "Damage Calc"
        AppRoute.Pokedex -> "Pokedex"
        is AppRoute.PokedexPokemon -> route.form?.let { pokemonNameOf(it, pokedex) } ?: "Pokedex"
        AppRoute.PokedexMoves -> "Moves"
        is AppRoute.PokedexMove -> pokedex?.move(MoveName(route.move))?.name?.en ?: MoveName(route.move).pretty
        AppRoute.PokedexAbilities -> "Abilities"
        is AppRoute.PokedexAbility -> pokedex?.ability(AbilityName(route.ability))?.name?.en ?: AbilityName(route.ability).pretty
        AppRoute.SpeedTiers -> "Speed Tiers"
        AppRoute.Ladder -> "Champions Ladder"
        AppRoute.ChampionsUsage -> "Champions Usage"
        // as its screen names it
        is AppRoute.ChampionsUsagePokemon -> "${UsageNames(pokedex).pokemon(route.id).displayName}'s Usage"
        AppRoute.About -> "About"
        AppRoute.ShowdownReplays -> "Showdown Replays"
        is AppRoute.Play -> "Play"
        is AppRoute.PlayBattle -> "Battle"
        // the damage calc of a team is one of its tabs, named as the screen
        is AppRoute.Teamlytics -> route.tab.title
        is AppRoute.PokemonDetails -> pokemonNameOf(route.pokemonName, pokedex)
        else -> null
    }

    private fun pokemonNameOf(name: String, pokedex: Pokedex?): String =
        pokedex?.species(PokemonName(name))?.displayName ?: PokemonName(name).pretty
}

/**
 * Keeps the title of the browser's tab the one of the screen shown. The Pokédex is only loaded for the screens naming
 * something in it, which load it anyway
 */
@Composable
internal fun BrowserPageTitle(backStack: List<NavKey>) {
    val pokedexRepository = koinInject<PokedexRepository>()
    var pokedex by remember { mutableStateOf<Pokedex?>(null) }
    val needsPokedex by remember(backStack) {
        derivedStateOf { backStack.lastOrNull()?.let(PageTitles::needsPokedex) == true }
    }
    LaunchedEffect(needsPokedex) {
        if (needsPokedex && pokedex == null) pokedexRepository.getPokedex().onRight { pokedex = it }
    }
    LaunchedEffect(backStack) {
        snapshotFlow { PageTitles.titleOf(backStack.toList(), pokedex) }.collect { document.title = it }
    }
}

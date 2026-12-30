package com.tambapps.pokemon.alakastats.ui.model

import com.tambapps.pokemon.PokemonName
import com.tambapps.pokemon.alakastats.domain.model.GameOutcome
import com.tambapps.pokemon.alakastats.domain.model.Player
import com.tambapps.pokemon.alakastats.domain.model.UserName
import com.tambapps.pokemon.alakastats.domain.model.toShowdownUserId

/**
 * The filters of a team's replays
 *
 * @param bots the Showdown ids of the players known to be bots, whose replays are left out. Null for the replays with a
 * bot to be shown
 */
data class ReplayFilters(
    val opponentTeam: List<PokemonFilter> = listOf(),
    val opponentSelection: List<PokemonFilter> = listOf(),
    val usernames: Set<UserName> = setOf(),
    val yourSelection: List<PokemonFilter> = listOf(),
    val gameOutcome: GameOutcome? = null,
    val bots: Set<String>? = null,
) {
    val noBots get() = bots != null

    fun hasAny() = opponentTeam.isNotEmpty() || opponentSelection.isNotEmpty() || yourSelection.isNotEmpty()
            || usernames.isNotEmpty() || gameOutcome != null || noBots

    /** Whether one of these Showdown players is a bot to leave out */
    fun leavesOut(showdownPlayers: List<Player>) =
        bots != null && showdownPlayers.any { toShowdownUserId(it.name.value) in bots }

    fun matches(opponentPlayer: Player, youPlayer: Player, gameOutcome: GameOutcome): Boolean = when {
        opponentTeam.isNotEmpty() && !teamMatches(opponentPlayer, opponentTeam) -> false
        opponentSelection.isNotEmpty() && !selectionMatches(opponentPlayer, opponentSelection) -> false
        // either player: e.g. to find the games of a teammate, played with the team
        usernames.isNotEmpty() && usernames.none { it.matches(opponentPlayer.name) || it.matches(youPlayer.name) } -> false
        yourSelection.isNotEmpty() && !selectionMatches(youPlayer, yourSelection) -> false
        this.gameOutcome != null && this.gameOutcome != gameOutcome -> false
        else -> true
    }


    /**
     * Whether a team has the Pokémon. A Mega isn't in the team preview, showing its base form: with an OTS, the Pokémon
     * holding its Mega Stone; without (CTS), the Pokémon that Mega Evolved into it
     */
    private fun teamMatches(player: Player, pokemonFilters: List<PokemonFilter>): Boolean = pokemonFilters.all { filter ->
        // the team preview may hide the form, e.g. Gourgeist for any size
        val inTeam = if (filter.name.isMega) player.hasMegaInTeam(filter.name)
        else player.teamPreview.pokemons.any { it.name.teamPreviewMatches(filter.name) }
        inTeam && (!filter.asLead || leads(player, filter.name))
    }

    /**
     * Whether the Pokémon was brought, even if it wasn't seen in the battle: for a Mega, played and Mega Evolved into it
     * (with its Mega Stone)
     */
    private fun selectionMatches(player: Player, pokemonFilters: List<PokemonFilter>): Boolean = pokemonFilters.all { filter ->
        val selected = if (filter.name.isMega) player.hasSelected(filter.name) && player.hasMegaEvolvedInto(filter.name)
        else player.brought.any { it.cosmeticMatches(filter.name) }
        selected && (!filter.asLead || leads(player, filter.name))
    }

    // a Mega leads as its base form, the one sent in
    private fun leads(player: Player, pokemonName: PokemonName) =
        if (pokemonName.isMega) player.isLead(pokemonName) else player.lead.any { it.cosmeticMatches(pokemonName) }
}

data class PokemonFilter(
    val name: PokemonName,
    val asLead: Boolean
)

package com.tambapps.pokemon.alakastats.domain.model

import com.tambapps.pokemon.PokemonName

// The Pokémon a player brought that never entered the battle: the replay doesn't tell them. The user does, or
// the app when the game was played from it

// for the replays loaded before their pick count was known, and the manual ones
private const val DEFAULT_PICK_COUNT = 4

/** How many Pokémon the player brought, seen or not */
fun ReplayAnalytics.pickCountOf(player: Player): Int {
    val teamSize = player.teamPreview.pokemons.size.takeIf { it > 0 } ?: Int.MAX_VALUE
    return minOf(pickCount ?: DEFAULT_PICK_COUNT, teamSize)
}

/** How many of the Pokémon the player brought are unknown */
fun ReplayAnalytics.missingCountOf(player: Player) = (pickCountOf(player) - player.brought.size).coerceAtLeast(0)

/** Whether all the Pokémon the player brought are known: seen in the battle, or told by the user */
fun ReplayAnalytics.isSelectionComplete(player: Player) = missingCountOf(player) == 0

/**
 * Whether the user can tell which Pokémon they brought weren't seen. Not in a manual replay, whose form has the whole
 * selection, nor when which player is the team's is unknown
 */
fun Teamlytics.canEditUnseen(replay: ReplayAnalytics): Boolean {
    if (replay.isManual || replay.isUnidentified(sdNames) || isInternalMatch(replay)) return false
    val you = getYouPlayer(replay)
    return you.selection.size < replay.pickCountOf(you) && unseenCandidates(replay).isNotEmpty()
}

/**
 * The Pokémon of the team's player that weren't seen in the battle, any of which may have been brought. The team
 * preview may hide the form (e.g. Urshifu), which the team sheet or the team's paste tells
 */
fun Teamlytics.unseenCandidates(replay: ReplayAnalytics): List<PokemonName> {
    val you = getYouPlayer(replay)
    val exactNames = you.ots?.pokemons.orEmpty().map { it.name } +
        pokePaste.pokemons.map { it.name }.filterNot { it.isMega }
    return you.teamPreview.pokemons
        .filterNot { you.hasSelected(it.name) }
        .map { (name) -> (exactNames.find { name.teamPreviewMatches(it) } ?: name).normalized }
}

/** All the Pokémon a player brought in a game, known when it was played from the app */
data class BroughtTeam(val playerName: UserName, val pokemons: List<PokemonName>)

/**
 * The replay with the Pokémon its player brought that weren't seen in it. Unchanged when the player isn't in it, or when
 * the team isn't as many Pokémon as the replay tells were brought: it can't be trusted
 */
fun ReplayAnalytics.withUnseenOf(team: BroughtTeam): ReplayAnalytics = copy(
    players = players.map { player ->
        if (!player.name.matches(team.playerName) || team.pokemons.size != pickCountOf(player)) player
        else player.copy(
            unseen = team.pokemons.filterNot(player::hasSelected)
                .map { it.normalized }
                .take((pickCountOf(player) - player.selection.size).coerceAtLeast(0))
        )
    }
)

/** The replay with the Pokémon the team's player brought that weren't seen in it */
fun Teamlytics.withYourUnseen(replay: ReplayAnalytics, unseen: List<PokemonName>): ReplayAnalytics {
    val youIndex = if (replay.isYouPlayer1(sdNames)) 0 else 1
    return replay.copy(
        players = replay.players.mapIndexed { index, player -> if (index == youIndex) player.copy(unseen = unseen) else player }
    )
}

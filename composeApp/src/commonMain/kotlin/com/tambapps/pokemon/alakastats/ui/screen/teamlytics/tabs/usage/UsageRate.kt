package com.tambapps.pokemon.alakastats.ui.screen.teamlytics.tabs.usage

import com.tambapps.pokemon.PokemonName
import com.tambapps.pokemon.alakastats.domain.model.Player
import com.tambapps.pokemon.alakastats.domain.model.ReplayAnalytics
import com.tambapps.pokemon.alakastats.domain.model.TeamlyticsContext

// for the replays loaded before their pick count was known, and the manual ones
private const val DEFAULT_PICK_COUNT = 4

/**
 * How often a Pokémon is brought.
 *
 * It's computed from the complete games only, the ones in which the player revealed all the Pokémon they brought: in
 * the others, a Pokémon that wasn't seen may have been brought, and counting it as absent would lower the usage of the
 * Pokémon kept in the back. Without any complete game, it's computed from all of them
 *
 * @property broughtCount the number of games the Pokémon was brought in, out of [gameCount]
 * @property gameCount the number of games the rate is computed from
 * @property ignoredCount the number of incomplete games left out
 */
data class UsageRate(val broughtCount: Int, val gameCount: Int, val ignoredCount: Int) {
    val percentage get() = broughtCount * 100 / gameCount
}

/** Whether all the Pokémon the player brought were seen in the replay */
internal fun ReplayAnalytics.isSelectionComplete(player: Player) =
    player.selection.size >= (pickCount ?: DEFAULT_PICK_COUNT)

/**
 * The games the usage rates are computed from, the same for all the Pokémon of the team
 *
 * @property ignoredCount the number of incomplete games left out
 */
internal data class UsageGames(val games: List<ReplayAnalytics>, val ignoredCount: Int)

/** The games to compute the usage rates from, null when no replay counts in the stats */
internal fun TeamlyticsContext.computeUsageGames(replays: List<ReplayAnalytics>): UsageGames? {
    val counted = replays.filter { it.countsInStats }
    if (counted.isEmpty()) return null
    val games = counted.filter { it.isSelectionComplete(it.youPlayer) }.ifEmpty { counted }
    return UsageGames(games, ignoredCount = counted.size - games.size)
}

/** The usage rate of a Pokémon of the team, null when no replay counts in the stats */
internal fun TeamlyticsContext.computeUsageRate(replays: List<ReplayAnalytics>, pokemonName: PokemonName): UsageRate? {
    val (games, ignoredCount) = computeUsageGames(replays) ?: return null
    return UsageRate(
        broughtCount = games.count { it.youPlayer.hasSelected(pokemonName) },
        gameCount = games.size,
        ignoredCount = ignoredCount,
    )
}

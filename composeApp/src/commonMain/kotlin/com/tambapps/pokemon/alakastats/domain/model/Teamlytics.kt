package com.tambapps.pokemon.alakastats.domain.model

import com.tambapps.pokemon.ItemName
import com.tambapps.pokemon.Mechanic
import com.tambapps.pokemon.MoveName
import com.tambapps.pokemon.PokeStats
import com.tambapps.pokemon.PokemonName
import com.tambapps.pokemon.alakastats.ui.model.PokemonFilter
import com.tambapps.pokemon.pokepaste.parser.PokePaste
import kotlin.time.Instant
import kotlin.uuid.Uuid

/**
 * @param showdownId the format's id on Pokémon Showdown, in best of 1, null for none
 */
enum class Format(
    val displayedName: String,
    val allowedMechanics: List<Mechanic>,
    val pokemonLevel: Int? = null,
    val showdownId: String? = null,
) {
    NONE("<none>", Mechanic.entries),
    REGULATION_MC("Regulation M-C", allowedMechanics = listOf(Mechanic.MEGA_EVOLUTION), pokemonLevel = 50, showdownId = "gen9championsvgc2026regmc"),
    REGULATION_MB("Regulation M-B", allowedMechanics = listOf(Mechanic.MEGA_EVOLUTION), pokemonLevel = 50, showdownId = "gen9championsvgc2026regmb"),
    REGULATION_MA("Regulation M-A", allowedMechanics = listOf(Mechanic.MEGA_EVOLUTION), pokemonLevel = 50, showdownId = "gen9championsvgc2026regma");

    /** The format's id on Pokémon Showdown in best of 3, null for none */
    val showdownBo3Id: String? get() = showdownId?.let { "${it}bo3" }

    companion object {
        /**
         * The regulation played now, proposed by default (e.g. for a new team): the Pokédex's. To change with the
         * Pokédex for a new regulation, which StaticFormatDataFileTest checks
         */
        val CURRENT = REGULATION_MC
    }
}

/**
 * Whether a team uses the EVs of the main games, rather than Champions' stat points: only without regulation (e.g. a
 * team of a regulation outside Champions, no longer known, is read without), when an EV is above Champions' maximum
 */
val Teamlytics.usesLegacySystem
    get() = pokePaste.pokemons.any { format.usesLegacySystem(it.evs) }

fun Format.usesLegacySystem(evs: PokeStats) = this == Format.NONE && evs.any { it > 32 }

data class CommonFilters(
    val opponentTeamFilters: List<List<PokemonFilter>>
) {
    val isNotEmpty get() = opponentTeamFilters.isNotEmpty()
}

data class PopularTeam(
    val name: String,
    val pokemons: List<PokemonName>
)

data class FormatData(
    val popularPokemons: List<PokemonName>,
    val commonFilters: CommonFilters,
    val popularTeams: List<PopularTeam>
)

data class Teamlytics(
    val id: Uuid,
    val name: String,
    val pokePaste: PokePaste,
    val replays: List<ReplayAnalytics>,
    val sdNames: List<UserName>,
    val lastUpdatedAt: Instant,
    val data: TeamlyticsData,
    val notes: TeamlyticsNotes?,
    val matchupPlans: List<MatchupPlan>,
    val format: Format,
    /** kept on this device only, never synced to the cloud */
    val localOnly: Boolean = false,
) {
    val winRate get() = computeWinRatePercentage(sdNames, replays)

}

data class MatchupPlan(
    val id: Uuid,
    val name: String,
    val pokePaste: PokePaste?,
    val gamePlans: List<GamePlan>
)

data class GamePlan(
    val description: String,
    val composition: List<PokemonName>?, // the 4 pokemons to bring
    val exampleReplays: List<ReplayAnalytics>
)

data class TeamlyticsNotes(
    val teamNotes: String,
    val pokemonNotes: Map<PokemonName, String>
)

data class TeamlyticsData(
    val pokemonData: Map<PokemonName, PokemonData>
)

data class PokemonData(
    val name: PokemonName,
    val moves: Map<MoveName, PokemonMove>,
    val baseStatsPerForms: Map<PokemonName, PokeStats>,
) {
    fun baseStatsOf(pokemon: PokemonName) = baseStatsPerForms[pokemon.normalized]
    // a paste with the mega form also needs its base form, which the mega switch shows
    fun shouldReload() = !baseStatsPerForms.containsKey(name.normalized)
            || name.isMega && !baseStatsPerForms.containsKey(name.baseNormalized)
}


data class TeamlyticsPreview(
    val id: Uuid,
    val name: String,
    val sdNames: List<String>,
    val pokemons: List<PokemonName>,
    val nbReplays: Int,
    val winrate: Int,
    val lastUpdatedAt: Instant,
    val localOnly: Boolean = false,
    /** the item of each of the [pokemons], in the same order. Empty when not known */
    val items: List<ItemName?> = emptyList(),
)

fun Teamlytics.computeWinRatePercentage() = computeWinRatePercentage(sdNames, replays)

fun computeWinRatePercentage(sdNames: List<UserName>, allReplays: List<ReplayAnalytics>): Int {
    val replays = allReplays.filterNot { it.isInternalMatch(sdNames) }
    if (replays.isEmpty()) return 0
    val nbGames = replays.size
    val wonGames = replays.count { replay -> replay.getGameOutcome(sdNames) == GameOutcome.WIN }
    return wonGames * 100 / nbGames
}
package com.tambapps.pokemon.alakastats.domain.model

import com.tambapps.pokemon.ItemName
import com.tambapps.pokemon.Mechanic
import com.tambapps.pokemon.MoveName
import com.tambapps.pokemon.PokeStats
import com.tambapps.pokemon.PokemonName
import com.tambapps.pokemon.alakastats.ui.model.PokemonFilter
import com.tambapps.pokemon.pokepaste.parser.PokePaste
import kotlinx.serialization.Serializable
import kotlin.jvm.JvmInline
import kotlin.time.Instant
import kotlin.uuid.Uuid

/**
 * A format, by its id: the name it's saved, synced and navigated with (e.g. REGULATION_MC). An id this version of the
 * app doesn't know (a regulation removed, or added by a newer version) is kept as it is, for a team saved with it not
 * to lose it, and is handled like no regulation ([isRegulation] false), shown by its id
 */
@Serializable
@JvmInline
value class Format(val id: String) {

    private val declaration: FormatDeclaration? get() = DECLARATIONS[this]

    /** Whether it's one of the regulations this version of the app knows, with their data (legal Pokémon…) */
    val isRegulation: Boolean get() = declaration != null

    val displayedName: String get() = declaration?.displayedName ?: if (this == NONE) "<none>" else id
    val allowedMechanics: List<Mechanic> get() = declaration?.allowedMechanics ?: Mechanic.entries
    val pokemonLevel: Int? get() = declaration?.pokemonLevel
    /** The format's id on Pokémon Showdown, in best of 1, null for none */
    val showdownId: String? get() = declaration?.showdownId
    /** The format's id on Pokémon Showdown in best of 3, null for none */
    val showdownBo3Id: String? get() = showdownId?.let { "${it}bo3" }

    override fun toString() = id

    companion object {
        val NONE = Format("NONE")
        val REGULATION_MC = Format("REGULATION_MC")
        val REGULATION_MB = Format("REGULATION_MB")
        val REGULATION_MA = Format("REGULATION_MA")

        /** The formats that can be chosen, in the order they're proposed */
        val entries: List<Format> = listOf(NONE, REGULATION_MC, REGULATION_MB, REGULATION_MA)

        /**
         * The regulation played now, proposed by default (e.g. for a new team): the Pokédex's. To change with the
         * Pokédex for a new regulation, which StaticFormatDataFileTest checks
         */
        val CURRENT = REGULATION_MC

        /** The format saved as [id], none for a missing one. An unknown id is kept */
        fun of(id: String?): Format = id?.takeIf { it.isNotBlank() }?.let(::Format) ?: NONE
    }
}

private class FormatDeclaration(
    val displayedName: String,
    val allowedMechanics: List<Mechanic>,
    val pokemonLevel: Int?,
    val showdownId: String?,
)

private val DECLARATIONS: Map<Format, FormatDeclaration> = mapOf(
    Format.REGULATION_MC to FormatDeclaration("Regulation M-C", listOf(Mechanic.MEGA_EVOLUTION), 50, "gen9championsvgc2026regmc"),
    Format.REGULATION_MB to FormatDeclaration("Regulation M-B", listOf(Mechanic.MEGA_EVOLUTION), 50, "gen9championsvgc2026regmb"),
    Format.REGULATION_MA to FormatDeclaration("Regulation M-A", listOf(Mechanic.MEGA_EVOLUTION), 50, "gen9championsvgc2026regma"),
)

/**
 * Whether a team uses the EVs of the main games, rather than Champions' stat points: only without a known regulation
 * (e.g. a team of a regulation outside Champions, no longer known), when an EV is above Champions' maximum
 */
val Teamlytics.usesLegacySystem
    get() = pokePaste.pokemons.any { format.usesLegacySystem(it.evs) }

fun Format.usesLegacySystem(evs: PokeStats) = !isRegulation && evs.any { it > 32 }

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
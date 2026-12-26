package com.tambapps.pokemon.alakastats.domain.model

import com.tambapps.pokemon.ItemName
import com.tambapps.pokemon.Mechanic
import com.tambapps.pokemon.MoveName
import com.tambapps.pokemon.PokeStats
import com.tambapps.pokemon.PokemonName
import com.tambapps.pokemon.pokepaste.parser.PokePaste
import kotlinx.serialization.Serializable
import kotlin.jvm.JvmInline
import kotlin.time.Instant
import kotlin.uuid.Uuid

/**
 * A format, by its id: the name it's saved, synced and navigated with (e.g. REGULATION_MC). The regulations are data,
 * declared in files/formats/index.json and held by [FormatRegistry]. An id the app doesn't know (a regulation removed,
 * or one it can't handle) is kept as it is, for a team saved with it not to lose it, and is handled like no regulation
 * ([isRegulation] false), shown by its id
 */
@Serializable
@JvmInline
value class Format(val id: String) {

    private val declaration: FormatDeclaration? get() = FormatRegistry.declaration(this)

    /** Whether it's one of the regulations the app knows, with their data (legal Pokémon…) */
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

        /** The formats that can be chosen, in the order they're proposed: none, then the regulations */
        val entries: List<Format> get() = listOf(NONE) + FormatRegistry.regulations

        /**
         * The regulation played now, proposed by default (e.g. for a new team): the Pokédex's, which PokedexFileTest
         * checks
         */
        val CURRENT: Format get() = FormatRegistry.current

        /** The format saved as [id], none for a missing one. An unknown id is kept */
        fun of(id: String?): Format = id?.takeIf { it.isNotBlank() }?.let(::Format) ?: NONE
    }
}

/**
 * Whether a team uses the EVs of the main games, rather than Champions' stat points: only without a known regulation
 * (e.g. a team of a regulation outside Champions, no longer known), when an EV is above Champions' maximum
 */
val Teamlytics.usesLegacySystem
    get() = pokePaste.pokemons.any { format.usesLegacySystem(it.evs) }

fun Format.usesLegacySystem(evs: PokeStats) = !isRegulation && evs.any { it > 32 }

/**
 * A team often played in a format: proposed as the opponent's team of a manual replay, and as a filter on the
 * opponent's team
 */
data class PopularTeam(
    val name: String,
    val pokemons: List<PokemonName>
)

data class FormatData(
    val popularPokemons: List<PokemonName>,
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

/**
 * The winrate over the games that count in the stats: neither the internal matches, nor the games without a known
 * outcome (a tie, an unidentified replay), which would count as not won
 */
fun computeWinRatePercentage(sdNames: List<UserName>, allReplays: List<ReplayAnalytics>): Int {
    val outcomes = allReplays.filterNot { it.isInternalMatch(sdNames) }
        .map { it.getGameOutcome(sdNames) }
        .filter { it != GameOutcome.UNKNOWN }
    if (outcomes.isEmpty()) return 0
    return outcomes.count { it == GameOutcome.WIN } * 100 / outcomes.size
}
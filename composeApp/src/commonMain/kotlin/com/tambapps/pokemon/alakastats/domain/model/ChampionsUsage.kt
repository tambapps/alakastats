package com.tambapps.pokemon.alakastats.domain.model

import com.tambapps.pokemon.PokeStats
import kotlin.time.Instant

/** The places gained or lost since an earlier ranking */
sealed interface RankChange {
    data object Unknown : RankChange

    data object New : RankChange

    /** [places] is positive when going up */
    data class Moved(val places: Int) : RankChange
}

data class UsageRanking(
    val season: String?,
    val capturedAt: Instant,
    val pokemons: List<RankedPokemon>,
)

data class RankedPokemon(
    val rank: Int,
    val id: String,
    val name: String,
    val dayChange: RankChange,
    val weekChange: RankChange,
    val mega: UsualMega?,
)

/** The Mega a Pokémon usually runs, [percent] being the share of that Pokémon holding the stone */
data class UsualMega(val name: String, val percent: Double?)

/**
 * How a Pokémon is played on the ladder. Every percentage is a share of that Pokémon's appearances:
 * the API doesn't tell on how many teams it is.
 */
data class PokemonUsage(
    val id: String,
    val name: String,
    val rank: Int,
    val dayChange: RankChange,
    val season: String?,
    val capturedAt: Instant,
    val moves: List<UsageShare>,
    val items: List<UsageShare>,
    val abilities: List<UsageShare>,
    val natures: List<UsageShare>,
    // the natures aren't those of the spreads: the game doesn't tell which go together
    val spreads: List<SpreadShare>,
    val teammates: List<String>,
    val beats: List<UsageMatchup>,
    val beatsWith: List<UsageShare>,
    val losesTo: List<UsageMatchup>,
    val beatenBy: List<UsageShare>,
)

data class UsageShare(val name: String, val percent: Double?)

data class SpreadShare(val statPoints: PokeStats, val percent: Double?)

data class UsageMatchup(val name: String, val times: Int?)

private val NOT_IN_USAGE_ID = Regex("[^a-z0-9]+")

// MetaRoll names Pokémon without them, e.g. Farfetchd
private val APOSTROPHES = Regex("['’]")

// the Pokémon MetaRoll only has under the name of one of their cosmetic forms
private val USAGE_ID_BY_SPECIES_ID = mapOf("maushold" to "maushold-four")

/** The id of a Pokémon in MetaRoll's API: its name, with a hyphen in place of what isn't a letter or a digit */
fun usageIdOf(name: String): String =
    name.lowercase().replace(APOSTROPHES, "").replace(NOT_IN_USAGE_ID, "-").trim('-')

/** The id in MetaRoll's API of a Pokémon of the Pokédex. A Mega's is the one of the Pokémon mega evolving */
fun usageIdOf(species: PokedexSpecies): String =
    USAGE_ID_BY_SPECIES_ID[species.id] ?: usageIdOf(species.megaOf?.value ?: species.name.en)

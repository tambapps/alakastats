package com.tambapps.pokemon.alakastats.infrastructure.repository.storage.entity

import kotlinx.serialization.Serializable

/** Stands for a rank missing from a response: it's unknown, when null tells the Pokémon wasn't ranked */
const val UNKNOWN_RANK = -1

/**
 * The usage ranking of MetaRoll's API (https://metaroll.app/api/v1/docs), with only what the app shows
 */
@Serializable
data class MetaRollRankingEntity(
    val season: String? = null,
    val capturedAt: String,
    val entries: List<MetaRollRankedPokemonEntity> = emptyList(),
)

/**
 * @property previousRank the rank a day before, null for a new arrival, [UNKNOWN_RANK] if not given
 * @property weekRank the rank a week before, the same way. Not documented by the API
 * @property forme the Mega it usually runs (e.g. Froslass-Mega). Not documented by the API
 */
@Serializable
data class MetaRollRankedPokemonEntity(
    val rank: Int,
    val id: String,
    val name: String,
    val previousRank: Int? = UNKNOWN_RANK,
    val weekRank: Int? = UNKNOWN_RANK,
    val forme: String? = null,
)

@Serializable
data class MetaRollMegasEntity(val entries: List<MetaRollMegaEntity> = emptyList())

/**
 * @property id the id of the Pokémon, not of its Mega
 * @property percent the share of that Pokémon holding the stone
 */
@Serializable
data class MetaRollMegaEntity(val id: String, val forme: String, val percent: Double? = null)

@Serializable
data class MetaRollUsageEntity(
    val season: String? = null,
    val capturedAt: String,
    val entry: MetaRollPokemonEntity,
)

@Serializable
data class MetaRollPokemonEntity(
    val id: String,
    val name: String,
    val rank: Int,
    val previousRank: Int? = UNKNOWN_RANK,
    val moves: List<MetaRollShareEntity> = emptyList(),
    val items: List<MetaRollShareEntity> = emptyList(),
    val abilities: List<MetaRollShareEntity> = emptyList(),
    val natures: List<MetaRollShareEntity> = emptyList(),
    val spreads: List<MetaRollSpreadEntity> = emptyList(),
    val teammates: List<MetaRollShareEntity> = emptyList(),
    val matchups: MetaRollMatchupsEntity? = null,
)

@Serializable
data class MetaRollShareEntity(val name: String, val percent: Double? = null)

@Serializable
data class MetaRollSpreadEntity(val statPoints: MetaRollStatPointsEntity, val percent: Double? = null)

@Serializable
data class MetaRollStatPointsEntity(
    val hp: Int = 0,
    val atk: Int = 0,
    val def: Int = 0,
    val spa: Int = 0,
    val spd: Int = 0,
    val spe: Int = 0,
)

/**
 * @property beatsGames the figures of [beats], at the same indices
 * @property losesToGames the figures of [losesTo], at the same indices
 */
@Serializable
data class MetaRollMatchupsEntity(
    val beats: List<String> = emptyList(),
    val beatsWith: List<MetaRollShareEntity> = emptyList(),
    val losesTo: List<String> = emptyList(),
    val beatenBy: List<MetaRollShareEntity> = emptyList(),
    val beatsGames: List<Int?>? = null,
    val losesToGames: List<Int?>? = null,
)

/**
 * A usage ranking kept on the device
 *
 * @property fetchedAt when it was downloaded, in epoch milliseconds
 * @property maxAgeSeconds how long the API asks to keep it before downloading it again
 */
@Serializable
data class UsageRankingCacheEntity(
    val fetchedAt: Long,
    val maxAgeSeconds: Long,
    val ranking: MetaRollRankingEntity,
    val megas: List<MetaRollMegaEntity> = emptyList(),
)

/** The usage of a Pokémon kept on the device */
@Serializable
data class PokemonUsageCacheEntity(
    val fetchedAt: Long,
    val maxAgeSeconds: Long,
    val usage: MetaRollUsageEntity,
)

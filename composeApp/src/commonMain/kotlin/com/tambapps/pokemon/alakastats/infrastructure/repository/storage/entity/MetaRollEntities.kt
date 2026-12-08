package com.tambapps.pokemon.alakastats.infrastructure.repository.storage.entity

import kotlinx.serialization.Serializable

/**
 * A trainer ladder of MetaRoll's API (https://metaroll.app/api/v1/docs), with only what the app shows: the rest (e.g.
 * the rating history) is ignored when decoding
 */
@Serializable
data class MetaRollLadderEntity(
    val season: String? = null,
    val capturedAt: String,
    val comparedTo: String? = null,
    val entries: List<MetaRollTrainerEntity> = emptyList(),
)

@Serializable
data class MetaRollTrainerEntity(
    val rank: Int,
    val previousRank: Int? = null,
    val id: String,
    val name: String,
    val rating: Double,
    val wins: Int = 0,
    val losses: Int = 0,
    val draws: Int = 0,
    val battles: Int? = null,
    val winRate: Double? = null,
    val country: MetaRollPlaceEntity? = null,
    val language: MetaRollPlaceEntity? = null,
)

/**
 * A country or a language. The code isn't kept: several codes are named Other
 *
 * @property iso the ISO 3166-1 alpha-2 code of the country (of its flag for a language), null for Other
 */
@Serializable
data class MetaRollPlaceEntity(val name: String, val iso: String? = null)

/**
 * A ladder kept on the device
 *
 * @property fetchedAt when it was downloaded, in epoch milliseconds
 * @property maxAgeSeconds how long the API asks to keep it before downloading it again
 */
@Serializable
data class TrainerLadderCacheEntity(
    val fetchedAt: Long,
    val maxAgeSeconds: Long,
    val ladder: MetaRollLadderEntity,
)

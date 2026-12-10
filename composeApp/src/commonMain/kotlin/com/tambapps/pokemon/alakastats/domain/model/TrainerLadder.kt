package com.tambapps.pokemon.alakastats.domain.model

import kotlin.time.Instant

/**
 * The in-game ranked ladders of Pokémon Champions, as MetaRoll publishes them
 *
 * @property path where MetaRoll publishes it, relative to its API
 */
enum class LadderFormat(val id: String, val displayedName: String, val path: String) {
    DOUBLES("doubles", "Doubles", "ladder.json"),
    SINGLES("singles", "Singles", "singles/ladder.json"),
}

/**
 * The top trainers of a ladder
 *
 * @property season e.g. M-9, null if not given
 * @property capturedAt when MetaRoll read it from the game
 */
data class TrainerLadder(
    val format: LadderFormat,
    val season: String?,
    val capturedAt: Instant,
    val trainers: List<LadderTrainer>,
)

/**
 * @property id the trainer's id: names aren't unique
 * @property rating already divided by 1000, e.g. 2098.709
 * @property games the games played this season, draws included
 * @property winRate a percentage, null without games
 * @property country e.g. Japan, or Other for the regions the game doesn't name
 * @property countryIso the country's ISO 3166-1 alpha-2 code, e.g. jp, null for Other
 */
data class LadderTrainer(
    val rank: Int,
    val id: String,
    val name: String,
    val rating: Double,
    val wins: Int,
    val losses: Int,
    val draws: Int,
    val games: Int,
    val winRate: Double?,
    val country: String?,
    val countryIso: String?,
    val language: String?,
)

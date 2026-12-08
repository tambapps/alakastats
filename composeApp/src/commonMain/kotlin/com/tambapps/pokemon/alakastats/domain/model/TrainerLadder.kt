package com.tambapps.pokemon.alakastats.domain.model

import kotlin.time.Duration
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
 * @property comparedTo the reading the trainers' previous ranks come from, null when there was none (e.g. at the
 * start of a season)
 */
data class TrainerLadder(
    val format: LadderFormat,
    val season: String?,
    val capturedAt: Instant,
    val comparedTo: Instant?,
    val trainers: List<LadderTrainer>,
)

/**
 * @property id the trainer's id: names aren't unique
 * @property previousRank null when the trainer wasn't in the previous reading, or when there was none
 * @property rating already divided by 1000, e.g. 2098.709
 * @property games the games played this season, draws included
 * @property winRate a percentage, null without games
 * @property country e.g. Japan, or Other for the regions the game doesn't name
 * @property countryIso the country's ISO 3166-1 alpha-2 code, e.g. jp, null for Other
 */
data class LadderTrainer(
    val rank: Int,
    val previousRank: Int?,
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

/**
 * A ladder as stored on the device
 *
 * @property fetchedAt when it was downloaded
 * @property maxAge how long the API asks to keep it before downloading it again
 */
data class CachedTrainerLadder(
    val ladder: TrainerLadder,
    val fetchedAt: Instant,
    val maxAge: Duration,
) {
    fun isFresh(now: Instant) = now - fetchedAt < maxAge
}

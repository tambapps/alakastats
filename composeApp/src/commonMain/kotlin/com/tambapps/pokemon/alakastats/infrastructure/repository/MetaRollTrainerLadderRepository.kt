package com.tambapps.pokemon.alakastats.infrastructure.repository

import arrow.core.Either
import com.tambapps.pokemon.alakastats.domain.error.LoadTrainerLadderError
import com.tambapps.pokemon.alakastats.domain.model.Cached
import com.tambapps.pokemon.alakastats.domain.model.LadderFormat
import com.tambapps.pokemon.alakastats.domain.model.LadderTrainer
import com.tambapps.pokemon.alakastats.domain.model.TrainerLadder
import com.tambapps.pokemon.alakastats.domain.repository.TrainerLadderRepository
import com.tambapps.pokemon.alakastats.infrastructure.repository.storage.entity.MetaRollLadderEntity
import com.tambapps.pokemon.alakastats.infrastructure.repository.storage.entity.TrainerLadderCacheEntity
import io.github.xxfast.kstore.KStore
import io.ktor.client.HttpClient
import kotlinx.serialization.json.Json
import kotlin.time.Clock
import kotlin.time.Instant

/**
 * The ladders of MetaRoll's API. The last one downloaded is kept on the device, for the ladder to show at once, and
 * when the API can't be reached
 *
 * @param store where a format's ladder is kept
 */
class MetaRollTrainerLadderRepository(
    httpClient: HttpClient,
    json: Json,
    store: (LadderFormat) -> KStore<TrainerLadderCacheEntity>,
    clock: Clock = Clock.System,
) : TrainerLadderRepository {

    private val api = MetaRollApi(httpClient, json, clock)
    private val cache = MetaRollCache<LadderFormat, TrainerLadderCacheEntity, TrainerLadder>(
        store = store,
        toDomain = { format, entity -> cachedOf(entity.ladder.toDomain(format), entity.fetchedAt, entity.maxAgeSeconds) },
    )

    override suspend fun cached(format: LadderFormat): Cached<TrainerLadder>? = cache.get(format)

    override suspend fun fetch(format: LadderFormat): Either<LoadTrainerLadderError, Cached<TrainerLadder>> =
        Either.catch {
            val response = api.get(format.path, MetaRollLadderEntity.serializer())
            cache.set(
                format,
                TrainerLadderCacheEntity(
                    fetchedAt = response.fetchedAt.toEpochMilliseconds(),
                    maxAgeSeconds = response.maxAge.inWholeSeconds,
                    ladder = response.body,
                ),
            )
        }.mapLeft {
            // Either.catch rethrows cancellations
            LoadTrainerLadderError("Couldn't fetch the ladder: ${it.message}", it)
        }
}

private fun MetaRollLadderEntity.toDomain(format: LadderFormat) = TrainerLadder(
    format = format,
    season = season,
    capturedAt = Instant.parse(capturedAt),
    trainers = entries.map {
        LadderTrainer(
            rank = it.rank,
            id = it.id,
            name = it.name,
            rating = it.rating,
            wins = it.wins,
            losses = it.losses,
            draws = it.draws,
            games = it.battles ?: (it.wins + it.losses + it.draws),
            winRate = it.winRate,
            country = it.country?.name,
            countryIso = it.country?.iso,
            language = it.language?.name,
        )
    }.sortedBy { it.rank },
)

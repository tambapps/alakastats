package com.tambapps.pokemon.alakastats.infrastructure.repository

import arrow.core.Either
import com.tambapps.pokemon.alakastats.domain.error.LoadTrainerLadderError
import com.tambapps.pokemon.alakastats.domain.model.CachedTrainerLadder
import com.tambapps.pokemon.alakastats.domain.model.LadderFormat
import com.tambapps.pokemon.alakastats.domain.model.LadderTrainer
import com.tambapps.pokemon.alakastats.domain.model.TrainerLadder
import com.tambapps.pokemon.alakastats.domain.repository.TrainerLadderRepository
import com.tambapps.pokemon.alakastats.infrastructure.repository.storage.entity.MetaRollLadderEntity
import com.tambapps.pokemon.alakastats.infrastructure.repository.storage.entity.TrainerLadderCacheEntity
import io.github.xxfast.kstore.KStore
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpHeaders
import io.ktor.http.isSuccess
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.Json
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

const val METAROLL_URL = "https://metaroll.app"
private const val METAROLL_API_URL = "$METAROLL_URL/api/v1"

/** What MetaRoll's API asks for when a response doesn't say: it's served from a home connection */
private val DEFAULT_MAX_AGE = 300.seconds

private val MAX_AGE = Regex("""max-age=(\d+)""")

/**
 * The ladders of MetaRoll's API. The last one downloaded is kept on the device, for the ladder to show at once, and
 * when the API can't be reached
 *
 * @param store where a format's ladder is kept
 */
class MetaRollTrainerLadderRepository(
    private val httpClient: HttpClient,
    private val json: Json,
    private val store: (LadderFormat) -> KStore<TrainerLadderCacheEntity>,
    private val clock: Clock = Clock.System,
) : TrainerLadderRepository {

    // not to read the stored ladders again when switching between them
    private val inMemory = mutableMapOf<LadderFormat, CachedTrainerLadder>()

    override suspend fun cached(format: LadderFormat): CachedTrainerLadder? {
        inMemory[format]?.let { return it }
        val entity = try {
            store(format).get()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // e.g. stored by a version of the app it changed since: downloaded again
            null
        }
        return entity?.let { runCatching { it.toDomain(format) }.getOrNull() }
            ?.also { inMemory[format] = it }
    }

    override suspend fun fetch(format: LadderFormat): Either<LoadTrainerLadderError, CachedTrainerLadder> =
        Either.catch {
            val response = httpClient.get("$METAROLL_API_URL/${format.path}")
            check(response.status.isSuccess()) { "got status ${response.status}" }
            val maxAge = response.headers[HttpHeaders.CacheControl]
                ?.let { MAX_AGE.find(it)?.groupValues?.get(1)?.toLongOrNull() }
                ?.seconds
                ?: DEFAULT_MAX_AGE
            val entity = TrainerLadderCacheEntity(
                fetchedAt = clock.now().toEpochMilliseconds(),
                maxAgeSeconds = maxAge.inWholeSeconds,
                ladder = json.decodeFromString<MetaRollLadderEntity>(response.bodyAsText()),
            )
            val cached = entity.toDomain(format)
            inMemory[format] = cached
            try {
                store(format).set(entity)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // not kept on the device, but still shown
            }
            cached
        }.mapLeft {
            // Either.catch rethrows cancellations
            LoadTrainerLadderError("Couldn't fetch the ladder: ${it.message}", it)
        }
}

private fun TrainerLadderCacheEntity.toDomain(format: LadderFormat) = CachedTrainerLadder(
    ladder = TrainerLadder(
        format = format,
        season = ladder.season,
        capturedAt = Instant.parse(ladder.capturedAt),
        comparedTo = ladder.comparedTo?.let(Instant::parse),
        trainers = ladder.entries.map {
            LadderTrainer(
                rank = it.rank,
                previousRank = it.previousRank,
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
    ),
    fetchedAt = Instant.fromEpochMilliseconds(fetchedAt),
    maxAge = maxAgeSeconds.seconds.coerceAtLeast(Duration.ZERO),
)

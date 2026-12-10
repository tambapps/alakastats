package com.tambapps.pokemon.alakastats.infrastructure.repository

import arrow.core.Either
import com.tambapps.pokemon.PokeStats
import com.tambapps.pokemon.alakastats.domain.error.LoadChampionsUsageError
import com.tambapps.pokemon.alakastats.domain.model.Cached
import com.tambapps.pokemon.alakastats.domain.model.PokemonUsage
import com.tambapps.pokemon.alakastats.domain.model.RankChange
import com.tambapps.pokemon.alakastats.domain.model.RankedPokemon
import com.tambapps.pokemon.alakastats.domain.model.SpreadShare
import com.tambapps.pokemon.alakastats.domain.model.UsageMatchup
import com.tambapps.pokemon.alakastats.domain.model.UsageRanking
import com.tambapps.pokemon.alakastats.domain.model.UsageShare
import com.tambapps.pokemon.alakastats.domain.model.UsualMega
import com.tambapps.pokemon.alakastats.domain.model.usageIdOf
import com.tambapps.pokemon.alakastats.domain.repository.ChampionsUsageRepository
import com.tambapps.pokemon.alakastats.infrastructure.repository.storage.entity.MetaRollMegaEntity
import com.tambapps.pokemon.alakastats.infrastructure.repository.storage.entity.MetaRollMegasEntity
import com.tambapps.pokemon.alakastats.infrastructure.repository.storage.entity.MetaRollRankedPokemonEntity
import com.tambapps.pokemon.alakastats.infrastructure.repository.storage.entity.MetaRollRankingEntity
import com.tambapps.pokemon.alakastats.infrastructure.repository.storage.entity.MetaRollShareEntity
import com.tambapps.pokemon.alakastats.infrastructure.repository.storage.entity.MetaRollStatPointsEntity
import com.tambapps.pokemon.alakastats.infrastructure.repository.storage.entity.MetaRollUsageEntity
import com.tambapps.pokemon.alakastats.infrastructure.repository.storage.entity.PokemonUsageCacheEntity
import com.tambapps.pokemon.alakastats.infrastructure.repository.storage.entity.UNKNOWN_RANK
import com.tambapps.pokemon.alakastats.infrastructure.repository.storage.entity.UsageRankingCacheEntity
import io.github.xxfast.kstore.KStore
import io.ktor.client.HttpClient
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.serialization.json.Json
import kotlin.time.Clock
import kotlin.time.Instant

// below, the Mega isn't one the Pokémon usually runs
private const val USUAL_MEGA_PERCENT = 50.0

/**
 * The usage of the Pokémon on Champions' doubles ladder, from MetaRoll's API. What was downloaded last is kept on the
 * device, for the screens to show at once, and when the API can't be reached
 *
 * @param rankingStore where the ranking is kept
 * @param pokemonStore where the usage of the Pokémon of an id is kept
 */
class MetaRollChampionsUsageRepository(
    httpClient: HttpClient,
    json: Json,
    rankingStore: () -> KStore<UsageRankingCacheEntity>,
    pokemonStore: (String) -> KStore<PokemonUsageCacheEntity>,
    clock: Clock = Clock.System,
) : ChampionsUsageRepository {

    private val api = MetaRollApi(httpClient, json, clock)
    private val rankingCache = MetaRollCache<Unit, UsageRankingCacheEntity, UsageRanking>(
        store = { rankingStore() },
        toDomain = { _, entity -> cachedOf(rankingOf(entity.ranking, entity.megas), entity.fetchedAt, entity.maxAgeSeconds) },
    )
    private val pokemonCache = MetaRollCache<String, PokemonUsageCacheEntity, PokemonUsage>(
        store = pokemonStore,
        toDomain = { _, entity -> cachedOf(entity.usage.toDomain(), entity.fetchedAt, entity.maxAgeSeconds) },
    )

    override suspend fun cachedRanking(): Cached<UsageRanking>? = rankingCache.get(Unit)

    override suspend fun fetchRanking(): Either<LoadChampionsUsageError, Cached<UsageRanking>> = Either.catch {
        coroutineScope {
            val megas = async { fetchMegas() }
            val response = api.get("ranking.json", MetaRollRankingEntity.serializer())
            rankingCache.set(
                Unit,
                UsageRankingCacheEntity(
                    fetchedAt = response.fetchedAt.toEpochMilliseconds(),
                    maxAgeSeconds = response.maxAge.inWholeSeconds,
                    ranking = response.body,
                    megas = megas.await(),
                ),
            )
        }
    }.mapLeft { LoadChampionsUsageError("Couldn't fetch the usage: ${it.message}", it) }

    // not documented by the API: the ranking does without
    private suspend fun fetchMegas(): List<MetaRollMegaEntity> = try {
        api.get("megas.json", MetaRollMegasEntity.serializer()).body.entries
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        emptyList()
    }

    override suspend fun cachedPokemon(id: String): Cached<PokemonUsage>? = pokemonCache.get(usageIdOf(id))

    override suspend fun fetchPokemon(id: String): Either<LoadChampionsUsageError, Cached<PokemonUsage>> = Either.catch {
        val usageId = usageIdOf(id)
        val response = api.get("pokemon/$usageId.json", MetaRollUsageEntity.serializer())
        pokemonCache.set(
            usageId,
            PokemonUsageCacheEntity(
                fetchedAt = response.fetchedAt.toEpochMilliseconds(),
                maxAgeSeconds = response.maxAge.inWholeSeconds,
                usage = response.body,
            ),
        )
    }.mapLeft {
        val isUnknown = (it as? MetaRollStatusException)?.status == HttpStatusCode.NotFound
        LoadChampionsUsageError(
            if (isUnknown) "This Pokémon isn't in the usage ranking" else "Couldn't fetch the usage: ${it.message}",
            it,
        )
    }
}

private fun rankingOf(ranking: MetaRollRankingEntity, megas: List<MetaRollMegaEntity>): UsageRanking {
    val megasById = megas.groupBy { it.id }
    return UsageRanking(
        season = ranking.season,
        capturedAt = Instant.parse(ranking.capturedAt),
        pokemons = ranking.entries.map {
            RankedPokemon(
                rank = it.rank,
                id = it.id,
                name = it.name,
                dayChange = rankChange(it.previousRank, it.rank),
                weekChange = rankChange(it.weekRank, it.rank),
                mega = usualMega(it, megasById[it.id].orEmpty()),
            )
        }.sortedBy { it.rank },
    )
}

private fun usualMega(pokemon: MetaRollRankedPokemonEntity, megas: List<MetaRollMegaEntity>): UsualMega? {
    if (megas.isEmpty()) return pokemon.forme?.let { UsualMega(it, percent = null) }
    val mostHeld = megas.maxBy { it.percent ?: 0.0 }
    return UsualMega(mostHeld.forme, mostHeld.percent)
        .takeIf { mostHeld.forme == pokemon.forme || (mostHeld.percent ?: 0.0) >= USUAL_MEGA_PERCENT }
}

private fun rankChange(previousRank: Int?, rank: Int): RankChange = when (previousRank) {
    null -> RankChange.New
    UNKNOWN_RANK -> RankChange.Unknown
    else -> RankChange.Moved(previousRank - rank)
}

private fun MetaRollUsageEntity.toDomain(): PokemonUsage {
    val matchups = entry.matchups
    return PokemonUsage(
        id = entry.id,
        name = entry.name,
        rank = entry.rank,
        dayChange = rankChange(entry.previousRank, entry.rank),
        season = season,
        capturedAt = Instant.parse(capturedAt),
        moves = entry.moves.toDomain(),
        items = entry.items.toDomain(),
        abilities = entry.abilities.toDomain(),
        natures = entry.natures.toDomain(),
        spreads = entry.spreads.map { SpreadShare(it.statPoints.toPokeStats(), it.percent) },
        teammates = entry.teammates.map { it.name },
        beats = matchupsOf(matchups?.beats, matchups?.beatsGames),
        beatsWith = matchups?.beatsWith.orEmpty().toDomain(),
        losesTo = matchupsOf(matchups?.losesTo, matchups?.losesToGames),
        beatenBy = matchups?.beatenBy.orEmpty().toDomain(),
    )
}

private fun matchupsOf(names: List<String>?, times: List<Int?>?): List<UsageMatchup> =
    names.orEmpty().mapIndexed { index, name -> UsageMatchup(name, times?.getOrNull(index)) }

private fun List<MetaRollShareEntity>.toDomain() = map { UsageShare(it.name, it.percent) }

private fun MetaRollStatPointsEntity.toPokeStats() = PokeStats(
    hp = hp,
    attack = atk,
    defense = def,
    specialAttack = spa,
    specialDefense = spd,
    speed = spe,
)

package com.tambapps.pokemon.alakastats.infrastructure.repository

import com.tambapps.pokemon.ItemName
import com.tambapps.pokemon.PokemonName
import com.tambapps.pokemon.alakastats.domain.model.BestOf
import com.tambapps.pokemon.alakastats.domain.model.ShowdownReplayPlayer
import com.tambapps.pokemon.alakastats.domain.model.ShowdownReplayStorage
import com.tambapps.pokemon.alakastats.domain.model.ShowdownReplaySummary
import com.tambapps.pokemon.alakastats.domain.model.UserName
import com.tambapps.pokemon.alakastats.domain.repository.ShowdownReplayRepository
import com.tambapps.pokemon.alakastats.infrastructure.repository.storage.entity.BestOfEntity
import com.tambapps.pokemon.alakastats.infrastructure.repository.storage.entity.ShowdownReplayPlayerEntity
import com.tambapps.pokemon.alakastats.infrastructure.repository.storage.entity.ShowdownReplaySummaryEntity
import io.github.xxfast.kstore.DefaultJson
import io.github.xxfast.kstore.KStore
import io.github.xxfast.kstore.extensions.getOrEmpty
import kotlinx.coroutines.sync.Mutex
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.coroutines.sync.withLock

private const val SECONDS_PER_DAY = 86_400L

/**
 * The Showdown ids of the formats whose replays could be saved before [KStoreShowdownReplayRepository] listed the
 * formats having replays: the ones the app had, removed ones included (Reg F, H and I)
 */
internal val SHOWDOWN_FORMAT_IDS_BEFORE_INDEX: List<String> = listOf(
    "gen9championsvgc2026regmc",
    "gen9championsvgc2026regmb",
    "gen9championsvgc2026regma",
    "gen9vgc2025regi",
    "gen9vgc2026regf",
    "gen9vgc2025regh",
).flatMap { listOf(it, "${it}bo3") }

/**
 * Saves the replays of each format by day of upload (UTC), each day in its own store: a save only rewrites the days it
 * adds replays to, and the oldest days can be deleted on their own
 *
 * @param daysStore for each format, the days having replays, as days since the epoch
 * @param dayStore the replays of a format uploaded a day
 * @param formatsStore the formats having replays, whatever the formats the app knows
 * @param formatIdsBeforeIndex the formats that could have replays before [formatsStore] existed: it starts with the
 * ones of them having replays
 */
class KStoreShowdownReplayRepository(
    private val daysStore: (formatId: String) -> KStore<List<Long>>,
    private val dayStore: (formatId: String, day: Long) -> KStore<List<ShowdownReplaySummaryEntity>>,
    private val formatsStore: KStore<List<String>>,
    private val formatIdsBeforeIndex: List<String> = SHOWDOWN_FORMAT_IDS_BEFORE_INDEX,
) : ShowdownReplayRepository {

    // the saves read and rewrite the stores
    private val mutex = Mutex()

    override suspend fun formatIds(): List<String> = mutex.withLock { indexedFormatIds() }

    /** To call holding the [mutex] */
    private suspend fun indexedFormatIds(): List<String> {
        formatsStore.get()?.let { return it }
        val formatIds = formatIdsBeforeIndex.filter { daysStore(it).getOrEmpty().isNotEmpty() }
        formatsStore.set(formatIds)
        return formatIds
    }

    /** To call holding the [mutex] */
    private suspend fun unindex(formatId: String) {
        val formatIds = indexedFormatIds()
        if (formatId in formatIds) formatsStore.set(formatIds - formatId)
    }

    override suspend fun list(formatId: String): List<ShowdownReplaySummary> = mutex.withLock {
        daysStore(formatId).getOrEmpty()
            .flatMap { day -> dayStore(formatId, day).getOrEmpty() }
            .map { it.toDomain(formatId) }
    }

    override suspend fun save(formatId: String, replays: List<ShowdownReplaySummary>) = mutex.withLock {
        val replaysByDay = replays.groupBy { it.uploadTime / SECONDS_PER_DAY }
        for ((day, dayReplays) in replaysByDay) {
            val ids = dayReplays.mapTo(mutableSetOf()) { it.id }
            dayStore(formatId, day).update { saved ->
                saved.orEmpty().filter { it.id !in ids } + dayReplays.map { it.toEntity() }
            }
        }
        // the days after their replays: a day is never listed without its store
        daysStore(formatId).update { days -> (days.orEmpty() + replaysByDay.keys).distinct().sorted() }
        // and the format after its days, for the same reason
        val formatIds = indexedFormatIds()
        if (replaysByDay.isNotEmpty() && formatId !in formatIds) formatsStore.set(formatIds + formatId)
        Unit
    }

    override suspend fun delete(formatId: String, replays: List<ShowdownReplaySummary>) = mutex.withLock {
        val emptiedDays = mutableSetOf<Long>()
        for ((day, dayReplays) in replays.groupBy { it.uploadTime / SECONDS_PER_DAY }) {
            val ids = dayReplays.mapTo(mutableSetOf()) { it.id }
            val store = dayStore(formatId, day)
            val left = store.getOrEmpty().filter { it.id !in ids }
            if (left.isEmpty()) {
                store.delete()
                emptiedDays.add(day)
            } else {
                store.set(left)
            }
        }
        if (emptiedDays.isNotEmpty()) {
            val daysStore = daysStore(formatId)
            daysStore.update { days -> days.orEmpty() - emptiedDays }
            if (daysStore.getOrEmpty().isEmpty()) unindex(formatId)
        }
    }

    override suspend fun deleteAll(formatId: String) = mutex.withLock {
        val daysStore = daysStore(formatId)
        for (day in daysStore.getOrEmpty()) {
            dayStore(formatId, day).delete()
        }
        daysStore.delete()
        unindex(formatId)
    }

    override suspend fun storage(formatId: String): ShowdownReplayStorage = mutex.withLock {
        var count = 0
        var bytes = 0L
        for (day in daysStore(formatId).getOrEmpty()) {
            val replays = dayStore(formatId, day).getOrEmpty()
            count += replays.size
            // the stores save their value as JSON
            bytes += DefaultJson.encodeToString(DAY_SERIALIZER, replays).encodeToByteArray().size
        }
        ShowdownReplayStorage(count, bytes)
    }
}

private val DAY_SERIALIZER = ListSerializer(ShowdownReplaySummaryEntity.serializer())

private fun ShowdownReplaySummaryEntity.toDomain(formatId: String) = ShowdownReplaySummary(
    id = id,
    formatId = formatId,
    uploadTime = uploadTime,
    rating = rating,
    winner = winner?.let(::UserName),
    players = players.map { player ->
        ShowdownReplayPlayer(
            name = UserName(player.name),
            team = player.team.map(::PokemonName),
            items = player.items.map { it?.let(::ItemName) },
            brought = player.brought.map(::PokemonName),
            beforeElo = player.beforeElo,
            afterElo = player.afterElo,
        )
    },
    bestOf = bestOf?.let { BestOf(it.game, it.of, it.seriesRef) },
)

private fun ShowdownReplaySummary.toEntity() = ShowdownReplaySummaryEntity(
    id = id,
    uploadTime = uploadTime,
    rating = rating,
    winner = winner?.value,
    players = players.map { player ->
        ShowdownReplayPlayerEntity(
            name = player.name.value,
            team = player.team.map { it.value },
            items = player.items.map { it?.value },
            brought = player.brought.map { it.value },
            beforeElo = player.beforeElo,
            afterElo = player.afterElo,
        )
    },
    bestOf = bestOf?.let { BestOfEntity(it.game, it.of, it.seriesRef) },
)

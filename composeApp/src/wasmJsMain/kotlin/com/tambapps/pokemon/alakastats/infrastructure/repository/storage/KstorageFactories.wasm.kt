package com.tambapps.pokemon.alakastats.infrastructure.repository.storage

import com.tambapps.pokemon.alakastats.infrastructure.repository.storage.entity.ShowdownPlayerCheckEntity
import com.tambapps.pokemon.alakastats.infrastructure.repository.storage.entity.ShowdownReplaySummaryEntity
import com.tambapps.pokemon.alakastats.infrastructure.repository.storage.entity.TeamSetEntity
import com.tambapps.pokemon.alakastats.infrastructure.repository.storage.entity.PokemonUsageCacheEntity
import com.tambapps.pokemon.alakastats.infrastructure.repository.storage.entity.TrainerLadderCacheEntity
import com.tambapps.pokemon.alakastats.infrastructure.repository.storage.entity.UsageRankingCacheEntity
import com.tambapps.pokemon.alakastats.infrastructure.repository.storage.entity.TeamlyticsEntity
import com.tambapps.pokemon.alakastats.infrastructure.repository.storage.entity.TeamlyticsPreviewEntity
import com.tambapps.pokemon.alakastats.infrastructure.preferences.AppPreferences
import com.tambapps.pokemon.alakastats.infrastructure.sync.SyncState
import com.tambapps.pokemon.alakastats.util.Identifiable
import io.github.xxfast.kstore.KStore
import io.github.vinceglb.filekit.FileKit
import io.github.vinceglb.filekit.download
import io.github.xxfast.kstore.storeOf
import kotlinx.serialization.Serializable
import kotlinx.serialization.serializer
import kotlin.uuid.Uuid

actual fun createTeamlyticsKStorage() = createKStorage<Uuid, TeamlyticsEntity>("teamlytics")

actual fun createTeamlyticsPreviewKStorage() = createKStorage<Uuid, TeamlyticsPreviewEntity>("teamlytics-preview")

actual fun createSyncStateKStore(): KStore<SyncState> = indexedDbStoreOf("repositories/sync/state.kstore")

actual fun createAppPreferencesKStore(): KStore<AppPreferences> = indexedDbStoreOf("repositories/preferences/preferences.kstore")

actual fun createTeamSetsKStore(): KStore<List<TeamSetEntity>> = indexedDbStoreOf("repositories/team-sets/sets.kstore")

actual fun createShowdownReplayDaysKStore(formatId: String): KStore<List<Long>> =
    indexedDbStoreOf("repositories/showdown-replays/$formatId/days.kstore")

actual fun createShowdownReplayFormatsKStore(): KStore<List<String>> =
    indexedDbStoreOf("repositories/showdown-replays/formats.kstore")

actual fun createShowdownPlayerChecksKStore(): KStore<Map<String, ShowdownPlayerCheckEntity>> =
    indexedDbStoreOf("repositories/showdown-replays/player-checks.kstore")

actual fun createShowdownReplayDayKStore(formatId: String, day: Long): KStore<List<ShowdownReplaySummaryEntity>> =
    indexedDbStoreOf("repositories/showdown-replays/$formatId/$day.kstore")

actual fun createTrainerLadderKStore(formatId: String): KStore<TrainerLadderCacheEntity> =
    indexedDbStoreOf("repositories/trainer-ladders/$formatId.kstore")

actual fun createUsageRankingKStore(): KStore<UsageRankingCacheEntity> =
    indexedDbStoreOf("repositories/champions-usage/ranking.kstore")

actual fun createPokemonUsageKStore(id: String): KStore<PokemonUsageCacheEntity> =
    indexedDbStoreOf("repositories/champions-usage/pokemon/$id.kstore")

actual suspend fun downloadToFile(fileName: String, extension: String, bytes: ByteArray): Boolean {
    FileKit.download(bytes, "$fileName.$extension")
    return true
}

private inline fun <reified ID: @Serializable Any, reified T: @Serializable Identifiable<ID>> createKStorage(resourceName: String): KStorage<ID, T> {
    return KStorageImpl(indexedDbStoreOf(getIdsKey(resourceName))) { id ->
        indexedDbStoreOf(getEntityKey(resourceName, id))
    }
}

private inline fun <reified T : @Serializable Any> indexedDbStoreOf(key: String): KStore<T> =
    storeOf(codec = IndexedDbCodec(key, serializer<T>()), enableCache = false)

private fun getIdsKey(resourceName: String) = "repositories/$resourceName/ids.kstore"

private fun <ID: @Serializable Any> getEntityKey(resourceName: String, id: ID) = "repositories/$resourceName/$id.kstore"

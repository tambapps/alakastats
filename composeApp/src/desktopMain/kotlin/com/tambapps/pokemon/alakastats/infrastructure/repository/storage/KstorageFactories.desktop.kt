package com.tambapps.pokemon.alakastats.infrastructure.repository.storage

import com.tambapps.pokemon.alakastats.infrastructure.datafiles.DataFilesState
import com.tambapps.pokemon.alakastats.infrastructure.preferences.AppPreferences
import com.tambapps.pokemon.alakastats.infrastructure.repository.storage.entity.PokemonUsageCacheEntity
import com.tambapps.pokemon.alakastats.infrastructure.repository.storage.entity.ShowdownPlayerCheckEntity
import com.tambapps.pokemon.alakastats.infrastructure.repository.storage.entity.ShowdownReplaySummaryEntity
import com.tambapps.pokemon.alakastats.infrastructure.repository.storage.entity.TeamSetEntity
import com.tambapps.pokemon.alakastats.infrastructure.repository.storage.entity.TeamlyticsEntity
import com.tambapps.pokemon.alakastats.infrastructure.repository.storage.entity.TeamlyticsPreviewEntity
import com.tambapps.pokemon.alakastats.infrastructure.repository.storage.entity.TrainerLadderCacheEntity
import com.tambapps.pokemon.alakastats.infrastructure.repository.storage.entity.UsageRankingCacheEntity
import com.tambapps.pokemon.alakastats.infrastructure.sync.SyncState
import com.tambapps.pokemon.alakastats.util.Identifiable
import io.github.vinceglb.filekit.FileKit
import io.github.vinceglb.filekit.dialogs.openFileSaver
import io.github.vinceglb.filekit.write
import io.github.xxfast.kstore.KStore
import io.github.xxfast.kstore.file.extensions.listStoreOf
import io.github.xxfast.kstore.file.extensions.storeOf
import kotlinx.io.files.Path
import kotlinx.serialization.Serializable
import java.io.File
import kotlin.uuid.Uuid

/** Where the app's data is, instead of [defaultDataDir], for the tests not to use the user's */
internal const val DATA_DIR_PROPERTY = "alakastats.dataDir"

actual fun createTeamlyticsKStorage() = createKStorage<Uuid, TeamlyticsEntity>("teamlytics")

actual fun createTeamlyticsPreviewKStorage() = createKStorage<Uuid, TeamlyticsPreviewEntity>("teamlytics-previews")

actual fun createSyncStateKStore(): KStore<SyncState> = repositoryStore("sync", "state")

actual fun createAppPreferencesKStore(): KStore<AppPreferences> = repositoryStore("preferences", "preferences")

actual fun createTeamSetsKStore(): KStore<List<TeamSetEntity>> = repositoryStore("team-sets", "sets")

actual fun createShowdownReplayDaysKStore(formatId: String): KStore<List<Long>> =
    repositoryStore("showdown-replays/$formatId", "days")

actual fun createShowdownReplayFormatsKStore(): KStore<List<String>> = repositoryStore("showdown-replays", "formats")

actual fun createShowdownPlayerChecksKStore(): KStore<Map<String, ShowdownPlayerCheckEntity>> =
    repositoryStore("showdown-replays", "player-checks")

actual fun createShowdownReplayDayKStore(formatId: String, day: Long): KStore<List<ShowdownReplaySummaryEntity>> =
    repositoryStore("showdown-replays/$formatId", "$day")

actual fun createTrainerLadderKStore(formatId: String): KStore<TrainerLadderCacheEntity> =
    repositoryStore("trainer-ladders", formatId)

actual fun createUsageRankingKStore(): KStore<UsageRankingCacheEntity> = repositoryStore("champions-usage", "ranking")

actual fun createPokemonUsageKStore(id: String): KStore<PokemonUsageCacheEntity> =
    repositoryStore("champions-usage/pokemon", id)

fun createDataFilesStateKStore(): KStore<DataFilesState> = repositoryStore("data-files", "state")

fun createDataFileKStore(revision: String): KStore<String> = repositoryStore("data-files", revision)

actual suspend fun downloadToFile(fileName: String, extension: String, bytes: ByteArray): Boolean {
    val file = FileKit.openFileSaver(suggestedName = fileName, extension = extension) ?: return false
    file.write(bytes)
    return true
}

private inline fun <reified ID : @Serializable Any, reified T : @Serializable Identifiable<ID>> createKStorage(
    resourceName: String
): KStorage<ID, T> = KStorageImpl(
    listStoreOf(file = storePath(resourceName, "ids"), enableCache = false)
) { id -> repositoryStore(resourceName, "$id") }

private inline fun <reified T : @Serializable Any> repositoryStore(resourceName: String, name: String): KStore<T> =
    storeOf(file = storePath(resourceName, name), enableCache = false, version = 0)

private fun storePath(resourceName: String, name: String): Path {
    val dataDir = System.getProperty(DATA_DIR_PROPERTY)?.let(::File) ?: defaultDataDir()
    val repositoryDir = File(dataDir, "repositories/$resourceName").apply { mkdirs() }
    return Path(repositoryDir.absolutePath, "$name.kstore")
}

private fun defaultDataDir(): File {
    val home = System.getProperty("user.home")
    return if (System.getProperty("os.name").startsWith("Mac")) File(home, "Library/Application Support/Alakastats")
    else File(home, ".alakastats")
}

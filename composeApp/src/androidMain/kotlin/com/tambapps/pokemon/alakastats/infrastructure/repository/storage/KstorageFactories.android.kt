package com.tambapps.pokemon.alakastats.infrastructure.repository.storage

import android.content.Context
import com.tambapps.pokemon.alakastats.infrastructure.datafiles.DataFilesState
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
import io.github.vinceglb.filekit.dialogs.openFileSaver
import io.github.vinceglb.filekit.write
import io.github.xxfast.kstore.file.extensions.listStoreOf
import io.github.xxfast.kstore.file.extensions.storeOf
import kotlinx.io.files.Path
import kotlinx.serialization.Serializable
import kotlin.uuid.Uuid
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject
import java.io.File

actual fun createTeamlyticsKStorage() = createKStorage<Uuid, TeamlyticsEntity>("teamlytics")

actual fun createTeamlyticsPreviewKStorage() = createKStorage<Uuid, TeamlyticsPreviewEntity>("teamlytics-previews")

actual fun createSyncStateKStore(): KStore<SyncState> = object : KoinComponent {
    val context: Context by inject()
}.let { koinComponent ->
    storeOf(file = Path(getRepositoryDir(koinComponent.context, "sync").absolutePath, "state.kstore"), enableCache = false, version = 0)
}

actual fun createAppPreferencesKStore(): KStore<AppPreferences> = object : KoinComponent {
    val context: Context by inject()
}.let { koinComponent ->
    storeOf(file = Path(getRepositoryDir(koinComponent.context, "preferences").absolutePath, "preferences.kstore"), enableCache = false, version = 0)
}

actual fun createTeamSetsKStore(): KStore<List<TeamSetEntity>> = object : KoinComponent {
    val context: Context by inject()
}.let { koinComponent ->
    storeOf(file = Path(getRepositoryDir(koinComponent.context, "team-sets").absolutePath, "sets.kstore"), enableCache = false, version = 0)
}

actual fun createShowdownReplayDaysKStore(formatId: String): KStore<List<Long>> =
    storeOf(file = showdownReplaysPath(formatId, "days.kstore"), enableCache = false, version = 0)

actual fun createShowdownReplayFormatsKStore(): KStore<List<String>> = object : KoinComponent {
    val context: Context by inject()
}.let { koinComponent ->
    storeOf(file = Path(getRepositoryDir(koinComponent.context, "showdown-replays").absolutePath, "formats.kstore"), enableCache = false, version = 0)
}

actual fun createShowdownPlayerChecksKStore(): KStore<Map<String, ShowdownPlayerCheckEntity>> = object : KoinComponent {
    val context: Context by inject()
}.let { koinComponent ->
    storeOf(file = Path(getRepositoryDir(koinComponent.context, "showdown-replays").absolutePath, "player-checks.kstore"), enableCache = false, version = 0)
}

actual fun createShowdownReplayDayKStore(formatId: String, day: Long): KStore<List<ShowdownReplaySummaryEntity>> =
    storeOf(file = showdownReplaysPath(formatId, "$day.kstore"), enableCache = false, version = 0)

actual fun createTrainerLadderKStore(formatId: String): KStore<TrainerLadderCacheEntity> = object : KoinComponent {
    val context: Context by inject()
}.let { koinComponent ->
    storeOf(file = Path(getRepositoryDir(koinComponent.context, "trainer-ladders").absolutePath, "$formatId.kstore"), enableCache = false, version = 0)
}

actual fun createUsageRankingKStore(): KStore<UsageRankingCacheEntity> =
    storeOf(file = championsUsagePath("champions-usage", "ranking.kstore"), enableCache = false, version = 0)

actual fun createPokemonUsageKStore(id: String): KStore<PokemonUsageCacheEntity> =
    storeOf(file = championsUsagePath("champions-usage/pokemon", "$id.kstore"), enableCache = false, version = 0)

private fun championsUsagePath(resourceName: String, fileName: String) = object : KoinComponent {
    val context: Context by inject()
}.let { koinComponent ->
    Path(getRepositoryDir(koinComponent.context, resourceName).absolutePath, fileName)
}

fun createDataFilesStateKStore(): KStore<DataFilesState> = storeOf(file = dataFilesPath("state.kstore"), enableCache = false, version = 0)

fun createDataFileKStore(revision: String): KStore<String> = storeOf(file = dataFilesPath("$revision.kstore"), enableCache = false, version = 0)

private fun dataFilesPath(fileName: String) = object : KoinComponent {
    val context: Context by inject()
}.let { koinComponent ->
    Path(getRepositoryDir(koinComponent.context, "data-files").absolutePath, fileName)
}

private fun showdownReplaysPath(formatId: String, fileName: String) = object : KoinComponent {
    val context: Context by inject()
}.let { koinComponent ->
    Path(getRepositoryDir(koinComponent.context, "showdown-replays/$formatId").absolutePath, fileName)
}

actual suspend fun downloadToFile(fileName: String, extension: String, bytes: ByteArray): Boolean {
    val file = FileKit.openFileSaver(suggestedName = fileName, extension = extension) ?: return false
    file.write(bytes)
    return true
}

private inline fun <reified ID: @Serializable Any, reified T: @Serializable Identifiable<ID>> createKStorage(resourceName: String): KStorage<ID, T> {
    return object : KoinComponent {
        val context: Context by inject()
    }.let { koinComponent ->
        KStorageImpl(
            listStoreOf(
                file = getIdsPath(koinComponent.context, resourceName),
                enableCache = false
            )
        ) { id ->
            storeOf(
                file = getEntityPath(koinComponent.context, resourceName, id),
                enableCache = false,
                version = 0
            )
        }
    }
}

private fun getRepositoryDir(context: Context, resourceName: String) = File(context.filesDir, "repositories/$resourceName/").apply {
    mkdirs() // Ensure the directory exists
}

private fun getIdsPath(context: Context, resourceName: String) = Path(getRepositoryDir(context, resourceName).absolutePath, "ids.kstore")
private fun <ID: @Serializable Any> getEntityPath(context: Context, resourceName: String, id: ID) = Path(getRepositoryDir(context, resourceName).absolutePath, "$id.kstore")
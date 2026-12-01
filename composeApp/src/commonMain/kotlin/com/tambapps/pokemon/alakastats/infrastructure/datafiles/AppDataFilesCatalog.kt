package com.tambapps.pokemon.alakastats.infrastructure.datafiles

import com.tambapps.pokemon.alakastats.infrastructure.repository.FORMAT_INDEX_FILE
import com.tambapps.pokemon.alakastats.infrastructure.repository.FormatIndexEntity
import com.tambapps.pokemon.alakastats.infrastructure.repository.POKEDEX_FILE
import com.tambapps.pokemon.alakastats.infrastructure.repository.PokedexEntity
import com.tambapps.pokemon.alakastats.infrastructure.repository.STATIC_FORMAT_DATA_DIR
import com.tambapps.pokemon.alakastats.infrastructure.repository.StaticFormatDataEntity
import com.tambapps.pokemon.alakastats.infrastructure.repository.staticFormatDataFile
import com.tambapps.pokemon.alakastats.infrastructure.repository.toDomain
import io.github.xxfast.kstore.KStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import org.koin.core.module.Module
import org.koin.dsl.module

/**
 * The format index, the static data of each of its regulations and the Pokédex: a file is valid when its repository
 * can read it
 */
class AppDataFilesCatalog(private val json: Json) : DataFilesCatalog {

    override val indexPath = FORMAT_INDEX_FILE

    override fun files(index: String): List<String> =
        listOf(FORMAT_INDEX_FILE, POKEDEX_FILE) +
            json.decodeFromString<FormatIndexEntity>(index).toDomain().declarations.map { staticFormatDataFile(it.format) }

    override suspend fun validate(path: String, text: String) {
        when {
            path == FORMAT_INDEX_FILE -> json.decodeFromString<FormatIndexEntity>(text).toDomain()
            // a few hundred KB to parse and index: not on the main thread
            path == POKEDEX_FILE -> withContext(Dispatchers.Default) { json.decodeFromString<PokedexEntity>(text).toDomain() }
            path.startsWith(STATIC_FORMAT_DATA_DIR) ->
                json.decodeFromString<StaticFormatDataEntity>(text).toDomain()
            else -> error("Unknown data file $path")
        }
    }
}

/** The data files bundled with the app, for the web app: it's always up to date */
val bundledDataFilesModule = module {
    single<DataFiles> { BundledDataFiles }
    single<DataFilesUpdates> { DataFilesUpdates.NONE }
}

/**
 * The data files downloaded from the web app, for the mobile apps
 *
 * @param fileStore the content of a downloaded file, by its revision
 */
fun cachedDataFilesModule(stateStore: () -> KStore<DataFilesState>, fileStore: (revision: String) -> KStore<String>): Module = module {
    single { CachedDataFiles(stateStore(), fileStore, HttpDataFetcher(get()), AppDataFilesCatalog(get()), get()) }
    single<DataFiles> { get<CachedDataFiles>() }
    single<DataFilesUpdates> { get<CachedDataFiles>() }
}

package com.tambapps.pokemon.alakastats.infrastructure.repository

import com.tambapps.pokemon.alakastats.infrastructure.datafiles.BundledDataFiles
import com.tambapps.pokemon.alakastats.infrastructure.datafiles.DataFiles
import com.tambapps.pokemon.Mechanic
import com.tambapps.pokemon.alakastats.domain.model.Format
import com.tambapps.pokemon.alakastats.domain.model.FormatDeclaration
import com.tambapps.pokemon.alakastats.domain.model.FormatIndex
import com.tambapps.pokemon.alakastats.domain.repository.FormatIndexRepository
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Written by hand for a new regulation, see SCRIPTS.md */
internal const val FORMAT_INDEX_FILE = "files/formats/index.json"

/** The version of the file's schema this code reads */
internal const val FORMAT_INDEX_SCHEMA_VERSION = 1

/**
 * @property current the id of the regulation played now, proposed by default: the Pokédex's
 * @property formats the regulations, in the order they're proposed
 */
@Serializable
data class FormatIndexEntity(
    val schemaVersion: Int,
    val current: String,
    val formats: List<FormatDeclarationEntity>,
)

/**
 * @property id the app's id of the regulation, the one teams are saved with: never to change
 * @property mechanics the names of the [Mechanic]s allowed
 * @property showdownId the regulation's id on Pokémon Showdown, in best of 1 (best of 3 adds "bo3"): never to change,
 * the Showdown replays being saved by it
 */
@Serializable
data class FormatDeclarationEntity(
    val id: String,
    val name: String,
    val mechanics: List<String> = emptyList(),
    val pokemonLevel: Int? = null,
    val showdownId: String? = null,
)

internal fun FormatIndexEntity.toDomain(): FormatIndex {
    check(schemaVersion == FORMAT_INDEX_SCHEMA_VERSION) {
        "The format index has the schema $schemaVersion, this app reads the $FORMAT_INDEX_SCHEMA_VERSION"
    }
    return FormatIndex(declarations = formats.mapNotNull { it.toDomain() }, current = Format.of(current))
}

/** Null for a regulation with a mechanic this app doesn't know: it can't handle it, and treats it as an unknown format */
internal fun FormatDeclarationEntity.toDomain(): FormatDeclaration? {
    val mechanics = mechanics.map { name -> Mechanic.entries.find { it.name == name } ?: return null }
    return FormatDeclaration(
        format = Format(id),
        displayedName = name,
        allowedMechanics = mechanics,
        pokemonLevel = pokemonLevel,
        showdownId = showdownId,
    )
}

/** The format index of the app's data files: bundled, or downloaded with a new regulation */
class LocalFormatIndexRepository(
    private val json: Json,
    private val dataFiles: DataFiles = BundledDataFiles,
) : FormatIndexRepository {

    override suspend fun get(): FormatIndex =
        json.decodeFromString<FormatIndexEntity>(dataFiles.read(FORMAT_INDEX_FILE).decodeToString()).toDomain()
}

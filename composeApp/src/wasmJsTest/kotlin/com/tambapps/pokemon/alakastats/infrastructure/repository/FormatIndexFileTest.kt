package com.tambapps.pokemon.alakastats.infrastructure.repository

import alakastats.composeapp.generated.resources.Res
import com.tambapps.pokemon.alakastats.domain.model.Format
import com.tambapps.pokemon.alakastats.domain.model.FormatRegistry
import com.tambapps.pokemon.alakastats.domain.model.TEST_FORMAT_INDEX
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private val json = Json { ignoreUnknownKeys = true }

/** Declares the regulations of the bundled index, as the app does at start, for the tests reading the bundled files */
suspend fun declareBundledFormats() = FormatRegistry.set(LocalFormatIndexRepository(json).get())

/** The bundled format index (files/formats/index.json, written by hand) is read whole, and is consistent */
class FormatIndexFileTest {

    private suspend fun entity() = json.decodeFromString<FormatIndexEntity>(Res.readBytes(FORMAT_INDEX_FILE).decodeToString())

    // a regulation left out by this version would be unknown to it
    @Test
    fun everyRegulationIsRead() = runTest {
        val entity = entity()
        val index = entity.toDomain()
        assertEquals(entity.formats.map { it.id }, index.declarations.map { it.format.id })
        assertTrue(index.declarations.isNotEmpty())
        assertTrue(index.current in index.declarations.map { it.format }, "the current regulation ${index.current} is declared")
    }

    @Test
    fun theIdsAreUnique() = runTest {
        val formats = entity().formats
        assertEquals(formats.map { it.id }.distinct(), formats.map { it.id })
        val showdownIds = formats.mapNotNull { it.showdownId }
        assertEquals(showdownIds.distinct(), showdownIds)
        assertTrue(formats.none { it.id == Format.NONE.id || it.id.isBlank() })
    }

    // the tests on the formats which don't read the file declare its regulations
    @Test
    fun theTestsRegulationsAreTheIndexs() = runTest {
        assertEquals(TEST_FORMAT_INDEX, entity().toDomain())
    }
}

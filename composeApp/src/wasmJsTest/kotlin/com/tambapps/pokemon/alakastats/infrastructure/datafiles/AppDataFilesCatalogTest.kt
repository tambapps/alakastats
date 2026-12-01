package com.tambapps.pokemon.alakastats.infrastructure.datafiles

import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The data files the mobile apps download are the bundled ones, which they can read: else no update would be used */
class AppDataFilesCatalogTest {

    private val catalog = AppDataFilesCatalog(Json { ignoreUnknownKeys = true })

    @Test
    fun theBundledFilesAreValid() = runTest {
        val index = BundledDataFiles.read(catalog.indexPath).decodeToString()
        val files = catalog.files(index)
        assertEquals(catalog.indexPath, files.first())
        assertTrue("files/pokedex/champions.json" in files)
        assertTrue("files/formats/static/REGULATION_MC.json" in files)
        for (path in files) {
            catalog.validate(path, BundledDataFiles.read(path).decodeToString())
        }
    }
}

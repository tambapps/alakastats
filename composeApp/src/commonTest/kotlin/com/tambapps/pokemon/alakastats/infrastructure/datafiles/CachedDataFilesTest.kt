package com.tambapps.pokemon.alakastats.infrastructure.datafiles

import io.github.xxfast.kstore.Codec
import io.github.xxfast.kstore.storeOf
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant

class CachedDataFilesTest {

    private class MemoryCodec<T : Any> : Codec<T> {
        var value: T? = null
        override suspend fun encode(value: T?) { this.value = value }
        override suspend fun decode(): T? = value
    }

    private object TestClock : Clock {
        var now = Instant.fromEpochSeconds(1_800_000_000)
        override fun now() = now
    }

    /** The index lists the other files, one per line. A file is invalid when it says so */
    private object TestCatalog : DataFilesCatalog {
        override val indexPath = "index"
        override fun files(index: String) = listOf(indexPath) + index.lines().filter { it.isNotBlank() }
        override suspend fun validate(path: String, text: String) = check(!text.startsWith("invalid")) { "$path is invalid" }
    }

    private val stateCodec = MemoryCodec<DataFilesState>()
    private val fileCodecs = mutableMapOf<String, MemoryCodec<String>>()
    private val bundled = mapOf("index" to "pokedex\nstatic/ma", "pokedex" to "bundled pokedex", "static/ma" to "bundled ma")

    /** The deployed files: the manifest, and each file by its URL */
    private val site = mutableMapOf<String, String>()
    private val fetched = mutableListOf<String>()

    private fun deploy(files: Map<String, Pair<String, String>>) {
        site.clear()
        site["$BASE_URL$DATA_MANIFEST_FILE"] = Json.encodeToString(DataManifestEntity(DATA_MANIFEST_SCHEMA_VERSION, files.mapValues { it.value.first }))
        files.forEach { (path, file) -> site["$BASE_URL$path?v=${file.first}"] = file.second }
    }

    /** A new start of the app */
    private fun dataFiles() = CachedDataFiles(
        stateStore = storeOf(stateCodec, enableCache = false),
        fileStore = { revision -> storeOf(fileCodecs.getOrPut(revision) { MemoryCodec() }, enableCache = false) },
        fetcher = { url -> fetched += url; site[url] ?: error("404 $url") },
        catalog = TestCatalog,
        json = Json,
        baseUrl = BASE_URL,
        bundled = { path -> bundled.getValue(path).encodeToByteArray() },
        clock = TestClock,
    )

    private suspend fun DataFiles.text(path: String) = read(path).decodeToString()

    private fun storedRevisions() = fileCodecs.filterValues { it.value != null }.keys

    @Test
    fun withoutUpdateTheBundledFilesAreRead() = runTest {
        assertEquals("bundled pokedex", dataFiles().text("pokedex"))
    }

    @Test
    fun anUpdateIsUsedFromTheNextStart() = runTest {
        deploy(mapOf("index" to ("i1" to "pokedex\nstatic/ma\nstatic/md"), "pokedex" to ("p1" to "pokedex md"), "static/ma" to ("a1" to "ma"), "static/md" to ("d1" to "md")))
        val dataFiles = dataFiles()
        assertEquals("pokedex\nstatic/ma", dataFiles.text("index"))
        dataFiles.update()
        // the files read meanwhile agree with the ones read before
        assertEquals("bundled pokedex", dataFiles.text("pokedex"))

        val next = dataFiles()
        assertEquals("pokedex\nstatic/ma\nstatic/md", next.text("index"))
        assertEquals("pokedex md", next.text("pokedex"))
        assertEquals("md", next.text("static/md"))
    }

    @Test
    fun onlyTheFilesThatChangedAreDownloaded() = runTest {
        deploy(mapOf("index" to ("i1" to "pokedex"), "pokedex" to ("p1" to "pokedex 1")))
        dataFiles().update()
        deploy(mapOf("index" to ("i2" to "pokedex\nstatic/md"), "pokedex" to ("p1" to "pokedex 1"), "static/md" to ("d1" to "md")))
        fetched.clear()
        dataFiles().update()
        assertEquals(listOf("$BASE_URL$DATA_MANIFEST_FILE", "${BASE_URL}index?v=i2", "${BASE_URL}static/md?v=d1"), fetched)
        assertEquals("pokedex 1", dataFiles().text("pokedex"))
    }

    // e.g. a regulation published before the file it needs: nothing is used until all are
    @Test
    fun aFileThatCantBeDownloadedKeepsTheFilesInUse() = runTest {
        deploy(mapOf("index" to ("i1" to "pokedex\nstatic/md"), "pokedex" to ("p1" to "pokedex md"), "static/md" to ("d1" to "md")))
        site.remove("${BASE_URL}static/md?v=d1")
        assertFailsWith<IllegalStateException> { dataFiles().update() }
        assertEquals("bundled pokedex", dataFiles().text("pokedex"))
        assertEquals("pokedex\nstatic/ma", dataFiles().text("index"))
    }

    // e.g. a file of a newer schema
    @Test
    fun aFileThisVersionCantReadKeepsTheFilesInUse() = runTest {
        deploy(mapOf("index" to ("i1" to "pokedex"), "pokedex" to ("p1" to "invalid pokedex")))
        assertFailsWith<IllegalStateException> { dataFiles().update() }
        assertEquals("bundled pokedex", dataFiles().text("pokedex"))
        assertTrue("p1" !in storedRevisions())
    }

    @Test
    fun aManifestOfAnotherSchemaIsntRead() = runTest {
        site["$BASE_URL$DATA_MANIFEST_FILE"] = """{"schemaVersion": ${DATA_MANIFEST_SCHEMA_VERSION + 1}, "files": {"index": "i1"}}"""
        assertFailsWith<IllegalStateException> { dataFiles().update() }
        assertEquals(listOf("$BASE_URL$DATA_MANIFEST_FILE"), fetched)
    }

    // the revision is a file name
    @Test
    fun anInvalidRevisionIsntDownloaded() = runTest {
        deploy(mapOf("index" to ("../teams" to "pokedex")))
        assertFailsWith<IllegalStateException> { dataFiles().update() }
        assertTrue(storedRevisions().isEmpty())
    }

    @Test
    fun aFileThatIsntDeployedIsTheBundledOne() = runTest {
        deploy(mapOf("index" to ("i1" to "pokedex\nstatic/ma"), "pokedex" to ("p1" to "pokedex 1")))
        dataFiles().update()
        val next = dataFiles()
        assertEquals("pokedex 1", next.text("pokedex"))
        assertEquals("bundled ma", next.text("static/ma"))
    }

    @Test
    fun theFilesNoLongerUsedAreDeleted() = runTest {
        deploy(mapOf("index" to ("i1" to "pokedex"), "pokedex" to ("p1" to "pokedex 1")))
        dataFiles().update()
        deploy(mapOf("index" to ("i1" to "pokedex"), "pokedex" to ("p2" to "pokedex 2")))
        val second = dataFiles()
        second.update()
        // used by this start until the next one
        assertEquals(setOf("i1", "p1", "p2"), storedRevisions())
        second.update()
        assertEquals(setOf("i1", "p1", "p2"), storedRevisions())

        dataFiles().update()
        assertEquals(setOf("i1", "p2"), storedRevisions())
        assertEquals(setOf("i1", "p2"), stateCodec.value!!.downloaded)
    }

    @Test
    fun theFilesOfAFailedUpdateAreDeletedByTheNextOne() = runTest {
        deploy(mapOf("index" to ("i1" to "pokedex\nstatic/md"), "pokedex" to ("p1" to "pokedex md"), "static/md" to ("d1" to "md")))
        site.remove("${BASE_URL}static/md?v=d1")
        runCatching { dataFiles().update() }
        assertEquals(setOf("i1", "p1"), storedRevisions())
        deploy(mapOf("index" to ("i2" to "pokedex"), "pokedex" to ("p2" to "pokedex 2")))
        dataFiles().update()
        assertEquals(setOf("i2", "p2"), storedRevisions())
    }

    @Test
    fun theUpdatesAreCheckedAtStartThenAfter12Hours() = runTest {
        deploy(mapOf("index" to ("i1" to "pokedex")))
        val dataFiles = dataFiles()
        dataFiles.updateIfStale()
        assertEquals(1, fetched.count { it.endsWith(DATA_MANIFEST_FILE) })
        TestClock.now += 11.hours
        dataFiles.updateIfStale()
        assertEquals(1, fetched.count { it.endsWith(DATA_MANIFEST_FILE) })
        TestClock.now += 2.hours
        dataFiles.updateIfStale()
        assertEquals(2, fetched.count { it.endsWith(DATA_MANIFEST_FILE) })
    }

    // e.g. offline: checked again when coming back to the app
    @Test
    fun aFailedCheckIsDoneAgainAndDoesntFail() = runTest {
        val dataFiles = dataFiles()
        dataFiles.updateIfStale()
        dataFiles.updateIfStale()
        assertEquals(2, fetched.size)
        assertEquals("bundled pokedex", dataFiles.text("pokedex"))
    }

    private companion object {
        const val BASE_URL = "https://site/"
    }
}

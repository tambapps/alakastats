package com.tambapps.pokemon.alakastats.infrastructure.datafiles

import com.tambapps.pokemon.alakastats.ui.service.WEB_APP_URL
import io.github.xxfast.kstore.KStore
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsText
import io.ktor.http.isSuccess
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant

/** Where the web app serves its resources: the data files are deployed with it */
const val DATA_FILES_URL = "$WEB_APP_URL/composeResources/alakastats.composeapp.generated.resources/"

/** Generated when the web app is deployed, see SCRIPTS.md */
internal const val DATA_MANIFEST_FILE = "files/data-manifest.json"

/** The version of the manifest's schema this code reads */
internal const val DATA_MANIFEST_SCHEMA_VERSION = 1

/**
 * The data files deployed with the web app
 *
 * @property files the revision of each file by its path (e.g. files/formats/index.json): a hash of its content
 */
@Serializable
data class DataManifestEntity(
    val schemaVersion: Int,
    val files: Map<String, String> = emptyMap(),
)

/**
 * @property revisions the revision of each downloaded file used, by its path: the others are the bundled ones
 * @property downloaded the revisions downloaded, used or not, to delete the ones no longer used
 */
@Serializable
data class DataFilesState(
    val revisions: Map<String, String> = emptyMap(),
    val downloaded: Set<String> = emptySet(),
)

/** Which data files go together, and whether a file can be read by this version of the app */
interface DataFilesCatalog {

    /** The file listing the others */
    val indexPath: String

    /** The files the [index] refers to, itself included */
    fun files(index: String): List<String>

    /** Fails for a file this version of the app can't read (e.g. of a newer schema) */
    suspend fun validate(path: String, text: String)
}

fun interface DataFetcher {
    /** The content at [url], failing on any error */
    suspend fun fetch(url: String): String
}

class HttpDataFetcher(private val httpClient: HttpClient) : DataFetcher {
    override suspend fun fetch(url: String): String {
        val response = httpClient.get(url)
        check(response.status.isSuccess()) { "got status ${response.status} for $url" }
        return response.bodyAsText()
    }
}

private val REVISION = Regex("[0-9A-Za-z]{1,128}")

/**
 * The data files downloaded from the web app, for the mobile apps to get a new regulation without a new version, the
 * bundled ones until then.
 *
 * An update downloads the files that changed, and only uses them once they all are, and can be read: the regulations,
 * their legal Pokémon and the Pokédex always agree. It's used from the next start, for the files read meanwhile to
 * agree with the ones read before
 *
 * @param fileStore the content of a downloaded file, by its revision
 * @param staleAfter the time after which coming back to the app checks again for newer files
 */
class CachedDataFiles(
    private val stateStore: KStore<DataFilesState>,
    private val fileStore: (revision: String) -> KStore<String>,
    private val fetcher: DataFetcher,
    private val catalog: DataFilesCatalog,
    private val json: Json,
    private val baseUrl: String = DATA_FILES_URL,
    private val bundled: DataFiles = BundledDataFiles,
    private val clock: Clock = Clock.System,
    private val staleAfter: Duration = 12.hours,
) : DataFiles, DataFilesUpdates {

    private val startMutex = Mutex()
    private var startRevisions: Map<String, String>? = null

    private val updateMutex = Mutex()
    private var lastUpdate: Instant? = null

    /** The revisions used since start */
    private suspend fun startRevisions(): Map<String, String> = startMutex.withLock {
        startRevisions ?: (readState()?.revisions ?: emptyMap()).also { startRevisions = it }
    }

    private suspend fun readState(): DataFilesState? = try {
        stateStore.get()
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }

    override suspend fun read(path: String): ByteArray {
        val revision = startRevisions()[path] ?: return bundled.read(path)
        // a downloaded file that can't be read anymore: the bundled one rather than nothing
        val text = try {
            fileStore(revision).get()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
        return text?.encodeToByteArray() ?: bundled.read(path)
    }

    override suspend fun updateIfStale() {
        // an update in progress is enough
        if (!updateMutex.tryLock()) return
        try {
            val last = lastUpdate
            if (last != null && clock.now() - last < staleAfter) return
            update()
            // a failed check is done again when coming back to the app
            lastUpdate = clock.now()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // offline, or files this version can't read: the ones in use are kept
        } finally {
            updateMutex.unlock()
        }
    }

    /** Downloads the files that changed, and uses them from the next start once they all are. Fails on any error */
    internal suspend fun update() {
        val inUse = startRevisions()
        var state = readState() ?: DataFilesState()

        // the files no longer used: neither since start, nor by the last update
        val unused = state.downloaded - inUse.values.toSet() - state.revisions.values.toSet()
        if (unused.isNotEmpty()) {
            unused.forEach { fileStore(it).delete() }
            state = state.copy(downloaded = state.downloaded - unused)
            stateStore.set(state)
        }

        val manifest = json.decodeFromString<DataManifestEntity>(fetcher.fetch(baseUrl + DATA_MANIFEST_FILE))
        check(manifest.schemaVersion == DATA_MANIFEST_SCHEMA_VERSION) {
            "The data manifest has the schema ${manifest.schemaVersion}, this app reads the $DATA_MANIFEST_SCHEMA_VERSION"
        }

        val revisions = mutableMapOf<String, String>()

        // the file's content at its revision in the manifest, the bundled one when it isn't deployed
        suspend fun obtain(path: String): String {
            val revision = manifest.files[path] ?: return bundled.read(path).decodeToString()
            check(REVISION.matches(revision)) { "Invalid revision $revision of $path" }
            revisions[path] = revision
            if (revision in state.downloaded) {
                fileStore(revision).get()?.let { return it }
            }
            // a revision on its own URL: not an older content cached by the server
            val text = fetcher.fetch("$baseUrl$path?v=$revision")
            catalog.validate(path, text)
            state = state.copy(downloaded = state.downloaded + revision)
            stateStore.set(state)
            fileStore(revision).set(text)
            return text
        }

        val index = obtain(catalog.indexPath)
        for (path in catalog.files(index).distinct() - catalog.indexPath) {
            obtain(path)
        }
        if (revisions != state.revisions) {
            stateStore.set(state.copy(revisions = revisions))
        }
    }
}

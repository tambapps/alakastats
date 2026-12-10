package com.tambapps.pokemon.alakastats.infrastructure.repository

import com.tambapps.pokemon.alakastats.domain.model.Cached
import io.github.xxfast.kstore.KStore
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.isSuccess
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.DeserializationStrategy
import kotlinx.serialization.json.Json
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

const val METAROLL_URL = "https://metaroll.app"
private const val METAROLL_API_URL = "$METAROLL_URL/api/v1"

/** What MetaRoll's API asks for when a response doesn't say: it's served from a home connection */
private val DEFAULT_MAX_AGE = 300.seconds

private val MAX_AGE = Regex("""max-age=(\d+)""")

internal class MetaRollResponse<T>(val body: T, val fetchedAt: Instant, val maxAge: Duration)

internal class MetaRollStatusException(val status: HttpStatusCode) : Exception("got status $status")

internal class MetaRollApi(
    private val httpClient: HttpClient,
    private val json: Json,
    private val clock: Clock,
) {
    suspend fun <T> get(path: String, deserializer: DeserializationStrategy<T>): MetaRollResponse<T> {
        val response = httpClient.get("$METAROLL_API_URL/$path")
        if (!response.status.isSuccess()) throw MetaRollStatusException(response.status)
        val maxAge = response.headers[HttpHeaders.CacheControl]
            ?.let { MAX_AGE.find(it)?.groupValues?.get(1)?.toLongOrNull() }
            ?.seconds
            ?: DEFAULT_MAX_AGE
        return MetaRollResponse(json.decodeFromString(deserializer, response.bodyAsText()), clock.now(), maxAge)
    }
}

/** What was downloaded from the API, kept in memory and on the device */
internal class MetaRollCache<K, E : Any, T>(
    private val store: (K) -> KStore<E>,
    private val toDomain: (K, E) -> Cached<T>,
) {
    private val inMemory = mutableMapOf<K, Cached<T>>()

    suspend fun get(key: K): Cached<T>? {
        inMemory[key]?.let { return it }
        val entity = try {
            store(key).get()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // e.g. stored by a version of the app it changed since: downloaded again
            null
        }
        return entity?.let { runCatching { toDomain(key, it) }.getOrNull() }
            ?.also { inMemory[key] = it }
    }

    suspend fun set(key: K, entity: E): Cached<T> {
        val cached = toDomain(key, entity)
        inMemory[key] = cached
        try {
            store(key).set(entity)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // not kept on the device, but still shown
        }
        return cached
    }
}

internal fun <T> cachedOf(value: T, fetchedAtMillis: Long, maxAgeSeconds: Long) = Cached(
    value = value,
    fetchedAt = Instant.fromEpochMilliseconds(fetchedAtMillis),
    maxAge = maxAgeSeconds.seconds.coerceAtLeast(Duration.ZERO),
)

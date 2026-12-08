package com.tambapps.pokemon.alakastats.infrastructure.repository

import com.tambapps.pokemon.alakastats.domain.model.LadderFormat
import com.tambapps.pokemon.alakastats.infrastructure.repository.storage.entity.TrainerLadderCacheEntity
import io.github.xxfast.kstore.Codec
import io.github.xxfast.kstore.storeOf
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

class MetaRollTrainerLadderRepositoryTest {

    private class MemoryCodec<T : Any> : Codec<T> {
        var value: T? = null
        override suspend fun encode(value: T?) { this.value = value }
        override suspend fun decode(): T? = value
    }

    private class FixedClock(var now: Instant) : Clock {
        override fun now() = now
    }

    // as MetaRoll's API gives it, with fields the app doesn't read
    private val ladderJson = """
        {
          "version": 1,
          "game": "Pokémon Champions",
          "format": "doubles",
          "ranks": "trainers",
          "season": "M-9",
          "capturedAt": "2026-12-08T22:31:11.000Z",
          "comparedTo": "2026-12-07T22:31:11.000Z",
          "count": 2,
          "ratingHistory": [{ "at": "2026-12-06T11:01:13.000Z", "n": 1000, "avg": 1828.606, "ranks": { "1": 2023.785 } }],
          "entries": [
            {"rank":2,"id":"b","name":"yura","rating":2098.298,"wins":92,"losses":43,"draws":0,"battles":135,"winRate":68.1,
             "country":{"code":503,"flag":"🇯🇵","name":"Japan","iso":"jp"},"language":{"code":10,"flag":"🇯🇵","name":"Japanese","iso":"jp"},"avatar":5},
            {"rank":1,"id":"a","previousRank":3,"name":"Aemeth","rating":2098.709,"wins":55,"losses":13,"draws":0,"battles":68,"winRate":80.9,
             "country":{"code":499,"flag":"🌐","name":"Other"},"language":{"code":20,"flag":"🇺🇸","name":"English","iso":"us"},"avatar":7}
          ]
        }
    """.trimIndent()

    private val codecs = LadderFormat.entries.associateWith { MemoryCodec<TrainerLadderCacheEntity>() }
    private val clock = FixedClock(Instant.parse("2026-12-09T10:00:00Z"))
    private val requestedUrls = mutableListOf<String>()

    private fun repository(status: HttpStatusCode = HttpStatusCode.OK, cacheControl: String? = "public, max-age=120") =
        MetaRollTrainerLadderRepository(
            httpClient = HttpClient(MockEngine { request ->
                requestedUrls += request.url.toString()
                respond(
                    if (status == HttpStatusCode.OK) ladderJson else "",
                    status,
                    if (cacheControl != null) headersOf(HttpHeaders.CacheControl, cacheControl) else headersOf(),
                )
            }),
            json = Json { ignoreUnknownKeys = true },
            store = { storeOf(codecs.getValue(it), enableCache = false) },
            clock = clock,
        )

    @Test
    fun fetchesTheLadderOfTheFormat() = runTest {
        repository().fetch(LadderFormat.SINGLES)
        assertEquals(listOf("https://metaroll.app/api/v1/singles/ladder.json"), requestedUrls)
    }

    @Test
    fun theTrainersAreSortedByRankWithWhatTheAppShows() = runTest {
        val ladder = repository().fetch(LadderFormat.DOUBLES).getOrNull()!!.ladder
        assertEquals("M-9", ladder.season)
        assertEquals(Instant.parse("2026-12-08T22:31:11Z"), ladder.capturedAt)
        assertEquals(listOf("Aemeth", "yura"), ladder.trainers.map { it.name })
        val first = ladder.trainers.first()
        assertEquals(3, first.previousRank)
        assertEquals(2098.709, first.rating)
        assertEquals(80.9, first.winRate)
        assertEquals(68, first.games)
        assertEquals("Other", first.country)
        assertNull(first.countryIso)
        assertEquals("jp", ladder.trainers[1].countryIso)
        assertNull(ladder.trainers[1].previousRank)
    }

    @Test
    fun theLadderIsKeptForAsLongAsTheApiAsks() = runTest {
        val fetched = repository().fetch(LadderFormat.DOUBLES).getOrNull()!!
        assertEquals(120.seconds, fetched.maxAge)
        assertTrue(fetched.isFresh(clock.now + 1.minutes))
        assertFalse(fetched.isFresh(clock.now + 2.minutes))
    }

    @Test
    fun withoutCacheControlTheLadderIsKeptFiveMinutes() = runTest {
        assertEquals(300.seconds, repository(cacheControl = null).fetch(LadderFormat.DOUBLES).getOrNull()!!.maxAge)
    }

    @Test
    fun theFetchedLadderIsKeptOnTheDevice() = runTest {
        repository().fetch(LadderFormat.DOUBLES)
        // as when the app is opened again
        val cached = repository().cached(LadderFormat.DOUBLES)!!
        assertEquals(clock.now, cached.fetchedAt)
        assertEquals(listOf("a", "b"), cached.ladder.trainers.map { it.id })
        assertNull(repository().cached(LadderFormat.SINGLES))
    }

    @Test
    fun aFailedFetchKeepsTheLadderDownloadedBefore() = runTest {
        repository().fetch(LadderFormat.DOUBLES)
        clock.now += 10.minutes
        val failing = repository(status = HttpStatusCode.BadGateway)
        assertTrue(failing.fetch(LadderFormat.DOUBLES).isLeft())
        assertEquals(clock.now - 10.minutes, failing.cached(LadderFormat.DOUBLES)!!.fetchedAt)
    }
}

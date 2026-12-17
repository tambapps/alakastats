package com.tambapps.pokemon.alakastats.infrastructure.repository

import com.tambapps.pokemon.alakastats.domain.model.ShowdownBotCheck
import com.tambapps.pokemon.alakastats.infrastructure.repository.storage.entity.ShowdownPlayerCheckEntity
import io.github.xxfast.kstore.Codec
import io.github.xxfast.kstore.storeOf
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Clock
import kotlin.time.Instant

class HttpShowdownBotRepositoryTest {

    private class MemoryCodec<T : Any> : Codec<T> {
        var value: T? = null
        override suspend fun encode(value: T?) { this.value = value }
        override suspend fun decode(): T? = value
    }

    private val codec = MemoryCodec<Map<String, ShowdownPlayerCheckEntity>>()
    private val requestedIds = mutableListOf<String>()
    private var nowDays = 100L

    /** Showdown's profiles: the group of each account. The others have none */
    private var groups = mapOf("pcrlbot" to 10, "pimplupvgc" to 10, "mikenike93" to 1)
    private var failingIds = emptySet<String>()

    private val repository = HttpShowdownBotRepository(
        httpClient = HttpClient(MockEngine { request ->
            val id = request.url.toString().removePrefix("https://pokemonshowdown.com/users/").removeSuffix(".json")
            requestedIds.add(id)
            val group = groups[id]
            respond(
                """{"username":"$id","userid":"$id","group":${group ?: 0},"ratings":{}}""",
                status = when {
                    id in failingIds -> HttpStatusCode.TooManyRequests
                    group == null -> HttpStatusCode.NotFound
                    else -> HttpStatusCode.OK
                },
                headers = headersOf(HttpHeaders.ContentType, "application/json"),
            )
        }) {
            install(ContentNegotiation) { json(Json { ignoreUnknownKeys = true }) }
        },
        store = storeOf(codec, enableCache = false),
        clock = object : Clock {
            override fun now() = Instant.fromEpochSeconds(nowDays * 86_400)
        },
    )

    @Test
    fun theBotsAreTheAccountsOfShowdownsBotGroup() = runTest {
        val check = repository.check(listOf("PimplupVGC", "Mike-N-Ike93", "no account", "pcrlbot"))
        assertEquals(setOf("pimplupvgc", "pcrlbot"), check.bots)
        assertEquals(emptySet(), check.failed)
        assertEquals(setOf("pimplupvgc", "mikenike93", "noaccount", "pcrlbot"), requestedIds.toSet())
    }

    @Test
    fun aPlayerIsLookedUpOnceWhateverTheWayItsNameIsWritten() = runTest {
        repository.check(listOf("Mike-N-Ike93", "mikenike93", "MIKE N IKE 93"))
        repository.check(listOf("mike-n-ike93"))
        assertEquals(listOf("mikenike93"), requestedIds)
    }

    // an account may be marked as a bot after it was looked up
    @Test
    fun aPlayerIsLookedUpAgainAfterAWeek() = runTest {
        assertEquals(emptySet(), repository.check(listOf("mikenike93")).bots)
        groups = mapOf("mikenike93" to 10)
        nowDays += 6
        assertEquals(emptySet(), repository.check(listOf("mikenike93")).bots)
        nowDays += 1
        assertEquals(setOf("mikenike93"), repository.check(listOf("mikenike93")).bots)
        // and not a bot anymore
        groups = mapOf("mikenike93" to 1)
        nowDays += 7
        assertEquals(emptySet(), repository.check(listOf("mikenike93")).bots)
    }

    @Test
    fun aPlayerShowdownCouldntTellAboutIsLookedUpAgainNextTime() = runTest {
        failingIds = setOf("pcrlbot")
        val check = repository.check(listOf("pcrlbot", "pimplupvgc"))
        assertEquals(setOf("pimplupvgc"), check.bots)
        assertEquals(setOf("pcrlbot"), check.failed)
        failingIds = emptySet()
        assertEquals(setOf("pcrlbot", "pimplupvgc"), repository.check(listOf("pcrlbot", "pimplupvgc")).bots)
    }

    @Test
    fun aBotStaysOneWhenItCantBeLookedUpAgain() = runTest {
        repository.check(listOf("pcrlbot"))
        nowDays += 30
        failingIds = setOf("pcrlbot")
        assertEquals(setOf("pcrlbot"), repository.check(listOf("pcrlbot")).bots)
    }

    @Test
    fun theProgressStartsWithThePlayersAlreadyKnown() = runTest {
        repository.check(listOf("pcrlbot"))
        val progress = mutableListOf<ShowdownBotCheck>()
        repository.check(listOf("pcrlbot", "mikenike93"), progress::add)
        assertEquals(listOf(1, 2), progress.map { it.done })
        assertEquals(setOf("pcrlbot"), progress.first().bots)
    }
}

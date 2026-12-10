package com.tambapps.pokemon.alakastats.infrastructure.repository

import com.tambapps.pokemon.PokeStats
import com.tambapps.pokemon.alakastats.domain.model.RankChange
import com.tambapps.pokemon.alakastats.domain.model.SpreadShare
import com.tambapps.pokemon.alakastats.domain.model.UsageMatchup
import com.tambapps.pokemon.alakastats.domain.model.UsageRanking
import com.tambapps.pokemon.alakastats.domain.model.UsageShare
import com.tambapps.pokemon.alakastats.domain.model.UsualMega
import com.tambapps.pokemon.alakastats.domain.model.usageIdOf
import com.tambapps.pokemon.alakastats.infrastructure.repository.storage.entity.PokemonUsageCacheEntity
import com.tambapps.pokemon.alakastats.infrastructure.repository.storage.entity.UsageRankingCacheEntity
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

private const val RANKING_URL = "https://metaroll.app/api/v1/ranking.json"
private const val MEGAS_URL = "https://metaroll.app/api/v1/megas.json"
private const val RILLABOOM_URL = "https://metaroll.app/api/v1/pokemon/rillaboom.json"

class MetaRollChampionsUsageRepositoryTest {

    private class MemoryCodec<T : Any> : Codec<T> {
        var value: T? = null
        override suspend fun encode(value: T?) { this.value = value }
        override suspend fun decode(): T? = value
    }

    private class FixedClock(var now: Instant) : Clock {
        override fun now() = now
    }

    // as MetaRoll's API gives it, with fields the app doesn't read
    private val rankingJson = """
        {
          "version": 1,
          "game": "Pokémon Champions",
          "format": "doubles",
          "season": "M-9",
          "capturedAt": "2026-12-09T23:01:14.000Z",
          "comparedTo": "2026-12-08T23:01:11.000Z",
          "count": 4,
          "weekOf": "2026-12-02",
          "entries": [
            {"rank": 2, "id": "froslass", "name": "Froslass", "previousRank": 5, "weekRank": null, "spe": 32, "nat": "Timid", "forme": "Froslass-Mega"},
            {"rank": 1, "id": "rillaboom", "name": "Rillaboom", "previousRank": 1, "weekRank": 1, "spe": 13, "nat": "Adamant"},
            {"rank": 4, "id": "raichu", "name": "Raichu", "previousRank": 3},
            {"rank": 3, "id": "charizard", "name": "Charizard", "previousRank": null, "weekRank": 2}
          ]
        }
    """.trimIndent()

    private val megasJson = """
        {
          "version": 1,
          "entries": [
            {"id": "froslass", "name": "Froslass", "forme": "Froslass-Mega", "stone": "Froslassite", "percent": 41.2},
            {"id": "charizard", "name": "Charizard", "forme": "Charizard-Mega-X", "stone": "Charizardite X", "percent": 12.5},
            {"id": "charizard", "name": "Charizard", "forme": "Charizard-Mega-Y", "stone": "Charizardite Y", "percent": 80.1},
            {"id": "raichu", "name": "Raichu", "forme": "Raichu-Mega-X", "stone": "Raichunite X", "percent": 30.0}
          ]
        }
    """.trimIndent()

    private val rillaboomJson = """
        {
          "version": 1,
          "season": "M-9",
          "capturedAt": "2026-12-09T23:01:14.000Z",
          "entry": {
            "id": "rillaboom", "name": "Rillaboom", "rank": 1, "previousRank": 1,
            "abilities": [{"name": "Grassy Surge", "percent": 100.0}],
            "items": [{"name": "Assault Vest", "percent": 80.2}, {"name": "Miracle Seed", "percent": 8.8}],
            "moves": [{"name": "Grassy Glide", "percent": 98.5}],
            "natures": [{"name": "Adamant", "percent": 89.9}],
            "teammates": [{"name": "Heatran", "percent": null}, {"name": "Sneasler", "percent": null}],
            "spreads": [{"statPoints": {"hp": 32, "atk": 15, "def": 1, "spa": 2, "spd": 6, "spe": 13}, "percent": 6.3}],
            "matchups": {
              "beats": ["Heatran", "Sneasler"],
              "beatsWith": [{"name": "Wood Hammer", "percent": 44.9}],
              "losesTo": ["Incineroar"],
              "beatenBy": [{"name": "Heat Wave", "percent": 13.3}],
              "beatsGames": [34131]
            },
            "confidence": {"formGuessed": false},
            "rankHistory": [{"d": "2026-12-02", "r": 1}]
          }
        }
    """.trimIndent()

    private class Response(val status: HttpStatusCode, val body: String)

    private val responses = mutableMapOf(
        RANKING_URL to Response(HttpStatusCode.OK, rankingJson),
        MEGAS_URL to Response(HttpStatusCode.OK, megasJson),
        RILLABOOM_URL to Response(HttpStatusCode.OK, rillaboomJson),
    )
    private val rankingCodec = MemoryCodec<UsageRankingCacheEntity>()
    private val pokemonCodecs = mutableMapOf<String, MemoryCodec<PokemonUsageCacheEntity>>()
    private val clock = FixedClock(Instant.parse("2026-12-10T10:00:00Z"))
    private val requestedUrls = mutableListOf<String>()
    private var cacheControl: String? = "public, max-age=120"

    // a new one as when the app is opened again: only what's on the device remains
    private fun repository() = MetaRollChampionsUsageRepository(
        httpClient = HttpClient(MockEngine { request ->
            val url = request.url.toString()
            requestedUrls += url
            val response = responses[url] ?: Response(HttpStatusCode.NotFound, "")
            respond(
                response.body,
                response.status,
                cacheControl?.let { headersOf(HttpHeaders.CacheControl, it) } ?: headersOf(),
            )
        }),
        json = Json { ignoreUnknownKeys = true },
        rankingStore = { storeOf(rankingCodec, enableCache = false) },
        pokemonStore = { id -> storeOf(pokemonCodecs.getOrPut(id) { MemoryCodec() }, enableCache = false) },
        clock = clock,
    )

    private suspend fun fetchRanking(): UsageRanking = repository().fetchRanking().getOrNull()!!.value

    private suspend fun fetchedRanking() = fetchRanking().pokemons.associateBy { it.id }

    @Test
    fun theRankingIsFetchedWithoutTheUsageOfEachPokemon() = runTest {
        fetchRanking()
        assertEquals(setOf(RANKING_URL, MEGAS_URL), requestedUrls.toSet())
        assertEquals(2, requestedUrls.size)
    }

    @Test
    fun thePokemonAreSortedByRank() = runTest {
        val ranking = fetchRanking()
        assertEquals("M-9", ranking.season)
        assertEquals(Instant.parse("2026-12-09T23:01:14Z"), ranking.capturedAt)
        assertEquals(listOf("Rillaboom", "Froslass", "Charizard", "Raichu"), ranking.pokemons.map { it.name })
        assertEquals(listOf(1, 2, 3, 4), ranking.pokemons.map { it.rank })
    }

    @Test
    fun thePlacesGainedOrLostAreThoseSinceTheDayBeforeAndTheWeekBefore() = runTest {
        val pokemons = fetchedRanking()
        assertEquals(RankChange.Moved(0), pokemons.getValue("rillaboom").dayChange)
        assertEquals(RankChange.Moved(3), pokemons.getValue("froslass").dayChange)
        assertEquals(RankChange.Moved(-1), pokemons.getValue("raichu").dayChange)
        assertEquals(RankChange.Moved(-1), pokemons.getValue("charizard").weekChange)
    }

    @Test
    fun aNullRankIsANewArrivalAndAMissingOneIsUnknown() = runTest {
        val pokemons = fetchedRanking()
        assertEquals(RankChange.New, pokemons.getValue("charizard").dayChange)
        assertEquals(RankChange.New, pokemons.getValue("froslass").weekChange)
        assertEquals(RankChange.Unknown, pokemons.getValue("raichu").weekChange)
    }

    @Test
    fun theUsualMegaIsTheMostHeldStoneOfAPokemonUsuallyHoldingIt() = runTest {
        val pokemons = fetchedRanking()
        assertEquals(UsualMega("Charizard-Mega-Y", 80.1), pokemons.getValue("charizard").mega)
        // less than half, but the ranking tells it's the usual form
        assertEquals(UsualMega("Froslass-Mega", 41.2), pokemons.getValue("froslass").mega)
        assertNull(pokemons.getValue("raichu").mega)
        assertNull(pokemons.getValue("rillaboom").mega)
    }

    @Test
    fun withoutTheMegasTheUsualOneIsTheRankings() = runTest {
        responses[MEGAS_URL] = Response(HttpStatusCode.NotFound, "")
        val pokemons = fetchedRanking()
        assertEquals(4, pokemons.size)
        assertEquals(UsualMega("Froslass-Mega", null), pokemons.getValue("froslass").mega)
        assertNull(pokemons.getValue("charizard").mega)
    }

    @Test
    fun theRankingDoesWithoutUnexpectedMegas() = runTest {
        responses[MEGAS_URL] = Response(HttpStatusCode.OK, """{"entries": [{"species": "froslass"}]}""")
        assertEquals(4, fetchedRanking().size)
    }

    @Test
    fun theUsageOfAPokemonIsFetchedByItsId() = runTest {
        repository().fetchPokemon("Rillaboom")
        assertEquals(listOf(RILLABOOM_URL), requestedUrls)
    }

    @Test
    fun theUsageOfAPokemonIsParsed() = runTest {
        val usage = repository().fetchPokemon("rillaboom").getOrNull()!!.value
        assertEquals("Rillaboom", usage.name)
        assertEquals(1, usage.rank)
        assertEquals(RankChange.Moved(0), usage.dayChange)
        assertEquals("M-9", usage.season)
        assertEquals(listOf(UsageShare("Grassy Glide", 98.5)), usage.moves)
        assertEquals(listOf(UsageShare("Assault Vest", 80.2), UsageShare("Miracle Seed", 8.8)), usage.items)
        assertEquals(listOf(UsageShare("Grassy Surge", 100.0)), usage.abilities)
        assertEquals(listOf(UsageShare("Adamant", 89.9)), usage.natures)
        assertEquals(
            listOf(
                SpreadShare(
                    PokeStats(hp = 32, attack = 15, defense = 1, specialAttack = 2, specialDefense = 6, speed = 13),
                    6.3,
                )
            ),
            usage.spreads,
        )
        assertEquals(listOf("Heatran", "Sneasler"), usage.teammates)
    }

    @Test
    fun theMatchupsComeWithTheirFiguresWhenGiven() = runTest {
        val usage = repository().fetchPokemon("rillaboom").getOrNull()!!.value
        assertEquals(listOf(UsageMatchup("Heatran", 34131), UsageMatchup("Sneasler", null)), usage.beats)
        assertEquals(listOf(UsageShare("Wood Hammer", 44.9)), usage.beatsWith)
        assertEquals(listOf(UsageMatchup("Incineroar", null)), usage.losesTo)
        assertEquals(listOf(UsageShare("Heat Wave", 13.3)), usage.beatenBy)
    }

    @Test
    fun aPokemonWithoutAnyDetailIsParsed() = runTest {
        responses[RILLABOOM_URL] = Response(
            HttpStatusCode.OK,
            """{"capturedAt": "2026-12-09T23:01:14.000Z", "entry": {"id": "rillaboom", "name": "Rillaboom", "rank": 288}}""",
        )
        val usage = repository().fetchPokemon("rillaboom").getOrNull()!!.value
        assertEquals(RankChange.Unknown, usage.dayChange)
        assertNull(usage.season)
        assertTrue(usage.moves.isEmpty() && usage.spreads.isEmpty() && usage.beats.isEmpty() && usage.losesTo.isEmpty())
    }

    @Test
    fun aPokemonThatIsntRankedIsToldSo() = runTest {
        val error = repository().fetchPokemon("missingno").leftOrNull()!!
        assertEquals("This Pokémon isn't in the usage ranking", error.message)
    }

    @Test
    fun theOtherErrorsTellWhatHappened() = runTest {
        responses[RILLABOOM_URL] = Response(HttpStatusCode.BadGateway, "")
        responses[RANKING_URL] = Response(HttpStatusCode.BadGateway, "")
        assertTrue("502" in repository().fetchPokemon("rillaboom").leftOrNull()!!.message)
        assertTrue("502" in repository().fetchRanking().leftOrNull()!!.message)
    }

    @Test
    fun theUsageIsKeptForAsLongAsTheApiAsks() = runTest {
        val ranking = repository().fetchRanking().getOrNull()!!
        val pokemon = repository().fetchPokemon("rillaboom").getOrNull()!!
        for (fetched in listOf(ranking, pokemon)) {
            assertEquals(120.seconds, fetched.maxAge)
            assertTrue(fetched.isFresh(clock.now + 1.minutes))
            assertFalse(fetched.isFresh(clock.now + 2.minutes))
        }
    }

    @Test
    fun withoutCacheControlTheUsageIsKeptFiveMinutes() = runTest {
        cacheControl = null
        assertEquals(300.seconds, repository().fetchRanking().getOrNull()!!.maxAge)
    }

    @Test
    fun theFetchedRankingIsKeptOnTheDevice() = runTest {
        assertNull(repository().cachedRanking())
        val fetched = repository().fetchRanking().getOrNull()!!
        assertEquals(fetched, repository().cachedRanking())
        assertEquals(clock.now, fetched.fetchedAt)
    }

    @Test
    fun theFetchedUsageOfAPokemonIsKeptOnTheDevice() = runTest {
        assertNull(repository().cachedPokemon("rillaboom"))
        val fetched = repository().fetchPokemon("rillaboom").getOrNull()!!
        assertEquals(fetched, repository().cachedPokemon("rillaboom"))
        assertNull(repository().cachedPokemon("heatran"))
    }

    @Test
    fun aFailedFetchKeepsWhatWasDownloadedBefore() = runTest {
        repository().fetchRanking()
        repository().fetchPokemon("rillaboom")
        val fetchedAt = clock.now
        clock.now += 10.minutes
        responses.clear()
        val failing = repository()
        assertTrue(failing.fetchRanking().isLeft())
        assertTrue(failing.fetchPokemon("rillaboom").isLeft())
        assertEquals(fetchedAt, failing.cachedRanking()!!.fetchedAt)
        assertEquals(fetchedAt, failing.cachedPokemon("rillaboom")!!.fetchedAt)
    }

    @Test
    fun theIdOfAPokemonIsItsNameWithHyphens() {
        assertEquals("rillaboom", usageIdOf("Rillaboom"))
        assertEquals("indeedee-f", usageIdOf("Indeedee-F"))
        assertEquals("mr-mime", usageIdOf("Mr. Mime"))
        assertEquals("tauros-paldea-aqua", usageIdOf("Tauros-Paldea-Aqua"))
        // nothing that could change the URL asked to the API
        assertEquals("all", usageIdOf("../all"))
    }
}

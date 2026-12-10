package com.tambapps.pokemon.alakastats.ui.screen.championsusage

import arrow.core.Either
import arrow.core.left
import arrow.core.right
import com.tambapps.pokemon.alakastats.domain.error.GetPokemonDataError
import com.tambapps.pokemon.alakastats.domain.error.LoadChampionsUsageError
import com.tambapps.pokemon.alakastats.domain.model.Cached
import com.tambapps.pokemon.alakastats.domain.model.Pokedex
import com.tambapps.pokemon.alakastats.domain.model.PokemonUsage
import com.tambapps.pokemon.alakastats.domain.model.RankChange
import com.tambapps.pokemon.alakastats.domain.model.RankedPokemon
import com.tambapps.pokemon.alakastats.domain.model.UsageRanking
import com.tambapps.pokemon.alakastats.domain.repository.ChampionsUsageRepository
import com.tambapps.pokemon.alakastats.domain.repository.PokedexRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

@OptIn(ExperimentalCoroutinesApi::class)
class ChampionsUsageViewModelTest {

    private val now = Instant.parse("2026-12-10T10:00:00Z")

    private val clock = object : Clock {
        override fun now() = now
    }

    private class FakeRepository(
        var keptRanking: Cached<UsageRanking>? = null,
        var keptPokemon: Cached<PokemonUsage>? = null,
        var rankingResult: Either<LoadChampionsUsageError, Cached<UsageRanking>> = LoadChampionsUsageError("not expected").left(),
        var pokemonResult: Either<LoadChampionsUsageError, Cached<PokemonUsage>> = LoadChampionsUsageError("not expected").left(),
    ) : ChampionsUsageRepository {
        var fetches = 0
        val askedIds = mutableListOf<String>()

        override suspend fun cachedRanking() = keptRanking
        override suspend fun fetchRanking() = rankingResult.also { fetches++ }
        override suspend fun cachedPokemon(id: String) = keptPokemon.also { askedIds += id }
        override suspend fun fetchPokemon(id: String) = pokemonResult.also { fetches++; askedIds += id }
    }

    // the Pokédex is a resource of the app, which isn't there on the JVM: see UsageNamesTest
    private object NoPokedex : PokedexRepository {
        override suspend fun getPokedex(): Either<GetPokemonDataError, Pokedex> = GetPokemonDataError("no Pokédex").left()
    }

    private fun ranked(
        rank: Int,
        name: String,
        dayChange: RankChange = RankChange.Unknown,
        weekChange: RankChange = RankChange.Unknown,
    ) = RankedPokemon(rank, name.lowercase(), name, dayChange, weekChange, mega = null)

    private fun ranking(vararg pokemons: RankedPokemon) = UsageRanking("M-9", now, pokemons.toList())

    private fun <T> fresh(value: T) = Cached(value, fetchedAt = now - 1.minutes, maxAge = 5.minutes)

    private fun <T> old(value: T) = Cached(value, fetchedAt = now - 10.minutes, maxAge = 5.minutes)

    private fun usage(name: String = "Rillaboom") = PokemonUsage(
        id = name.lowercase(), name = name, rank = 1, dayChange = RankChange.Unknown, season = "M-9", capturedAt = now,
        moves = emptyList(), items = emptyList(), abilities = emptyList(), natures = emptyList(), spreads = emptyList(),
        teammates = emptyList(), beats = emptyList(), beatsWith = emptyList(), losesTo = emptyList(), beatenBy = emptyList(),
    )

    private fun viewModel(repository: FakeRepository) = ChampionsUsageViewModel(repository, NoPokedex, clock)

    private fun pokemonViewModel(repository: FakeRepository) = PokemonUsageViewModel("rillaboom", repository, NoPokedex, clock)

    @BeforeTest
    fun setMainDispatcher() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest
    fun resetMainDispatcher() = Dispatchers.resetMain()

    @Test
    fun aRankingThatIsFreshIsntFetchedAgain() {
        val repository = FakeRepository(keptRanking = fresh(ranking(ranked(1, "Rillaboom"))))
        val viewModel = viewModel(repository)
        assertEquals(listOf("Rillaboom"), viewModel.shownPokemons.map { it.ranked.name })
        assertEquals(0, repository.fetches)
        assertFalse(viewModel.isFetching)
        assertNull(viewModel.error)
    }

    @Test
    fun anOldRankingIsFetchedAgain() {
        val repository = FakeRepository(
            keptRanking = old(ranking(ranked(1, "Rillaboom"))),
            rankingResult = fresh(ranking(ranked(1, "Heatran"))).right(),
        )
        assertEquals(listOf("Heatran"), viewModel(repository).shownPokemons.map { it.ranked.name })
        assertEquals(1, repository.fetches)
    }

    @Test
    fun theOldRankingStaysWhenTheNewOneCantBeFetched() {
        val repository = FakeRepository(
            keptRanking = old(ranking(ranked(1, "Rillaboom"))),
            rankingResult = LoadChampionsUsageError("no network").left(),
        )
        val viewModel = viewModel(repository)
        assertEquals("no network", viewModel.error)
        assertEquals(listOf("Rillaboom"), viewModel.shownPokemons.map { it.ranked.name })
        assertFalse(viewModel.isFetching)
    }

    @Test
    fun aFailedFetchCanBeRetried() {
        val repository = FakeRepository(rankingResult = LoadChampionsUsageError("no network").left())
        val viewModel = viewModel(repository)
        assertNull(viewModel.ranking)
        assertEquals("no network", viewModel.error)

        repository.rankingResult = fresh(ranking(ranked(1, "Rillaboom"))).right()
        viewModel.retry()
        assertNull(viewModel.error)
        assertEquals(1, viewModel.ranking?.pokemons?.size)
    }

    @Test
    fun thePokemonAreFilteredByName() {
        val viewModel = viewModel(
            FakeRepository(
                keptRanking = fresh(ranking(ranked(1, "Rillaboom"), ranked(2, "Tauros-Paldea-Aqua"), ranked(3, "Tauros")))
            )
        )
        assertEquals(listOf(1, 2, 3), viewModel.shownPokemons.map { it.ranked.rank })
        viewModel.query = "RILLA"
        assertEquals(listOf(1), viewModel.shownPokemons.map { it.ranked.rank })
        // whatever the dashes and spaces
        viewModel.query = " tauros paldea "
        assertEquals(listOf(2), viewModel.shownPokemons.map { it.ranked.rank })
        viewModel.query = "missingno"
        assertTrue(viewModel.shownPokemons.isEmpty())
    }

    @Test
    fun theColumnsOfTheRankChangesAreOnlyThereWhenTheyAreKnown() {
        val unknown = viewModel(FakeRepository(keptRanking = fresh(ranking(ranked(1, "Rillaboom")))))
        assertFalse(unknown.hasDayChanges)
        assertFalse(unknown.hasWeekChanges)

        val known = viewModel(
            FakeRepository(
                keptRanking = fresh(ranking(ranked(1, "Rillaboom"), ranked(2, "Heatran", dayChange = RankChange.New)))
            )
        )
        assertTrue(known.hasDayChanges)
        assertFalse(known.hasWeekChanges)
    }

    @Test
    fun theUsageOfAPokemonThatIsFreshIsntFetchedAgain() {
        val repository = FakeRepository(keptPokemon = fresh(usage()))
        val viewModel = pokemonViewModel(repository)
        assertEquals("Rillaboom", viewModel.usage?.name)
        assertEquals(0, repository.fetches)
        assertEquals(listOf("rillaboom"), repository.askedIds)
    }

    @Test
    fun theOldUsageOfAPokemonStaysWhenTheNewOneCantBeFetched() {
        val repository = FakeRepository(
            keptPokemon = old(usage()),
            pokemonResult = LoadChampionsUsageError("no network").left(),
        )
        val viewModel = pokemonViewModel(repository)
        assertEquals("no network", viewModel.error)
        assertEquals("Rillaboom", viewModel.usage?.name)
        assertEquals(1, repository.fetches)
    }

    @Test
    fun aFailedFetchOfAPokemonCanBeRetried() {
        val repository = FakeRepository(pokemonResult = LoadChampionsUsageError("no network").left())
        val viewModel = pokemonViewModel(repository)
        assertNull(viewModel.usage)
        assertEquals("no network", viewModel.error)
        // named after its id meanwhile
        assertEquals("Rillaboom", viewModel.pokemonName.displayName)

        repository.pokemonResult = fresh(usage()).right()
        viewModel.retry()
        assertNull(viewModel.error)
        assertEquals("Rillaboom", viewModel.usage?.name)
    }

    @Test
    fun withoutAPokedexTheNamesAreShownWithoutALink() {
        val names = UsageNames(null)
        assertNull(names.pokemon("Rillaboom").species)
        assertNull(names.move("Grassy Glide"))
        assertNull(names.ability("Grassy Surge"))
    }
}

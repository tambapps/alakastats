package com.tambapps.pokemon.alakastats.ui.screen.ladder

import arrow.core.Either
import arrow.core.left
import arrow.core.right
import com.tambapps.pokemon.alakastats.domain.error.LoadTrainerLadderError
import com.tambapps.pokemon.alakastats.domain.model.Cached
import com.tambapps.pokemon.alakastats.domain.model.LadderFormat
import com.tambapps.pokemon.alakastats.domain.model.LadderTrainer
import com.tambapps.pokemon.alakastats.domain.model.RatingZone
import com.tambapps.pokemon.alakastats.domain.model.TrainerLadder
import com.tambapps.pokemon.alakastats.domain.repository.TrainerLadderRepository
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

@OptIn(ExperimentalCoroutinesApi::class)
class LadderViewModelTest {

    private val now = Instant.parse("2026-12-09T10:00:00Z")

    private fun trainer(rank: Int, country: String = "Japan", countryIso: String? = null) = LadderTrainer(
        rank = rank, id = "t$rank", name = "Trainer $rank", rating = 2000.0 - rank / 10.0,
        wins = 10, losses = 5, draws = 0, games = 15, winRate = 66.7, country = country, countryIso = countryIso, language = null,
    )

    private class FakeRepository(private val ladder: Cached<TrainerLadder>) : TrainerLadderRepository {
        override suspend fun cached(format: LadderFormat) = ladder
        override suspend fun fetch(format: LadderFormat): Either<LoadTrainerLadderError, Cached<TrainerLadder>> = ladder.right()
    }

    private class FakeClock(var now: Instant) : Clock {
        override fun now() = now
    }

    /** Keeps what it fetches for 5 minutes, as MetaRoll's API asks */
    private inner class FetchingRepository(private val clock: Clock) : TrainerLadderRepository {
        private var cached: Cached<TrainerLadder>? = null
        var fetches = 0
        var fails = false
        /** Fetches wait for it, if any */
        var gate: CompletableDeferred<Unit>? = null

        override suspend fun cached(format: LadderFormat) = cached

        override suspend fun fetch(format: LadderFormat): Either<LoadTrainerLadderError, Cached<TrainerLadder>> {
            fetches++
            gate?.await()
            if (fails) return LoadTrainerLadderError("no connection", Exception()).left()
            // as many trainers as fetches, to tell them apart
            return Cached(
                TrainerLadder(format, "M-9", clock.now(), (1..fetches).map(::trainer)), clock.now(), 5.minutes
            ).also { cached = it }.right()
        }
    }

    private fun viewModel(trainers: List<LadderTrainer>) = LadderViewModel(
        FakeRepository(
            Cached(
                TrainerLadder(LadderFormat.DOUBLES, "M-9", now, trainers),
                fetchedAt = now,
                maxAge = 5.minutes,
            )
        ),
        clock = object : kotlin.time.Clock {
            override fun now() = now
        },
    )

    @BeforeTest
    fun setMainDispatcher() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest
    fun resetMainDispatcher() = Dispatchers.resetMain()

    @Test
    fun theCutoffsAreTheRatingsAtTheirPlaces() {
        val viewModel = viewModel((1..1000).map(::trainer))
        assertEquals(
            listOf(
                LadderCutoff(100, 1990.0),
                LadderCutoff(CHAMPIONS_CUTOFF_RANK, 1970.0),
                LadderCutoff(500, 1950.0),
                LadderCutoff(1000, 1900.0),
            ),
            viewModel.cutoffs,
        )
    }

    @Test
    fun theCutoffsAreOnlyThoseOfThePlacesTheLadderHas() {
        assertEquals(listOf(100, CHAMPIONS_CUTOFF_RANK), viewModel((1..400).map(::trainer)).cutoffs.map { it.rank })
    }

    @Test
    fun theCutoffsDontDependOnTheFilters() {
        val viewModel = viewModel((1..1000).map { trainer(it, if (it % 2 == 0) "Japan" else "USA") })
        viewModel.place = PlaceFilter.Country("USA")
        assertEquals(1970.0, viewModel.cutoffs.single { it.rank == CHAMPIONS_CUTOFF_RANK }.rating)
    }

    @Test
    fun thePlacesAreTheZonesThenTheCountries() {
        val viewModel = viewModel(
            listOf(
                trainer(1, "Japan", "jp"), trainer(2, "Japan", "jp"), trainer(3, "Japan", "jp"),
                trainer(4, "France", "fr"), trainer(5, "UK", "gb"), trainer(6, "France", "fr"),
                trainer(7, "USA", "us"), trainer(8, "Other", null),
            )
        )
        assertEquals(
            listOf(
                // no trainer is from Latin America
                LadderPlace(PlaceFilter.Zone(RatingZone.NORTH_AMERICA), null, 1),
                LadderPlace(PlaceFilter.Zone(RatingZone.EUROPE), null, 3),
                LadderPlace(PlaceFilter.Country("Japan"), "jp", 3),
                LadderPlace(PlaceFilter.Country("France"), "fr", 2),
                LadderPlace(PlaceFilter.Country("Other"), null, 1),
                LadderPlace(PlaceFilter.Country("UK"), "gb", 1),
                LadderPlace(PlaceFilter.Country("USA"), "us", 1),
            ),
            viewModel.places,
        )
    }

    @Test
    fun aZoneShowsTheTrainersOfAllItsCountries() {
        val viewModel = viewModel(
            listOf(
                trainer(1, "USA", "us"), trainer(2, "Mexico", "mx"), trainer(3, "Canada", "ca"),
                trainer(4, "Brazil", "br"), trainer(5, "Italy", "it"), trainer(6, "Other", null),
            )
        )
        viewModel.place = PlaceFilter.Zone(RatingZone.NORTH_AMERICA)
        assertEquals(listOf(1, 3), viewModel.shownTrainers.map { it.rank })
        viewModel.place = PlaceFilter.Zone(RatingZone.LATIN_AMERICA)
        assertEquals(listOf(2, 4), viewModel.shownTrainers.map { it.rank })
        viewModel.place = PlaceFilter.Country("Italy")
        assertEquals(listOf(5), viewModel.shownTrainers.map { it.rank })
        viewModel.place = null
        assertEquals(6, viewModel.shownTrainers.size)
    }

    @Test
    fun refreshingDoesntDownloadTheLadderBeforeTheApiAllowsIt() = runTest {
        val clock = FakeClock(now)
        val repository = FetchingRepository(clock)
        val viewModel = LadderViewModel(repository, clock)
        clock.now += 4.minutes
        viewModel.refresh()
        assertTrue(viewModel.isRefreshing)
        advanceUntilIdle()
        assertFalse(viewModel.isRefreshing)
        assertEquals(1, repository.fetches)
        assertEquals(1, viewModel.shownTrainers.size)
    }

    @Test
    fun refreshingDownloadsAnOlderLadder() = runTest {
        val clock = FakeClock(now)
        val repository = FetchingRepository(clock)
        val viewModel = LadderViewModel(repository, clock)
        clock.now += 5.minutes
        val gate = CompletableDeferred<Unit>().also { repository.gate = it }
        viewModel.refresh()
        advanceUntilIdle()
        // the ladder stays shown meanwhile
        assertTrue(viewModel.isRefreshing)
        assertEquals(1, viewModel.shownTrainers.size)
        // not twice at once
        viewModel.refresh()
        gate.complete(Unit)
        advanceUntilIdle()
        assertFalse(viewModel.isRefreshing)
        assertFalse(viewModel.isFetching)
        assertEquals(2, repository.fetches)
        assertEquals(2, viewModel.shownTrainers.size)
    }

    @Test
    fun aFailedRefreshKeepsTheLadderShown() = runTest {
        val clock = FakeClock(now)
        val repository = FetchingRepository(clock)
        val viewModel = LadderViewModel(repository, clock)
        clock.now += 5.minutes
        repository.fails = true
        viewModel.refresh()
        advanceUntilIdle()
        assertFalse(viewModel.isRefreshing)
        assertEquals("no connection", viewModel.error)
        assertEquals(1, viewModel.shownTrainers.size)
    }

    @Test
    fun refreshingWaitsForTheLadderAlreadyLoading() = runTest {
        val clock = FakeClock(now)
        val repository = FetchingRepository(clock)
        val gate = CompletableDeferred<Unit>().also { repository.gate = it }
        val viewModel = LadderViewModel(repository, clock)
        viewModel.refresh()
        advanceUntilIdle()
        assertTrue(viewModel.isRefreshing)
        gate.complete(Unit)
        advanceUntilIdle()
        assertFalse(viewModel.isRefreshing)
        assertEquals(1, repository.fetches)
    }

    @Test
    fun switchingTheLadderEndsTheRefresh() = runTest {
        val clock = FakeClock(now)
        val repository = FetchingRepository(clock)
        val viewModel = LadderViewModel(repository, clock)
        clock.now += 5.minutes
        repository.gate = CompletableDeferred()
        viewModel.refresh()
        viewModel.selectFormat(LadderFormat.SINGLES)
        advanceUntilIdle()
        assertFalse(viewModel.isRefreshing)
        // the other ladder is still loading
        assertTrue(viewModel.isFetching)
    }
}

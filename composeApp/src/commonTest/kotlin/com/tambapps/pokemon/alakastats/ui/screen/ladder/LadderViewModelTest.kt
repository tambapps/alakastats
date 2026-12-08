package com.tambapps.pokemon.alakastats.ui.screen.ladder

import arrow.core.Either
import arrow.core.right
import com.tambapps.pokemon.alakastats.domain.error.LoadTrainerLadderError
import com.tambapps.pokemon.alakastats.domain.model.CachedTrainerLadder
import com.tambapps.pokemon.alakastats.domain.model.LadderFormat
import com.tambapps.pokemon.alakastats.domain.model.LadderTrainer
import com.tambapps.pokemon.alakastats.domain.model.TrainerLadder
import com.tambapps.pokemon.alakastats.domain.repository.TrainerLadderRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

@OptIn(ExperimentalCoroutinesApi::class)
class LadderViewModelTest {

    private val now = Instant.parse("2026-12-09T10:00:00Z")

    private fun trainer(rank: Int, country: String = "Japan") = LadderTrainer(
        rank = rank, previousRank = null, id = "t$rank", name = "Trainer $rank", rating = 2000.0 - rank / 10.0,
        wins = 10, losses = 5, draws = 0, games = 15, winRate = 66.7, country = country, countryIso = null, language = null,
    )

    private class FakeRepository(private val ladder: CachedTrainerLadder) : TrainerLadderRepository {
        override suspend fun cached(format: LadderFormat) = ladder
        override suspend fun fetch(format: LadderFormat): Either<LoadTrainerLadderError, CachedTrainerLadder> = ladder.right()
    }

    private fun viewModel(trainers: List<LadderTrainer>) = LadderViewModel(
        FakeRepository(
            CachedTrainerLadder(
                TrainerLadder(LadderFormat.DOUBLES, "M-9", now, null, trainers),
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
        viewModel.country = "USA"
        assertEquals(1970.0, viewModel.cutoffs.single { it.rank == CHAMPIONS_CUTOFF_RANK }.rating)
    }
}

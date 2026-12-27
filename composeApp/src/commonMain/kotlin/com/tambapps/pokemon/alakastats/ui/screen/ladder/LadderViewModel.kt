package com.tambapps.pokemon.alakastats.ui.screen.ladder

import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.tambapps.pokemon.alakastats.domain.model.LadderFormat
import com.tambapps.pokemon.alakastats.domain.model.LadderTrainer
import com.tambapps.pokemon.alakastats.domain.model.RatingZone
import com.tambapps.pokemon.alakastats.domain.model.TrainerLadder
import com.tambapps.pokemon.alakastats.domain.repository.TrainerLadderRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.time.Clock
import kotlin.time.Duration.Companion.milliseconds

/** The rank MetaRoll calls the Champions rank cutoff: the game shows the top 300 */
const val CHAMPIONS_CUTOFF_RANK = 300

/** The places the cutoffs are given for, the Champions one included */
private val CUTOFF_RANKS = listOf(100, CHAMPIONS_CUTOFF_RANK, 500, 1000)

private val MIN_REFRESH = 500.milliseconds

/** The rating needed to hold a place: the one of the trainer at it */
data class LadderCutoff(val rank: Int, val rating: Double)

/** Where the trainers shown are from */
sealed interface PlaceFilter {
    val displayedName: String

    fun matches(trainer: LadderTrainer): Boolean

    data class Zone(val zone: RatingZone) : PlaceFilter {
        override val displayedName get() = zone.displayedName
        override fun matches(trainer: LadderTrainer) = trainer.countryIso in zone
    }

    data class Country(val name: String) : PlaceFilter {
        override val displayedName get() = name
        override fun matches(trainer: LadderTrainer) = trainer.country == name
    }
}

/**
 * A zone or a country of the ladder's trainers, with how many there are
 *
 * @property iso the country's ISO 3166-1 alpha-2 code, null for a zone and for the regions the game doesn't name (Other)
 */
data class LadderPlace(val filter: PlaceFilter, val iso: String?, val trainers: Int)

/**
 * The top trainers of Pokémon Champions' ladders. The ladder kept on the device shows at once, and is only downloaded
 * again once older than what the API asks to keep it for
 */
class LadderViewModel(
    private val repository: TrainerLadderRepository,
    private val clock: Clock = Clock.System,
) : ViewModel() {

    var format by mutableStateOf(LadderFormat.DOUBLES)
        private set

    /** Null until loaded, or when it couldn't be downloaded and none was kept */
    var ladder by mutableStateOf<TrainerLadder?>(null)
        private set

    /** Whether the ladder is being downloaded */
    var isFetching by mutableStateOf(false)
        private set

    /** Whether the user asked for a [refresh] that isn't over */
    var isRefreshing by mutableStateOf(false)
        private set

    /** Why the last download failed, null if it didn't */
    var error by mutableStateOf<String?>(null)
        private set

    /** Filters the trainers by name */
    var query by mutableStateOf("")

    /** Filters the trainers by zone or country, null for all */
    var place by mutableStateOf<PlaceFilter?>(null)

    /** The zones the ladder's trainers are from, then their countries, the most represented first */
    val places: List<LadderPlace> by derivedStateOf {
        val trainers = ladder?.trainers.orEmpty()
        val zones = RatingZone.entries
            .map { PlaceFilter.Zone(it) }
            .map { zone -> LadderPlace(zone, iso = null, trainers = trainers.count(zone::matches)) }
            .filter { it.trainers > 0 }
        val countries = trainers
            .filter { it.country != null }
            .groupBy { it.country!! }
            .map { (name, trainers) ->
                LadderPlace(PlaceFilter.Country(name), trainers.firstNotNullOfOrNull { it.countryIso }, trainers.size)
            }
            .sortedWith(compareByDescending<LadderPlace> { it.trainers }.thenBy { it.filter.displayedName })
        zones + countries
    }

    /** Of the whole ladder, whatever the filters, for the places it has */
    val cutoffs: List<LadderCutoff> by derivedStateOf {
        val ratingByRank = ladder?.trainers.orEmpty().associate { it.rank to it.rating }
        CUTOFF_RANKS.mapNotNull { rank -> ratingByRank[rank]?.let { LadderCutoff(rank, it) } }
    }

    val shownTrainers: List<LadderTrainer> by derivedStateOf {
        val query = query.trim()
        val place = place
        ladder?.trainers.orEmpty().filter { trainer ->
            (place == null || place.matches(trainer)) &&
                (query.isEmpty() || trainer.name.contains(query, ignoreCase = true))
        }
    }

    private var loadJob: Job? = null

    init {
        load()
    }

    fun selectFormat(newFormat: LadderFormat) {
        if (newFormat == format) return
        format = newFormat
        load()
    }

    /** After a failed download */
    fun retry() = load()

    /**
     * At the user's request: the ladder stays shown meanwhile. As otherwise, it's only downloaded again once older than
     * what the API asks to keep it for
     */
    fun refresh() {
        if (isRefreshing) return
        isRefreshing = true
        // one already loading isn't loaded twice
        val job = loadJob?.takeIf { it.isActive } ?: viewModelScope.launch { update(format) }.also { loadJob = it }
        viewModelScope.launch {
            // even when there's nothing to download, for the indicator not to just blink
            delay(MIN_REFRESH)
            job.join()
            isRefreshing = false
        }
    }

    private fun load() {
        loadJob?.cancel()
        val format = format
        ladder = null
        isFetching = false
        loadJob = viewModelScope.launch { update(format) }
    }

    private suspend fun update(format: LadderFormat) {
        error = null
        val cached = repository.cached(format)
        if (cached != null) {
            ladder = cached.value
            if (cached.isFresh(clock.now())) return
        }
        isFetching = true
        try {
            repository.fetch(format).fold(
                ifLeft = { error = it.message },
                ifRight = { ladder = it.value },
            )
        } finally {
            // a cancelled load leaves it to the one replacing it
            if (currentCoroutineContext().isActive) isFetching = false
        }
    }
}

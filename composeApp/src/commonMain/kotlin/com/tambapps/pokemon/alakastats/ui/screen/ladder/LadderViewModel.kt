package com.tambapps.pokemon.alakastats.ui.screen.ladder

import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.tambapps.pokemon.alakastats.domain.model.CachedTrainerLadder
import com.tambapps.pokemon.alakastats.domain.model.LadderFormat
import com.tambapps.pokemon.alakastats.domain.model.LadderTrainer
import com.tambapps.pokemon.alakastats.domain.repository.TrainerLadderRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.time.Clock

/** The rank MetaRoll calls the Champions rank cutoff: the game shows the top 300 */
const val CHAMPIONS_CUTOFF_RANK = 300

/** The places the cutoffs are given for, the Champions one included */
private val CUTOFF_RANKS = listOf(100, CHAMPIONS_CUTOFF_RANK, 500, 1000)

/** The rating needed to hold a place: the one of the trainer at it */
data class LadderCutoff(val rank: Int, val rating: Double)

/**
 * A country of the ladder's trainers, with how many there are
 *
 * @property iso its ISO 3166-1 alpha-2 code, null for the regions the game doesn't name (Other)
 */
data class LadderCountry(val name: String, val iso: String?, val trainers: Int)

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
    var ladder by mutableStateOf<CachedTrainerLadder?>(null)
        private set

    /** Whether the ladder is being downloaded */
    var isFetching by mutableStateOf(false)
        private set

    /** Why the last download failed, null if it didn't */
    var error by mutableStateOf<String?>(null)
        private set

    /** Filters the trainers by name */
    var query by mutableStateOf("")

    /** Filters the trainers by country, null for all */
    var country by mutableStateOf<String?>(null)

    /** The countries of the ladder's trainers, the most represented first */
    val countries by derivedStateOf {
        ladder?.ladder?.trainers.orEmpty()
            .filter { it.country != null }
            .groupBy { it.country!! }
            .map { (name, trainers) -> LadderCountry(name, trainers.firstNotNullOfOrNull { it.countryIso }, trainers.size) }
            .sortedWith(compareByDescending<LadderCountry> { it.trainers }.thenBy { it.name })
    }

    /** Of the whole ladder, whatever the filters, for the places it has */
    val cutoffs: List<LadderCutoff> by derivedStateOf {
        val ratingByRank = ladder?.ladder?.trainers.orEmpty().associate { it.rank to it.rating }
        CUTOFF_RANKS.mapNotNull { rank -> ratingByRank[rank]?.let { LadderCutoff(rank, it) } }
    }

    val shownTrainers: List<LadderTrainer> by derivedStateOf {
        val query = query.trim()
        val country = country
        ladder?.ladder?.trainers.orEmpty().filter { trainer ->
            (country == null || trainer.country == country) &&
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

    private fun load() {
        loadJob?.cancel()
        val format = format
        ladder = null
        error = null
        isFetching = false
        loadJob = viewModelScope.launch {
            val cached = repository.cached(format)
            ladder = cached
            if (cached != null && cached.isFresh(clock.now())) return@launch
            isFetching = true
            try {
                repository.fetch(format).fold(
                    ifLeft = { error = it.message },
                    ifRight = { ladder = it },
                )
            } finally {
                // a cancelled load leaves it to the one replacing it
                if (isActive) isFetching = false
            }
        }
    }
}

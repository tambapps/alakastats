package com.tambapps.pokemon.alakastats.ui.screen.championsusage

import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.tambapps.pokemon.alakastats.domain.model.Cached
import com.tambapps.pokemon.alakastats.domain.model.RankChange
import com.tambapps.pokemon.alakastats.domain.model.RankedPokemon
import com.tambapps.pokemon.alakastats.domain.model.UsageRanking
import com.tambapps.pokemon.alakastats.domain.model.foldName
import com.tambapps.pokemon.alakastats.domain.repository.ChampionsUsageRepository
import com.tambapps.pokemon.alakastats.domain.repository.PokedexRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.time.Clock

data class ShownPokemon(val ranked: RankedPokemon, val name: UsagePokemonName)

class ChampionsUsageViewModel(
    private val repository: ChampionsUsageRepository,
    private val pokedexRepository: PokedexRepository,
    private val clock: Clock = Clock.System,
) : ViewModel() {

    private var cached by mutableStateOf<Cached<UsageRanking>?>(null)

    val ranking: UsageRanking? get() = cached?.value

    var isFetching by mutableStateOf(false)
        private set

    var error by mutableStateOf<String?>(null)
        private set

    var query by mutableStateOf("")

    private var names by mutableStateOf(UsageNames(null))

    private val pokemons: List<ShownPokemon> by derivedStateOf {
        ranking?.pokemons.orEmpty().map { ShownPokemon(it, names.pokemon(it.name)) }
    }

    val shownPokemons: List<ShownPokemon> by derivedStateOf {
        val query = foldName(query)
        pokemons.filter { pokemon ->
            query.isEmpty() || pokemon.searchedNames.any { query in foldName(it) }
        }
    }

    val hasDayChanges: Boolean by derivedStateOf { ranking?.pokemons.orEmpty().any { it.dayChange != RankChange.Unknown } }

    val hasWeekChanges: Boolean by derivedStateOf { ranking?.pokemons.orEmpty().any { it.weekChange != RankChange.Unknown } }

    private var loadJob: Job? = null

    init {
        viewModelScope.launch {
            pokedexRepository.getPokedex().onRight { names = UsageNames(it) }
        }
        load()
    }

    fun retry() = load()

    private fun load() {
        loadJob?.cancel()
        error = null
        isFetching = false
        loadJob = viewModelScope.launch {
            val kept = repository.cachedRanking()
            cached = kept
            if (kept != null && kept.isFresh(clock.now())) return@launch
            isFetching = true
            try {
                repository.fetchRanking().fold(
                    ifLeft = { error = it.message },
                    ifRight = { cached = it },
                )
            } finally {
                if (isActive) isFetching = false
            }
        }
    }
}

private val ShownPokemon.searchedNames: List<String>
    get() = listOfNotNull(name.displayName, ranked.name, name.species?.name?.fr)

package com.tambapps.pokemon.alakastats.ui.screen.championsusage

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.tambapps.pokemon.alakastats.domain.model.Cached
import com.tambapps.pokemon.alakastats.domain.model.PokemonUsage
import com.tambapps.pokemon.alakastats.domain.repository.ChampionsUsageRepository
import com.tambapps.pokemon.alakastats.domain.repository.PokedexRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.time.Clock

/** @param id the id of the Pokémon in MetaRoll's API, see [com.tambapps.pokemon.alakastats.domain.model.usageIdOf] */
class PokemonUsageViewModel(
    private val id: String,
    private val repository: ChampionsUsageRepository,
    private val pokedexRepository: PokedexRepository,
    private val clock: Clock = Clock.System,
) : ViewModel() {

    private var cached by mutableStateOf<Cached<PokemonUsage>?>(null)

    val usage: PokemonUsage? get() = cached?.value

    var isFetching by mutableStateOf(false)
        private set

    var error by mutableStateOf<String?>(null)
        private set

    var names by mutableStateOf(UsageNames(null))
        private set

    /** The Pokémon, known by its id until its usage is loaded */
    val pokemonName: UsagePokemonName get() = names.pokemon(usage?.name ?: id)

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
            val kept = repository.cachedPokemon(id)
            cached = kept
            if (kept != null && kept.isFresh(clock.now())) return@launch
            isFetching = true
            try {
                repository.fetchPokemon(id).fold(
                    ifLeft = { error = it.message },
                    ifRight = { cached = it },
                )
            } finally {
                if (isActive) isFetching = false
            }
        }
    }
}

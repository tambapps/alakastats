package com.tambapps.pokemon.alakastats.ui.composables

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import com.tambapps.pokemon.alakastats.domain.model.Pokedex
import com.tambapps.pokemon.alakastats.domain.repository.PokedexRepository
import org.koin.compose.koinInject

/** The Pokédex, kept in memory by its repository, null while it's loading */
@Composable
fun rememberPokedex(): Pokedex? {
    val repository = koinInject<PokedexRepository>()
    val pokedex by produceState<Pokedex?>(null) { value = repository.getPokedex().getOrNull() }
    return pokedex
}

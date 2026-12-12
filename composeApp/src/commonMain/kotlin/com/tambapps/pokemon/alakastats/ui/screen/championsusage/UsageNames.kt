package com.tambapps.pokemon.alakastats.ui.screen.championsusage

import com.tambapps.pokemon.AbilityName
import com.tambapps.pokemon.MoveName
import com.tambapps.pokemon.PokemonName
import com.tambapps.pokemon.alakastats.domain.model.Pokedex
import com.tambapps.pokemon.alakastats.domain.model.PokedexAbility
import com.tambapps.pokemon.alakastats.domain.model.PokedexMove
import com.tambapps.pokemon.alakastats.domain.model.PokedexSpecies
import com.tambapps.pokemon.alakastats.domain.model.foldName

/**
 * @property imageName the name its images are found with
 * @property species its page in the Pokédex, null if it isn't in it
 */
data class UsagePokemonName(val displayName: String, val imageName: PokemonName, val species: PokedexSpecies?)

/**
 * Finds in the Pokédex what MetaRoll names, its names not being written exactly the same way (e.g. U Turn, Farfetchd)
 *
 * @param pokedex null while it's loading
 */
class UsageNames(private val pokedex: Pokedex?) {

    fun pokemon(name: String): UsagePokemonName {
        val species = pokedex?.species(PokemonName(name))
        // a cosmetic form is found as its species (e.g. Tatsugiri-Droopy): it keeps its own name and images
        return if (species != null && foldName(species.name.en) == foldName(name)) {
            UsagePokemonName(species.displayName, species.pokemonName, species)
        } else {
            UsagePokemonName(PokemonName(name).pretty, PokemonName(name), species)
        }
    }

    fun move(name: String): PokedexMove? = pokedex?.move(MoveName(name))

    fun ability(name: String): PokedexAbility? = pokedex?.ability(AbilityName(name))

    /** The Megas a Pokémon mega evolves into (e.g. Charizard-Mega-X and Y), none for a Mega itself */
    fun megasOf(species: PokedexSpecies): List<PokedexSpecies> =
        pokedex?.formsOf(species)?.filter { it.isMega && it.megaOf?.value == species.id }.orEmpty()
}

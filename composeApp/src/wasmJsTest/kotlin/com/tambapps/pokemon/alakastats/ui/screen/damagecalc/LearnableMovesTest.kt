package com.tambapps.pokemon.alakastats.ui.screen.damagecalc

import alakastats.composeapp.generated.resources.Res
import com.tambapps.pokemon.PokemonName
import com.tambapps.pokemon.alakastats.domain.model.Pokedex
import com.tambapps.pokemon.alakastats.infrastructure.repository.LocalPokedexRepository
import com.tambapps.pokemon.alakastats.infrastructure.repository.PRESET_SETS_FILE
import com.tambapps.pokemon.alakastats.infrastructure.repository.PresetSetsEntity
import com.tambapps.pokemon.alakastats.infrastructure.repository.toDomain
import com.tambapps.pokemon.champions.data.ChampionsDex
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** The moves the damage calc marks as not learnable, on the bundled Pokédex */
class LearnableMovesTest {

    private val json = Json { ignoreUnknownKeys = true }

    private suspend fun pokedex(): Pokedex = LocalPokedexRepository(json).getPokedex().getOrNull()!!

    @Test
    fun theMovesAPokemonCannotLearn() = runTest {
        val pokedex = pokedex()
        assertTrue(pokedex.cannotLearn(PokemonName("Charizard"), "Spore"))
        assertFalse(pokedex.cannotLearn(PokemonName("Charizard"), "Heat Wave"))
        // not in Champions
        assertTrue(pokedex.cannotLearn(PokemonName("Charizard"), "Tera Blast"))
    }

    @Test
    fun aMegaLearnsTheMovesOfItsPokemon() = runTest {
        val pokedex = pokedex()
        // Mega Meowstic has no entry of its own under the calc's name
        for (pokemon in listOf("Charizard", "Meowstic")) {
            val forms = formsOf(PokemonName(pokemon))
            assertTrue(forms.size > 1, pokemon)
            forms.forEach { form ->
                assertFalse(pokedex.cannotLearn(PokemonName(pokemon), "Protect", form), form.value)
                assertTrue(pokedex.cannotLearn(PokemonName(pokemon), "Spore", form), form.value)
            }
        }
    }

    @Test
    fun nothingIsSaidOfAPokemonOutsideThePokedex() = runTest {
        assertFalse(pokedex().cannotLearn(PokemonName("Darkrai"), "Heat Wave"))
    }

    @Test
    fun thePresetSetsOnlyHaveLearnableMoves() = runTest {
        val pokedex = pokedex()
        val sets = json.decodeFromString<PresetSetsEntity>(Res.readBytes(PRESET_SETS_FILE).decodeToString()).toDomain()
        val problems = sets.species.flatMap { sets.of(it) }.flatMap { set ->
            set.moves.filter { pokedex.cannotLearn(set.species, it.value) }.map { "${set.species.value}: ${it.value}" }
        }
        assertEquals(emptyList(), problems.distinct())
    }

    /** A Pokémon or a move named differently in the calc and in the Pokédex would never be marked */
    @Test
    fun theCalcAndThePokedexAgreeOnTheNames() = runTest {
        val pokedex = pokedex()
        val calcSpecies = PICKABLE_POKEMON_NAMES.flatMap(::formsOf).distinct().mapNotNull { pokedex.calcSpecies(it)?.id }.toSet()
        // the forms taken in battle only (e.g. Castform's) aren't all in the calc, and share their base form's moves
        val species = pokedex.species.filter { !it.isMega && !it.isBattleOnly }.map { it.id }
        assertEquals(emptyList(), species.filter { it !in calcSpecies })
        val calcMoves = ChampionsDex.allMoves.mapNotNull { pokedex.move(it.name)?.id }.toSet()
        // the calc doesn't have Spit Up
        assertEquals(listOf("spit-up"), pokedex.moves.map { it.id }.filter { it !in calcMoves })
    }
}

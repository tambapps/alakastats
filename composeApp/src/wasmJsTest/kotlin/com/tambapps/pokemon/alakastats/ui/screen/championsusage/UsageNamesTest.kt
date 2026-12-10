package com.tambapps.pokemon.alakastats.ui.screen.championsusage

import com.tambapps.pokemon.PokemonName
import com.tambapps.pokemon.alakastats.domain.model.usageIdOf
import com.tambapps.pokemon.alakastats.infrastructure.repository.LocalPokedexRepository
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/** The names as MetaRoll writes them, on the bundled Pokédex */
class UsageNamesTest {

    private suspend fun names() = UsageNames(LocalPokedexRepository(Json { ignoreUnknownKeys = true }).getPokedex().getOrNull()!!)

    @Test
    fun aPokemonIsFoundInThePokedex() = runTest {
        val rillaboom = names().pokemon("Rillaboom")
        assertEquals("Rillaboom", rillaboom.displayName)
        assertEquals("rillaboom", rillaboom.species?.id)
    }

    @Test
    fun aPokemonIsFoundWithoutThePunctuationOfItsName() = runTest {
        val names = names()
        assertEquals("Mr. Mime", names.pokemon("Mr Mime").displayName)
        for (name in listOf("Sirfetchd", "Farfetchd", "Mr Mime")) {
            val pokemon = names.pokemon(name)
            // its images are found with the Pokédex's name
            assertEquals(assertNotNull(pokemon.species, name).pokemonName, pokemon.imageName)
        }
    }

    @Test
    fun aFormIsFoundAsItself() = runTest {
        val names = names()
        for (name in listOf("Indeedee-F", "Tauros-Paldea-Aqua")) {
            val species = assertNotNull(names.pokemon(name).species, name)
            assertEquals(name, species.name.en)
        }
    }

    @Test
    fun aCosmeticFormKeepsItsNameAndImagesWithThePageOfItsSpecies() = runTest {
        val droopy = names().pokemon("Tatsugiri-Droopy")
        assertEquals("tatsugiri", droopy.species?.id)
        assertEquals("Tatsugiri Droopy", droopy.displayName)
        assertEquals(PokemonName("Tatsugiri-Droopy"), droopy.imageName)
    }

    @Test
    fun theUsageOfAPokemonOfThePokedexIsFound() = runTest {
        val pokedex = LocalPokedexRepository(Json { ignoreUnknownKeys = true }).getPokedex().getOrNull()!!
        fun usageId(name: String) = usageIdOf(assertNotNull(pokedex.species(PokemonName(name)), name))
        assertEquals("rillaboom", usageId("Rillaboom"))
        assertEquals("tauros-paldea-aqua", usageId("Tauros-Paldea-Aqua"))
        assertEquals("mr-mime", usageId("Mr. Mime"))
        assertEquals("sirfetchd", usageId("Sirfetch’d"))
        assertEquals("maushold-four", usageId("Maushold"))
        // a Mega's is the one of the Pokémon mega evolving
        assertEquals("charizard", usageId("Charizard-Mega-Y"))
        assertEquals("meowstic-f", usageId("Meowstic-F-Mega"))
        assertEquals("floette-eternal", usageId("Floette-Mega"))
    }

    @Test
    fun anUnknownPokemonIsShownWithoutAPage() = runTest {
        val unknown = names().pokemon("Missingno")
        assertEquals("Missingno", unknown.displayName)
        assertNull(unknown.species)
    }

    @Test
    fun theMovesAndAbilitiesAreFound() = runTest {
        val names = names()
        assertEquals("U-turn", names.move("U Turn")?.name?.en)
        assertEquals("trick-room", names.move("Trick Room")?.id)
        assertEquals("grassy-surge", names.ability("Grassy Surge")?.id)
        assertNull(names.move("Not A Move"))
        assertNull(names.ability("Not An Ability"))
    }
}

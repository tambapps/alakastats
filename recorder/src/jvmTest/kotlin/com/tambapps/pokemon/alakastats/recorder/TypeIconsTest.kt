package com.tambapps.pokemon.alakastats.recorder

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * On sprites of real team previews and the icons of their types, cut as the analyzers cut them: of several streams, whose
 * colors differ, "-played" ones being of battles played and the others of battles watched
 */
class TypeIconsTest {

    private val dex = championsDex()
    private val analyzer = BattleAnalyzer(dex, championsSpriteMatcher)

    private fun sprite(name: String) = resourcePixels("/team-preview/types/$name.png")
    private fun icons(name: String) = resourcePixels("/team-preview/types/$name-types.png")

    @Test
    fun readsTheTypes() {
        val types = mapOf(
            "charizard-shiny-left" to listOf("FIRE", "FLYING"),
            "charizard-shiny-played" to listOf("FIRE", "FLYING"),
            // a single one
            "rillaboom-shiny" to listOf("GRASS"),
            "politoed-shiny-played" to listOf("WATER"),
            "tyranitar-shiny" to listOf("ROCK", "DARK"),
            "excadrill-shiny" to listOf("GROUND", "STEEL"),
            "farigiraf" to listOf("NORMAL", "PSYCHIC"),
            "golisopod-played" to listOf("BUG", "WATER"),
            "grimmsnarl-shiny-played" to listOf("DARK", "FAIRY"),
            "sneasler-shiny-played" to listOf("FIGHTING", "POISON"),
        )
        for ((name, expected) in types) {
            val read = assertNotNull(TypeIcons.read(icons(name)), name)
            assertEquals(expected.size, read.size, name)
            // some colors are close, but never many
            expected.zip(read).forEach { (type, possible) -> assertTrue(type in possible && possible.size <= 4, "$name: $read") }
        }
    }

    @Test
    fun noTypesAreReadWithoutIcons() {
        assertNull(TypeIcons.read(Pixels(75, 36, ByteArray(75 * 36 * 4) { if (it % 4 == 3) -1 else 60 })))
    }

    @Test
    fun recognizesShinyPokemonByTheirTypesAndShape() {
        val names = listOf(
            "charizard-shiny-left", "charizard-shiny-right", "charizard-shiny-played", "rillaboom-shiny", "tyranitar-shiny",
            "excadrill-shiny", "salamence-shiny", "politoed-shiny-played", "grimmsnarl-shiny-played", "sneasler-shiny-played",
            "metagross-shiny-played", "metagross-shiny-english", "dragapult-shiny-played", "dondozo-shiny-played",
        )
        for (name in names) {
            val match = analyzer.recognized(sprite(name), icons(name), championsSpriteMatcher)
            assertEquals(name.substringBefore("-shiny"), match?.speciesId, name)
            assertTrue(match!!.sure, "$name $match")
        }
    }

    @Test
    fun recognizesTheOthersToo() {
        // small ones too, which the game draws at the bottom of the cell
        val names = mapOf(
            "metagross" to "metagross", "farigiraf" to "farigiraf", "golisopod-played" to "golisopod",
            "floette-played" to "floette-eternal", "maushold-played" to "maushold", "tatsugiri-played" to "tatsugiri",
            "heatran-played" to "heatran",
        )
        for ((name, species) in names) {
            val match = analyzer.recognized(sprite(name), icons(name), championsSpriteMatcher)
            assertEquals(species, match?.speciesId, name)
            assertTrue(match!!.sure, "$name $match")
        }
    }

    @Test
    fun findsTheSpeciesHavingTheTypes() {
        assertTrue("charizard" in dex.speciesOfTypes(listOf(setOf("FIRE"), setOf("FLYING", "STEEL"))))
        assertTrue("charizard" !in dex.speciesOfTypes(listOf(setOf("FIRE"))))
    }
}

package com.tambapps.pokemon.alakastats.recorder

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class RecorderDexTest {

    private val dex = RecorderDex(
        species = listOf(RecorderDex.Named("metagross", "Métalosse"), RecorderDex.Named("salamence", "Drattak")),
        items = listOf(RecorderDex.Named("life-orb", "Orbe Vie")),
        abilities = listOf(RecorderDex.Named("intimidate", "Intimidation")),
        moves = listOf(RecorderDex.Named("tailwind", "Vent Arrière")),
    )

    @Test
    fun foldsAccentsCaseApostrophesAndSpaces() {
        assertEquals("le drattak ennemi mega-evolue en mega-drattak !", fold("Le Drattak  ennemi méga-évolue en Méga-Drattak !"))
        assertEquals("ball'ombre", fold("Ball’Ombre"))
    }

    @Test
    fun recognizesNamesReadWithMistakes() {
        assertEquals("metagross", dex.species("Metalosse")?.id)
        assertEquals("tailwind", dex.move("Vent Arriere")?.id)
        assertEquals("intimidate", dex.ability("Intimidation")?.id)
        assertNull(dex.species("Dresseur"))
        assertNull(dex.item("Or"))
    }

    @Test
    fun similarityIsOneMinusTheEditDistanceOverTheLongest() {
        assertEquals(1.0, similarity("drattak", "drattak"))
        assertEquals(1 - 1.0 / 9, similarity("metalosse", "metalose"))
        assertEquals(0.0, similarity("", "drattak"))
    }
}

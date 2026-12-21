package com.tambapps.pokemon.alakastats.domain.model

import com.tambapps.pokemon.Nature
import com.tambapps.pokemon.PokeStats
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ChampionsSpeedRangeTest {

    // Whimsicott's base stats
    private val whimsicott = PokeStats(hp = 60, speed = 116, attack = 67, specialAttack = 77, defense = 85, specialDefense = 75)

    @Test
    fun anyNatureGoesFromALoweringNatureWithoutStatPointsToARaisingOneWithAllOfThem() {
        val range = championsSpeedRange(whimsicott, nature = null)
        assertEquals(championsSpeedRange(whimsicott, Nature.BRAVE).first, range.first)
        assertEquals(championsSpeedRange(whimsicott, Nature.TIMID).last, range.last)
    }

    @Test
    fun aKnownNatureNarrowsTheRange() {
        val any = championsSpeedRange(whimsicott, nature = null)
        val neutral = championsSpeedRange(whimsicott, Nature.BOLD)
        assertTrue(neutral.first > any.first && neutral.last < any.last)
        assertTrue(neutral.first < neutral.last)
    }
}

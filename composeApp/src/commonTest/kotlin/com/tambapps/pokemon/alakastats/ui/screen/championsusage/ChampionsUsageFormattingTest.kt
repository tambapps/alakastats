package com.tambapps.pokemon.alakastats.ui.screen.championsusage

import com.tambapps.pokemon.PokeStats
import com.tambapps.pokemon.alakastats.domain.model.RankChange
import kotlin.test.Test
import kotlin.test.assertEquals

class ChampionsUsageFormattingTest {

    @Test
    fun aPercentageHasAtMostOneDecimal() {
        assertEquals("98.5%", formatPercent(98.5))
        assertEquals("100%", formatPercent(100.0))
        assertEquals("0.1%", formatPercent(0.1))
    }

    // the API rounds what's rarely played to 0
    @Test
    fun aPercentageRoundedToZeroIsntNone() {
        assertEquals("<0.1%", formatPercent(0.0))
    }

    @Test
    fun aNumberOfTimesHasItsThousandsApart() {
        assertEquals("0 times", formatTimes(0))
        assertEquals("1 time", formatTimes(1))
        assertEquals("999 times", formatTimes(999))
        assertEquals("34,131 times", formatTimes(34131))
        assertEquals("1,234,567 times", formatTimes(1234567))
    }

    @Test
    fun aSpreadOnlyHasTheStatsWithPoints() {
        val spread = PokeStats(hp = 32, attack = 15, defense = 0, specialAttack = 0, specialDefense = 6, speed = 13)
        assertEquals("32 HP / 15 Atk / 6 SpD / 13 Spe", formatSpread(spread))
        val other = PokeStats(hp = 0, attack = 0, defense = 2, specialAttack = 32, specialDefense = 0, speed = 0)
        assertEquals("2 Def / 32 SpA", formatSpread(other))
    }

    @Test
    fun aSpreadWithoutPointsIsToldSo() {
        val spread = PokeStats(hp = 0, attack = 0, defense = 0, specialAttack = 0, specialDefense = 0, speed = 0)
        assertEquals("No Stat Points", formatSpread(spread))
    }

    @Test
    fun thePlacesGainedOrLostHaveTheirSign() {
        assertEquals("+3", formatRankChange(RankChange.Moved(3)))
        assertEquals("-12", formatRankChange(RankChange.Moved(-12)))
        assertEquals("=", formatRankChange(RankChange.Moved(0)))
        assertEquals("new", formatRankChange(RankChange.New))
        assertEquals("", formatRankChange(RankChange.Unknown))
    }
}

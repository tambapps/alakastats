package com.tambapps.pokemon.alakastats.ui.screen.damagecalc

import com.tambapps.pokemon.PokemonName
import com.tambapps.pokemon.Stat
import com.tambapps.pokemon.champions.engine.BattleFormat
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

/** Dondozo's Commander toggle, where the mega switch is: a Tatsugiri commanding it raises its stats by 2 stages */
class DamageCalcCommanderTest {

    private fun pokemon(name: String) = DamageCalcViewModel().attacker.apply { selectSpecies(PokemonName(name)) }

    private val boostableStats = listOf(Stat.ATTACK, Stat.DEFENSE, Stat.SPECIAL_ATTACK, Stat.SPECIAL_DEFENSE, Stat.SPEED)

    @Test
    fun onlyDondozoCanBeCommanded() {
        assertTrue(pokemon("Dondozo").canBeCommanded)
        assertTrue(pokemon("Dondozo").hasMegaSwitchOrCommander)
        assertFalse(pokemon("Tatsugiri").canBeCommanded)
        assertFalse(pokemon("Garchomp").hasMegaSwitchOrCommander)
    }

    @Test
    fun commanderRaisesEveryStatButHpBy2Stages() {
        val dondozo = pokemon("Dondozo")
        dondozo.setBoost(Stat.ATTACK, -1)
        dondozo.setCommanded(true)
        assertTrue(dondozo.isCommanded)
        assertEquals(1, dondozo.getBoost(Stat.ATTACK))
        for (stat in boostableStats - Stat.ATTACK) assertEquals(2, dondozo.getBoost(stat), "$stat")
        assertEquals(0, dondozo.getBoost(Stat.HP))
        // the engine gets them
        assertEquals(2, dondozo.toBattlePokemon()!!.boosts.speed)
        // turned on once only
        dondozo.setCommanded(true)
        assertEquals(2, dondozo.getBoost(Stat.SPEED))
    }

    @Test
    fun turningItOffTakesItsBoostsBack() {
        val dondozo = pokemon("Dondozo")
        dondozo.setBoost(Stat.DEFENSE, 5)
        dondozo.setCommanded(true)
        // up to +6
        assertEquals(6, dondozo.getBoost(Stat.DEFENSE))
        // a boost changed meanwhile is kept
        dondozo.setBoost(Stat.ATTACK, 3)
        dondozo.setCommanded(false)
        assertFalse(dondozo.isCommanded)
        assertEquals(5, dondozo.getBoost(Stat.DEFENSE))
        assertEquals(1, dondozo.getBoost(Stat.ATTACK))
        assertEquals(0, dondozo.getBoost(Stat.SPEED))
    }

    @Test
    fun resettingTheBattleStateTurnsItOff() {
        val dondozo = pokemon("Dondozo")
        dondozo.setCommanded(true)
        dondozo.resetBattleState()
        assertFalse(dondozo.isCommanded)
        boostableStats.forEach { assertEquals(0, dondozo.getBoost(it)) }
    }

    @Test
    fun theEngineKnowsItsCommanded() {
        val dondozo = pokemon("Dondozo")
        assertFalse(dondozo.toBattlePokemon()!!.isCommanded)
        dondozo.setCommanded(true)
        assertTrue(dondozo.toBattlePokemon()!!.isCommanded)
    }

    @Test
    fun theFormatStaysOnDoublesWhileCommanded() {
        val viewModel = DamageCalcViewModel()
        viewModel.updateField(viewModel.field.copy(format = BattleFormat.SINGLES))
        viewModel.defender.selectSpecies(PokemonName("Dondozo"))
        assertFalse(viewModel.isFormatLocked)

        viewModel.defender.setCommanded(true)
        assertTrue(viewModel.isFormatLocked)
        assertEquals(BattleFormat.DOUBLES, viewModel.field.format)
        viewModel.updateField(viewModel.field.copy(format = BattleFormat.SINGLES))
        assertEquals(BattleFormat.DOUBLES, viewModel.field.format)
        // still locked once swapped
        viewModel.swap()
        assertTrue(viewModel.isFormatLocked)

        viewModel.attacker.setCommanded(false)
        assertFalse(viewModel.isFormatLocked)
        viewModel.updateField(viewModel.field.copy(format = BattleFormat.SINGLES))
        assertEquals(BattleFormat.SINGLES, viewModel.field.format)
    }

    @Test
    fun aSpreadMoveHitsACommandedDondozoAlone() {
        val viewModel = DamageCalcViewModel()
        viewModel.attacker.selectSpecies(PokemonName("Garchomp"))
        viewModel.attacker.setMove(0, "Rock Slide")
        viewModel.defender.selectSpecies(PokemonName("Dondozo"))
        fun isSpread() = assertIs<DamageCalcResult.Success>(viewModel.resultOf(DamageCalcSide.ATTACKER, 0)).damage.facts.isSpread
        assertTrue(isSpread())
        viewModel.defender.setCommanded(true)
        assertFalse(isSpread())
    }

    @Test
    fun anotherPokemonKeepsTheBoostsButIsntCommanded() {
        val pokemon = pokemon("Dondozo")
        pokemon.setCommanded(true)
        pokemon.selectSpecies(PokemonName("Garchomp"))
        assertFalse(pokemon.isCommanded)
        assertEquals(2, pokemon.getBoost(Stat.ATTACK))
    }
}

package com.tambapps.pokemon.alakastats.ui.screen.play

import com.tambapps.pokemon.AbilityName
import com.tambapps.pokemon.ItemName
import com.tambapps.pokemon.MoveName
import com.tambapps.pokemon.Nature
import com.tambapps.pokemon.PokeStats
import com.tambapps.pokemon.PokemonName
import com.tambapps.pokemon.Stat
import com.tambapps.pokemon.alakastats.domain.model.PresetSet
import com.tambapps.pokemon.alakastats.domain.model.PresetSets
import com.tambapps.pokemon.alakastats.infrastructure.showdown.readBattleLog
import com.tambapps.pokemon.alakastats.ui.screen.damagecalc.calcMoveResult
import com.tambapps.pokemon.champions.data.Ability
import com.tambapps.pokemon.champions.data.ChampionsDex
import com.tambapps.pokemon.champions.engine.BattleFormat
import com.tambapps.pokemon.champions.engine.Status
import com.tambapps.pokemon.champions.engine.Weather
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class BattleCalcTest {

    private val incineroarSpread = PokeStats(hp = 32, speed = 0, attack = 2, specialAttack = 0, defense = 12, specialDefense = 20)
    private val charizardSpread = PokeStats(hp = 2, speed = 32, attack = 0, specialAttack = 32, defense = 0, specialDefense = 0)

    private fun stats(species: String, statPoints: PokeStats, nature: Nature) =
        PokeStats.compute(ChampionsDex.species(PokemonName(species)).baseStats, statPoints, nature)

    private fun requestPokemon(name: String, species: String, statPoints: PokeStats, nature: Nature, active: Boolean, item: String, moves: List<String>, hpLost: Int = 0): String {
        val stats = stats(species, statPoints, nature)
        return """{"ident":"p1: $name","details":"$species, L50, M","condition":"${stats.hp - hpLost}/${stats.hp}",""" +
            """"active":$active,"stats":{"atk":${stats.attack},"def":${stats.defense},"spa":${stats.specialAttack},""" +
            """"spd":${stats.specialDefense},"spe":${stats.speed}},"moves":[${moves.joinToString(",") { "\"$it\"" }}],""" +
            """"baseAbility":"x","item":"$item","pokeball":"pokeball","ability":"${if (species == "Incineroar") "intimidate" else "blaze"}"}"""
    }

    private val request = """|request|{"active":[{"moves":[]},{"moves":[]}],"side":{"name":"Tambapps","id":"p1","pokemon":[""" +
        requestPokemon("Incineroar", "Incineroar", incineroarSpread, Nature.CAREFUL, true, "sitrusberry", listOf("fakeout", "flareblitz", "knockoff", "partingshot"), hpLost = 40) + "," +
        requestPokemon("Zard", "Charizard", charizardSpread, Nature.TIMID, true, "charizarditey", listOf("heatwave", "airslash", "protect", "solarbeam")) +
        """]},"rqid":3}"""

    private val lines = listOf(
        "|player|p1|Tambapps|102|",
        "|player|p2|Opponent|1|",
        "|gametype|doubles",
        "|clearpoke",
        "|poke|p1|Incineroar, L50, M|",
        "|poke|p1|Charizard, L50, M|",
        "|poke|p2|Rillaboom, L50, F|",
        "|poke|p2|Amoonguss, L50, F|",
        "|poke|p2|Gholdengo, L50|",
        "|showteam|p2|Rillaboom||AssaultVest|GrassySurge|FakeOut,GrassyGlide,WoodHammer,HighHorsepower||||||]Amoonguss||RockyHelmet|Regenerator|Spore,RagePowder,PollenPuff,Protect|Relaxed|||||]Gholdengo||ChoiceSpecs|GoodasGold|MakeItRain,ShadowBall,Trick,Protect|Modest|||||",
        "|start",
        "|switch|p1a: Incineroar|Incineroar, L50, M|100/100",
        "|switch|p1b: Zard|Charizard, L50, M|100/100",
        "|switch|p2a: Rillaboom|Rillaboom, L50, F|100/100",
        "|switch|p2b: Amoonguss|Amoonguss, L50, F|100/100",
        "|-fieldstart|move: Grassy Terrain|[from] ability: Grassy Surge|[of] p2a: Rillaboom",
        "|-unboost|p2a: Rillaboom|atk|1",
        "|-damage|p2b: Amoonguss|62/100 brn",
        "|-sidestart|p2: Opponent|Reflect",
        "|turn|1",
        request,
    )

    private val presets = PresetSets(
        listOf(
            PresetSet(
                name = "Bulky Assault Vest",
                species = PokemonName("Rillaboom"),
                nature = Nature.ADAMANT,
                ability = AbilityName("Grassy Surge"),
                item = ItemName("Assault Vest"),
                statPoints = PokeStats(hp = 32, speed = 0, attack = 20, specialAttack = 0, defense = 4, specialDefense = 10),
                moves = listOf(MoveName("Fake Out"), MoveName("Grassy Glide"), MoveName("Wood Hammer"), MoveName("U-turn")),
            ),
            PresetSet(
                name = "Offensive",
                species = PokemonName("Rillaboom"),
                nature = Nature.JOLLY,
                ability = AbilityName("Grassy Surge"),
                item = ItemName("Miracle Seed"),
                statPoints = PokeStats(hp = 2, speed = 32, attack = 32, specialAttack = 0, defense = 0, specialDefense = 0),
                moves = listOf(MoveName("Fake Out"), MoveName("Grassy Glide"), MoveName("Wood Hammer"), MoveName("U-turn")),
            ),
        )
    )

    private fun battleCalc(memory: BattleCalcMemory = BattleCalcMemory()) = BattleCalc(memory).apply {
        onPresetSetsLoaded(presets)
        // as the Pokédex names them
        onItemNamesLoaded { id -> if (id == "sitrusberry") "Sitrus Berry" else null }
        update(readBattleLog(lines), mySide = "p1", opponentName = "Opponent")
    }

    @Test
    fun deducesThePlayersSetsFromTheirStats() {
        val calc = battleCalc()
        val incineroar = calc.myPokemon("Incineroar")!!
        assertEquals(SpreadSource.DEDUCED, incineroar.spreadSource)
        assertEquals(Nature.CAREFUL, incineroar.state.nature)
        assertEquals(32, incineroar.state.getStatPoints(Stat.HP))
        assertEquals(20, incineroar.state.getStatPoints(Stat.SPECIAL_DEFENSE))
        assertEquals("Sitrus Berry", incineroar.state.item)
        assertEquals("Intimidate", incineroar.state.ability)
        assertEquals(listOf("Fake Out", "Flare Blitz", "Knock Off", "Parting Shot"), incineroar.state.moves)
        // its exact HP
        assertEquals(incineroar.state.maxHp!! - 40, incineroar.state.currentHp)
    }

    @Test
    fun fillsTheOpponentsFromTheirSheetsThenThePresets() {
        val calc = battleCalc()
        val rillaboom = calc.foeAt("Rillaboom")!!
        assertEquals(SpreadSource.PRESET, rillaboom.spreadSource)
        assertEquals("Bulky Assault Vest", rillaboom.presetName)
        assertEquals(32, rillaboom.state.getStatPoints(Stat.HP))
        // the open team sheet's moves and item, not the preset's
        assertEquals(listOf("Fake Out", "Grassy Glide", "Wood Hammer", "High Horsepower"), rillaboom.state.moves)
        assertEquals("Assault Vest", rillaboom.state.item)
        assertEquals(-1, rillaboom.state.getBoost(Stat.ATTACK))
        val amoonguss = calc.foeAt("Amoonguss")!!
        assertEquals(SpreadSource.UNKNOWN, amoonguss.spreadSource)
        assertEquals(Nature.RELAXED, amoonguss.state.nature)
        assertEquals(Status.BURNED, amoonguss.state.status)
        // a preset keeps the nature the open team sheet shows
        calc.assumePreset(amoonguss, presets.of(PokemonName("Rillaboom"))[1])
        assertEquals(Nature.RELAXED, amoonguss.state.nature)
        assertEquals(32, amoonguss.state.getStatPoints(Stat.SPEED))
        assertEquals(62, amoonguss.state.currentHpPercent)
        // Gholdengo wasn't sent out
        assertFalse(calc.foes[2].isRevealed)
    }

    @Test
    fun usesTheItemAFoeGotInBattleRatherThanItsSheets() {
        val calc = battleCalc()
        val rillaboom = calc.foeAt("Rillaboom")!!
        val tricked = lines + listOf(
            "|-activate|p1a: Incineroar|move: Trick|[of] p2a: Rillaboom",
            "|-item|p2a: Rillaboom|Sitrus Berry|[from] move: Trick",
            "|-item|p1a: Incineroar|Assault Vest|[from] move: Trick",
        )
        calc.update(readBattleLog(tricked), mySide = "p1", opponentName = "Opponent")
        assertEquals("Sitrus Berry", rillaboom.state.item)
        calc.update(
            readBattleLog(tricked + "|-enditem|p2a: Rillaboom|Sitrus Berry|[eat]" + "|-heal|p2a: Rillaboom|75/100|[from] item: Sitrus Berry"),
            mySide = "p1",
            opponentName = "Opponent",
        )
        assertEquals("", rillaboom.state.item)
    }

    @Test
    fun forgetsWhatAnIllusionRevealed() {
        val calc = battleCalc()
        // without the open team sheet, only what the battle reveals
        val disguised = lines.filterNot { it.startsWith("|showteam|") } + listOf(
            "|switch|p2a: Rillaboom|Rillaboom, L50, F|100/100",
            "|move|p2a: Rillaboom|Night Daze|p1a: Incineroar",
            "|-damage|p2a: Rillaboom|90/100|[from] item: Life Orb",
        )
        val rillaboom = calc.foeAt("Rillaboom")!!
        calc.update(readBattleLog(disguised), mySide = "p1", opponentName = "Opponent")
        assertEquals("Life Orb", rillaboom.state.item)
        assertTrue("Night Daze" in rillaboom.state.moves)
        calc.update(readBattleLog(disguised + "|replace|p2a: Zoroark|Zoroark, L50, M"), mySide = "p1", opponentName = "Opponent")
        assertEquals("Assault Vest", rillaboom.state.item)
        assertFalse("Night Daze" in rillaboom.state.moves)
        val zoroark = calc.foeAt("Zoroark")!!
        assertEquals("Life Orb", zoroark.state.item)
        assertEquals(90, zoroark.state.currentHpPercent)
    }

    @Test
    fun tellsTheAbilityOfAMega() {
        assertEquals("Drought", megaAbilityOf("Charizard-Mega-Y"))
        assertEquals("Tough Claws", megaAbilityOf("Charizard-Mega-X"))
        assertEquals("Parental Bond", megaAbilityOf("Kangaskhan-Mega"))
        assertNull(megaAbilityOf("Charizard"))
        assertNull(megaAbilityOf("Urshifu-*"))
    }

    @Test
    fun keepsOnlyTheFoesBroughtOnceTheyAreAllKnown() {
        val calc = BattleCalc(BattleCalcMemory())
        fun remainingFoes(lines: List<String>): List<String> {
            calc.update(readBattleLog(lines), mySide = "p1", opponentName = "Opponent")
            return calc.remainingFoes.map { it.baseSpecies.value }
        }
        // one of the two the opponent brought was sent out: the other could be any of team preview's
        val oneSentOut = lines.filterNot { "p2b" in it }
        assertEquals(listOf("Rillaboom", "Amoonguss", "Gholdengo"), remainingFoes(oneSentOut))
        assertEquals(listOf("Amoonguss", "Gholdengo"), remainingFoes(oneSentOut + "|faint|p2a: Rillaboom"))
        // both were, as many as the player brought: Gholdengo stayed behind
        assertEquals(listOf("Rillaboom", "Amoonguss"), remainingFoes(lines))
        assertEquals(listOf("Amoonguss"), remainingFoes(lines + "|faint|p2a: Rillaboom"))
    }

    @Test
    fun keepsWhatThePlayerChangedUntilTheBattleChangesIt() {
        val memory = BattleCalcMemory()
        val calc = battleCalc(memory)
        val rillaboom = calc.foeAt("Rillaboom")!!
        calc.assumePreset(rillaboom, presets.of(PokemonName("Rillaboom"))[1])
        rillaboom.state.setBoost(Stat.ATTACK, 0)
        calc.update(readBattleLog(lines + "|-damage|p2a: Rillaboom|50/100"), mySide = "p1", opponentName = "Opponent")
        assertEquals(Nature.JOLLY, rillaboom.state.nature)
        assertEquals(0, rillaboom.state.getBoost(Stat.ATTACK))
        assertEquals(50, rillaboom.state.currentHpPercent)
        calc.update(readBattleLog(lines + "|-unboost|p2a: Rillaboom|atk|1"), mySide = "p1", opponentName = "Opponent")
        assertEquals(-2, rillaboom.state.getBoost(Stat.ATTACK))
        // the next game against the same opponent assumes the same spread
        val nextGame = battleCalc(memory)
        assertEquals("Offensive", nextGame.foeAt("Rillaboom")!!.presetName)
        assertEquals(Nature.JOLLY, nextGame.foeAt("Rillaboom")!!.state.nature)
    }

    @Test
    fun usesTheBattlesField() {
        val calc = battleCalc()
        assertEquals(com.tambapps.pokemon.champions.engine.Terrain.GRASSY, calc.conditions.terrain)
        assertTrue(calc.conditions.foeSide.hasReflect)
        assertFalse(calc.conditions.mySide.hasReflect)
        val incineroar = calc.myPokemon("Incineroar")!!
        val rillaboom = calc.foeAt("Rillaboom")!!
        val flareBlitz = calc.moveIndexOf(incineroar, "Flare Blitz")
        val field = calc.battlefield(incineroar, rillaboom, incineroar.state.championsMove(flareBlitz))
        assertTrue(field.defenderSide.hasReflect)
        assertFalse(field.attackerSide.hasReflect)
        // exactly the damage calc's
        assertEquals(
            calcMoveResult(incineroar.state, rillaboom.state, flareBlitz, field),
            calc.result(incineroar, rillaboom, flareBlitz),
        )
        // and from the opponent's side, the sides swapped
        val woodHammer = calc.moveIndexOf(rillaboom, "Wood Hammer")
        val back = calc.battlefield(rillaboom, incineroar, rillaboom.state.championsMove(woodHammer))
        assertTrue(back.attackerSide.hasReflect)
    }

    @Test
    fun weakensASpreadMoveOnlyWithTwoTargets() {
        val calc = battleCalc()
        val zard = calc.myPokemon("Zard")!!
        val heatWave = zard.state.championsMove(calc.moveIndexOf(zard, "Heat Wave"))
        assertEquals(BattleFormat.DOUBLES, calc.battlefield(zard, calc.foeAt("Rillaboom")!!, heatWave).format)
        calc.update(readBattleLog(lines + "|faint|p2b: Amoonguss"), mySide = "p1", opponentName = "Opponent")
        assertEquals(BattleFormat.SINGLES, calc.battlefield(zard, calc.foeAt("Rillaboom")!!, heatWave).format)
    }

    @Test
    fun showsTheMegaBeforeItEvolvesWhenTheMegaSwitchIsOn() {
        val calc = battleCalc()
        val zard = calc.myPokemon("Zard")!!
        val rillaboom = calc.foeAt("Rillaboom")!!
        val heatWave = calc.moveIndexOf(zard, "Heat Wave")
        val withoutMega = calc.result(zard, rillaboom, heatWave).asSuccess()!!.damage.maxDamage
        assertTrue(zard.canMegaEvolve)
        assertFalse(zard.state.isMegaEvolved)

        calc.setMegaPreview("Zard", true)
        assertTrue(zard.state.isMegaEvolved)
        // its Mega's ability, whose sun powers its Fire moves
        assertEquals(Ability.DROUGHT, zard.state.resolvedAbility)
        assertEquals(Weather.SUN, calc.megaFieldEffect?.weather)
        assertEquals(Weather.SUN, calc.battlefield(zard, rillaboom, null).weather)
        assertTrue(calc.result(zard, rillaboom, heatWave).asSuccess()!!.damage.maxDamage > withoutMega)
        // what the battle reveals doesn't undo it
        calc.update(readBattleLog(lines + "|move|p1a: Incineroar|Fake Out|p2a: Rillaboom"), mySide = "p1", opponentName = "Opponent")
        assertTrue(zard.state.isMegaEvolved)

        calc.setMegaPreview("Zard", false)
        assertFalse(zard.state.isMegaEvolved)
        assertEquals(AbilityName("Blaze"), AbilityName(zard.state.ability))
        assertEquals(Weather.NONE, calc.battlefield(zard, rillaboom, null).weather)
        assertEquals(withoutMega, calc.result(zard, rillaboom, heatWave).asSuccess()!!.damage.maxDamage)
    }

    @Test
    fun noLongerShowsAMegaOnceItsTeamMegaEvolved() {
        val calc = battleCalc()
        val zard = calc.myPokemon("Zard")!!
        calc.setMegaPreview(zard, true)
        calc.update(
            readBattleLog(lines + "|detailschange|p1b: Zard|Charizard-Mega-Y, L50, M" + "|-mega|p1b: Zard|Charizard|Charizardite Y"),
            mySide = "p1",
            opponentName = "Opponent",
        )
        assertTrue(zard.state.isMegaEvolved)
        assertFalse(zard.canMegaEvolve)
        assertFalse(zard.previewsMega)
        assertEquals(null, calc.megaFieldEffect)
    }
}

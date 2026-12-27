package com.tambapps.pokemon.alakastats.infrastructure.showdown

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ShowdownBattleRequestTest {

    private fun pokemon(
        name: String,
        condition: String = "100/100",
        active: Boolean = false,
        commanding: Boolean = false,
        reviving: Boolean = false,
    ) =
        """{"ident":"p1: $name","details":"$name, L50, M","condition":"$condition","active":$active,""" +
            """"stats":{"atk":100,"def":100,"spa":100,"spd":100,"spe":100},"moves":["protect"],"baseAbility":"x",""" +
            """"item":"sitrusberry","pokeball":"pokeball","ability":"x","commanding":$commanding,"reviving":$reviving}"""

    private fun side(vararg pokemon: String) = """{"name":"Tambapps","id":"p1","pokemon":[${pokemon.joinToString(",")}]}"""

    private val team = arrayOf(
        pokemon("Incineroar", active = true),
        pokemon("Charizard", active = true),
        pokemon("Amoonguss"),
        pokemon("Garchomp"),
    )

    private val doublesMoveRequest = """|request|{"active":[""" +
        """{"moves":[{"move":"Fake Out","id":"fakeout","pp":16,"maxpp":16,"target":"normal","disabled":false},""" +
        """{"move":"Parting Shot","id":"partingshot","pp":0,"maxpp":32,"target":"normal","disabled":true},""" +
        """{"move":"Protect","id":"protect","pp":16,"maxpp":16,"target":"self","disabled":false}]},""" +
        """{"moves":[{"move":"Heat Wave","id":"heatwave","pp":16,"maxpp":16,"target":"allAdjacentFoes","disabled":false},""" +
        """{"move":"Air Slash","id":"airslash","pp":24,"maxpp":24,"target":"any","disabled":false}],"canMegaEvoY":true}],""" +
        """"side":${side(*team)},"rqid":7}"""

    @Test
    fun tellsTheErrorsOfTheChoiceFromTheOthers() {
        assertEquals(
            BattleError(BattleError.Kind.CHOICE_REFUSED, "Can't switch: The active Pokémon is trapped"),
            parseBattleError("[Unavailable choice] Can't switch: The active Pokémon is trapped"),
        )
        assertEquals(
            BattleError(BattleError.Kind.CHOICE_REFUSED, "Can't move: Heat Wave needs a target"),
            parseBattleError("[Invalid choice] Can't move: Heat Wave needs a target"),
        )
        assertEquals(
            BattleError(BattleError.Kind.UNRELATED, "The command \"/foo\" does not exist."),
            parseBattleError("The command \"/foo\" does not exist."),
        )
    }

    @Test
    fun tellsWhenTheChoiceMadeStands() {
        for (error in listOf(
            "[Invalid choice] Can't undo: A trapping/disabling effect would cause undo to leak information",
            "[Invalid choice] There's nothing to choose",
            "[Invalid choice] Sorry, too late to cancel; the next turn has already started",
            "[Invalid choice] Sorry, too late to make a different move; the next turn has already started",
        )) assertEquals(BattleError.Kind.CHOICE_STANDS, parseBattleError(error).kind, error)
        // there's no choice then
        assertEquals(BattleError.Kind.CHOICE_REFUSED, parseBattleError("[Invalid choice] There's nothing to cancel").kind)
    }

    @Test
    fun parsesAMoveRequest() {
        val request = parseBattleRequest(doublesMoveRequest)!!
        assertEquals(BattleRequest.Kind.MOVE, request.kind)
        assertEquals(7, request.rqid)
        assertEquals(2, request.activeCount)
        assertEquals("Fake Out", request.active[0].moves[0].name)
        // the Speed of the player's Pokémon, for its dialog
        assertEquals(100, request.side.pokemon[0].speed)
        // all its stats and HP, for the damage calc
        assertEquals(mapOf("atk" to 100, "def" to 100, "spa" to 100, "spd" to 100, "spe" to 100), request.side.pokemon[0].stats)
        assertEquals(100, request.side.pokemon[0].maxHp)
        assertEquals(100, request.side.pokemon[0].currentHp)
        assertTrue(request.active[0].moves[1].disabled)
        assertEquals(0, request.active[0].moves[1].pp)
        assertNull(request.active[0].megaEvolution)
        assertEquals(MegaEvolution.MEGA_Y, request.active[1].megaEvolution)
        assertEquals("Incineroar", request.side.pokemon[0].name)
        assertEquals("Incineroar", request.side.pokemon[0].species)
        assertEquals("p1", request.side.id)
    }

    @Test
    fun parsesATeamPreviewRequest() {
        val request = parseBattleRequest("""|request|{"teamPreview":true,"maxChosenTeamSize":4,"side":${side(*team, pokemon("Rillaboom"), pokemon("Sneasler"))},"rqid":1}""")!!
        assertEquals(BattleRequest.Kind.TEAM_PREVIEW, request.kind)
        assertEquals(4, request.teamSize)
        assertEquals(6, request.side.pokemon.size)
        // not chosen yet
        assertNull(request.brought)
    }

    @Test
    fun tellsThePokemonBroughtOnceTeamPreviewIsOver() {
        val brought = parseBattleRequest(doublesMoveRequest)!!.brought
        assertEquals(listOf("Incineroar", "Charizard", "Amoonguss", "Garchomp"), brought?.map { it.species })
    }

    @Test
    fun parsesAWaitRequestAndIgnoresOthers() {
        assertEquals(BattleRequest.Kind.WAIT, parseBattleRequest("""|request|{"wait":true,"side":${side(*team)},"rqid":3}""")!!.kind)
        assertNull(parseBattleRequest("|request|"))
        assertNull(parseBattleRequest("|turn|2"))
    }

    @Test
    fun buildsTheChoices() {
        assertEquals("team 3142", teamChoice(listOf(3, 1, 4, 2)))
        assertEquals("team 10,2,3", teamChoice(listOf(10, 2, 3)))
        assertEquals("move 1 2, move 2 -1 megay", turnChoice(listOf(BattleChoice.Move(1, 2), BattleChoice.Move(2, -1, MegaEvolution.MEGA_Y))))
        assertEquals("switch 3, pass", turnChoice(listOf(BattleChoice.Switch(3), BattleChoice.Pass)))
        assertEquals("/choose move 1|7", chooseCommand("move 1", 7))
        assertEquals("/choose default", chooseCommand("default", null))
    }

    @Test
    fun givesTheTargetsADoublesMoveAllows() {
        // a single target: both foes and the ally, not the user
        assertEquals(listOf(1, 2, -2), validTargets("normal", slot = 0, activeCount = 2))
        assertEquals(listOf(1, 2, -1), validTargets("normal", slot = 1, activeCount = 2))
        assertEquals(listOf(1, 2), validTargets("adjacentFoe", slot = 0, activeCount = 2))
        assertEquals(listOf(-2), validTargets("adjacentAlly", slot = 0, activeCount = 2))
        assertEquals(listOf(-1, -2), validTargets("adjacentAllyOrSelf", slot = 0, activeCount = 2))
        assertEquals(listOf(1, 2, -1), validTargets("any", slot = 1, activeCount = 2))
        // spread moves, moves on the user and singles: no target to pick
        assertEquals(emptyList(), validTargets("allAdjacentFoes", slot = 0, activeCount = 2))
        assertEquals(emptyList(), validTargets("self", slot = 0, activeCount = 2))
        assertEquals(emptyList(), validTargets("normal", slot = 0, activeCount = 1))
        assertEquals(emptyList(), validTargets(null, slot = 0, activeCount = 2))
    }

    @Test
    fun aFaintedPokemonIsOnlyATargetWhenThereIsNoOther() {
        assertEquals(listOf(1, -2), selectableTargets(listOf(1, 2, -2)) { it == 2 })
        // Helping Hand, the ally fainted
        assertEquals(listOf(-2), selectableTargets(listOf(-2)) { it == -2 })
    }

    @Test
    fun choosesEachSlotOfADoublesTurn() {
        val request = parseBattleRequest(doublesMoveRequest)!!
        var turn = TurnChoices.of(request)
        assertEquals(listOf(0, 1), turn.slotsToChoose)
        assertEquals(0, turn.currentSlot)
        assertEquals(listOf(3, 4), turn.switchCandidates(0))
        turn = turn.choose(BattleChoice.Switch(3))
        assertEquals(1, turn.currentSlot)
        // the Pokémon the first slot sends in can't be sent in by the second
        assertEquals(listOf(4), turn.switchCandidates(1))
        assertEquals(MegaEvolution.MEGA_Y, turn.megaEvolution(1))
        turn = turn.choose(BattleChoice.Move(2, 1, MegaEvolution.MEGA_Y))
        assertTrue(turn.isComplete)
        assertEquals("switch 3, move 2 1 megay", turn.command())
        turn = turn.back()
        assertEquals(1, turn.currentSlot)
        turn = turn.back()
        assertEquals(0, turn.currentSlot)
        assertFalse(turn.isComplete)
    }

    @Test
    fun megaEvolvesOnlyOncePerTurn() {
        val request = parseBattleRequest(
            doublesMoveRequest.replace("{\"moves\":[{\"move\":\"Fake Out\"", "{\"canMegaEvo\":true,\"moves\":[{\"move\":\"Fake Out\"")
        )!!
        var turn = TurnChoices.of(request)
        assertEquals(MegaEvolution.MEGA, turn.megaEvolution(0))
        turn = turn.choose(BattleChoice.Move(1, 1, MegaEvolution.MEGA))
        assertNull(turn.megaEvolution(1))
    }

    @Test
    fun passesForAFaintedOrCommandingPokemon() {
        val request = parseBattleRequest(
            doublesMoveRequest.replace(side(*team), side(pokemon("Incineroar", "0 fnt", true), *team.drop(1).toTypedArray()))
        )!!
        val turn = TurnChoices.of(request)
        assertEquals(listOf(1), turn.slotsToChoose)
        assertEquals(1, turn.currentSlot)
        assertEquals("pass, move 1", turn.choose(BattleChoice.Move(1)).command())

        val commanding = parseBattleRequest(
            doublesMoveRequest.replace(side(*team), side(pokemon("Tatsugiri", active = true, commanding = true), *team.drop(1).toTypedArray()))
        )!!
        assertEquals(1, TurnChoices.of(commanding).currentSlot)
    }

    @Test
    fun choosesTheForcedSwitchesAfterAKo() {
        val bench = arrayOf(pokemon("Incineroar", "0 fnt", true), pokemon("Charizard", "0 fnt", true), pokemon("Amoonguss"), pokemon("Garchomp", "0 fnt"))
        val request = parseBattleRequest("""|request|{"forceSwitch":[true,true],"side":${side(*bench)},"rqid":12}""")!!
        assertEquals(BattleRequest.Kind.FORCE_SWITCH, request.kind)
        var turn = TurnChoices.of(request)
        assertEquals(0, turn.currentSlot)
        assertEquals(listOf(3), turn.switchCandidates(0))
        // the last Pokémon left goes in the first slot: the second has none left, and passes
        turn = turn.choose(BattleChoice.Switch(3))
        assertTrue(turn.isComplete)
        assertEquals("switch 3, pass", turn.command())
    }

    @Test
    fun theLastPokemonLeftCanGoInTheSecondSlot() {
        fun turnWith(vararg pokemon: String) =
            TurnChoices.of(parseBattleRequest("""|request|{"forceSwitch":[true,true],"side":${side(*pokemon)},"rqid":12}""")!!)
        val fainted = arrayOf(pokemon("Incineroar", "0 fnt", true), pokemon("Charizard", "0 fnt", true))
        val turn = turnWith(*fainted, pokemon("Amoonguss"), pokemon("Garchomp", "0 fnt"))
        assertTrue(turn.canPass(0))
        val passed = turn.choose(BattleChoice.Pass)
        assertEquals(1, passed.currentSlot)
        // not both
        assertFalse(passed.canPass(1))
        assertEquals("pass, switch 3", passed.choose(BattleChoice.Switch(3)).command())
        // with enough Pokémon for both slots, or a single one to fill
        assertFalse(turnWith(*fainted, pokemon("Amoonguss"), pokemon("Garchomp")).canPass(0))
        val single = parseBattleRequest("""|request|{"forceSwitch":[false,true],"side":${side(*team)},"rqid":5}""")!!
        assertFalse(TurnChoices.of(single).canPass(1))
    }

    @Test
    fun switchesOnlyTheSlotsThatMust() {
        val request = parseBattleRequest("""|request|{"forceSwitch":[false,true],"side":${side(*team)},"rqid":5}""")!!
        val turn = TurnChoices.of(request)
        assertEquals(1, turn.currentSlot)
        assertEquals("pass, switch 4", turn.choose(BattleChoice.Switch(4)).command())
    }

    @Test
    fun revivalBlessingPicksAFaintedPokemon() {
        val bench = arrayOf(
            pokemon("Pawmot", active = true, reviving = true),
            pokemon("Charizard", "0 fnt", true),
            pokemon("Amoonguss"),
            pokemon("Garchomp", "0 fnt"),
        )
        val turn = TurnChoices.of(parseBattleRequest("""|request|{"forceSwitch":[true,false],"side":${side(*bench)},"rqid":9}""")!!)
        assertTrue(turn.isReviving(0))
        // the ally on the field too, not the Pokémon left on the bench
        assertEquals(listOf(2, 4), turn.switchCandidates(0))
        assertEquals("switch 4, pass", turn.choose(BattleChoice.Switch(4)).command())
    }

    @Test
    fun revivalBlessingIsChosenWithNoPokemonLeftToSwitchTo() {
        val bench = arrayOf(
            pokemon("Charizard", active = true),
            pokemon("Pawmot", active = true, reviving = true),
            pokemon("Amoonguss", "0 fnt"),
            pokemon("Garchomp", "0 fnt"),
        )
        val turn = TurnChoices.of(parseBattleRequest("""|request|{"forceSwitch":[false,true],"side":${side(*bench)},"rqid":9}""")!!)
        assertEquals(1, turn.currentSlot)
        assertEquals(listOf(3, 4), turn.switchCandidates(1))
        assertEquals("pass, switch 3", turn.choose(BattleChoice.Switch(3)).command())
    }

    @Test
    fun aTrappedPokemonCantSwitch() {
        val request = parseBattleRequest(doublesMoveRequest.replace("\"canMegaEvoY\":true", "\"trapped\":true"))!!
        assertEquals(emptyList(), TurnChoices.of(request).switchCandidates(1))
    }
}

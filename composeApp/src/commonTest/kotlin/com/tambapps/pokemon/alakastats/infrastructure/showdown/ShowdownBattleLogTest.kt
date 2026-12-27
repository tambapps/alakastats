package com.tambapps.pokemon.alakastats.infrastructure.showdown

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ShowdownBattleLogTest {

    private val start = listOf(
        "|init|battle",
        "|title|Tambapps vs. Opponent",
        "|j|☆Tambapps",
        "|player|p1|Tambapps|102|",
        "|player|p2|Opponent|1|",
        "|gametype|doubles",
        "|start",
        "|switch|p1a: Incineroar|Incineroar, L50, M|100/100",
        "|switch|p1b: Zard|Charizard, L50, M|100/100",
        "|switch|p2a: Rillaboom|Rillaboom, L50, F|100/100",
        "|switch|p2b: Amoonguss|Amoonguss, L50, F|100/100",
        "|turn|1",
    )

    @Test
    fun readsThePlayersAndTheField() {
        val state = readBattleLog(start)
        assertEquals("Tambapps vs. Opponent", state.title)
        assertEquals(mapOf("p1" to "Tambapps", "p2" to "Opponent"), state.players)
        assertEquals("p1", state.mySide("tambapps"))
        assertEquals("Rillaboom", state.targetAt(1, "p1")?.species)
        assertEquals("Amoonguss", state.targetAt(2, "p1")?.species)
        assertEquals("Zard", state.targetAt(-2, "p1")?.name)
        // seen from the second player
        assertEquals("Incineroar", state.targetAt(1, "p2")?.species)
        assertEquals(1, state.turn)
        assertFalse(state.isEnded)
    }

    @Test
    fun followsMegaEvolutionsFaintsAndAllySwitch() {
        val state = readBattleLog(
            start + listOf(
                "|detailschange|p1b: Zard|Charizard-Mega-Y, L50, M",
                "|faint|p2a: Rillaboom",
                "|swap|p1a: Incineroar|1",
            )
        )
        assertEquals("Charizard-Mega-Y", state.field["p1a"]?.species)
        assertEquals("Incineroar", state.field["p1b"]?.species)
        assertTrue(state.field["p2a"]!!.isFainted)
    }

    @Test
    fun keepsTheLastRequestAndError() {
        val request = """|request|{"wait":true,"side":{"name":"Tambapps","id":"p2","pokemon":[]},"rqid":4}"""
        val state = readBattleLog(start + listOf(request, "|error|[Invalid choice] Can't move: Invalid target for Fake Out"))
        assertEquals(4, state.request?.rqid)
        assertEquals(start.size, state.requestIndex)
        assertEquals(start.size + 1, state.lastErrorIndex)
        assertEquals("p2", state.mySide("Tambapps"))
    }

    @Test
    fun tellsTheChoiceMadeBeforeJoiningAgain() {
        fun request(rqid: Int) = """|request|{"active":[{"moves":[]}],"side":{"name":"Tambapps","id":"p1","pokemon":[]},"rqid":$rqid}"""
        val rejoined = start + listOf(request(4), "|sentchoice|move 1 2, switch 3")
        assertFalse(readBattleLog(start + request(4)).isChoiceSent)
        assertTrue(readBattleLog(rejoined).isChoiceSent)
        // the next request is to answer
        assertFalse(readBattleLog(rejoined + request(5)).isChoiceSent)
        assertTrue(isAppOnlyBattleLine("|sentchoice|move 1 2, switch 3"))
    }

    @Test
    fun readsTheTimer() {
        val on = readBattleLog(start + listOf(
            "|inactive|Battle timer is ON: inactive players will automatically lose when time's up. (requested by Opponent)",
            "|inactive|Time left: 45 sec this turn | 280 sec total",
            "|inactive|Opponent has 30 seconds left this turn.",
        ))
        assertTrue(on.timer.isOn)
        assertEquals(45, on.timer.secondsLeft)
        assertEquals(start.size + 1, on.timer.secondsLeftIndex)
        val off = readBattleLog(start + listOf("|inactive|Battle timer is ON: x", "|inactiveoff|Battle timer is now OFF."))
        assertFalse(off.timer.isOn)
        // a refusal leaves it on
        val refused = readBattleLog(start + listOf("|inactive|Battle timer is ON: x", "|inactiveoff|The timer can't be re-enabled so soon"))
        assertTrue(refused.timer.isOn)
    }

    @Test
    fun readsTheSecondsLeftSaidToEveryone() {
        // joined again: the player's own seconds aren't said again
        val rejoined = start + "|inactive|Tambapps reconnected and has 45 seconds left."
        assertEquals(PlayerClock(45, start.size), readBattleLog(rejoined).timer.clockOf("Tambapps"))
        assertNull(readBattleLog(rejoined).timer.clockOf("Opponent"))
        // the last line said is the right one
        val own = rejoined + "|inactive|Time left: 55 sec this turn | 280 sec total"
        assertEquals(55, readBattleLog(own).timer.clockOf("Tambapps")?.seconds)
        assertEquals(30, readBattleLog(own + "|inactive|Tambapps has 30 seconds left.").timer.clockOf("Tambapps")?.seconds)
        assertEquals(20, readBattleLog(own + "|inactive|Tambapps has 20 seconds left this turn.").timer.clockOf("Tambapps")?.seconds)
        // what was said of the previous turn no longer holds
        assertNull(readBattleLog(rejoined + "|turn|2").timer.clockOf("Tambapps"))
        assertEquals(55, readBattleLog(own + "|turn|2").timer.clockOf("Tambapps")?.seconds)
    }

    @Test
    fun tellsWhyTheTimerStaysOn() {
        fun timer(vararg lines: String) = readBattleLog(start + lines).timer
        val on = "|inactive|Battle timer is ON: inactive players will automatically lose when time's up."
        assertNull(timer("$on (requested by Tambapps)").whyStaysOn("Tambapps"))
        val opponentWants = "The timer stays on until your opponent turns it off too"
        assertEquals(opponentWants, timer("$on (requested by Opponent)").whyStaysOn("Tambapps"))
        val both = arrayOf("$on (requested by Tambapps)", "|inactive|Opponent also wants the timer to be on.")
        assertEquals(opponentWants, timer(*both).whyStaysOn("Tambapps"))
        val opponentGaveUp = "|inactive|Opponent no longer wants the timer on, but the timer is staying on because tambapps still does."
        assertNull(timer(*both, opponentGaveUp).whyStaysOn("Tambapps"))
        // turned on by Showdown
        assertEquals("The timer can't be turned off: Showdown turned it on for this battle", timer(on).whyStaysOn("Tambapps"))
        assertNull(timer(on, "|inactiveoff|Battle timer is now OFF.").whyStaysOn("Tambapps"))

        val refused = timer("|inactiveoff|The timer can't be re-enabled so soon after disabling it (5 seconds remaining).")
        assertEquals(start.size, refused.refusalIndex)
        assertFalse(refused.isOn)
    }

    @Test
    fun readsTheTimeBeforeTheNextGame() {
        val ended = start + listOf("|inactive|Opponent disconnected and has a minute to reconnect!", "|win|Tambapps")
        assertNull(readBattleLog(ended).nextGameClock)
        val asked = readBattleLog(ended + "|inactive|Opponent has 30 seconds to confirm battle start!")
        assertEquals(PlayerClock(30, ended.size), asked.nextGameClock)
        // they're back
        assertEquals(emptyMap(), asked.timer.disconnections)
        val away = readBattleLog(ended + "|inactive|Opponent has 20 seconds to reconnect!")
        assertNull(away.nextGameClock)
        assertEquals(mapOf<String, Int?>("opponent" to 20), away.timer.disconnections)
    }

    @Test
    fun followsTheDisconnections() {
        fun disconnections(vararg messages: String) =
            readBattleLog(start + messages.map { "|inactive|$it" }).timer.disconnections
        assertEquals(mapOf<String, Int?>("opponent" to 60), disconnections("Opponent disconnected and has a minute to reconnect!"))
        val left = "Opponent disconnected and has 45 seconds to reconnect!"
        assertEquals(mapOf<String, Int?>("opponent" to 45), disconnections(left))
        assertEquals(mapOf<String, Int?>("opponent" to 30), disconnections(left, "Opponent has 30 seconds to reconnect!"))
        assertEquals(mapOf<String, Int?>("opponent" to null), disconnections("Opponent disconnected!"))
        assertEquals(mapOf<String, Int?>("opponent" to null), disconnections("Opponent disconnected and has no disconnection time left!"))
        assertEquals(emptyMap(), disconnections(left, "Opponent reconnected."))
        assertEquals(emptyMap(), disconnections(left, "Opponent reconnected and has 40 seconds left."))
    }

    @Test
    fun readsTheEnd() {
        assertEquals("Opponent", readBattleLog(start + "|win|Opponent").winner)
        assertTrue(readBattleLog(start + "|tie").isEnded)
    }

    @Test
    fun readsTheNextGameOfABestOf() {
        val ask = "|c|~|/uhtml controls,<div class=\"infobox\"><p style=\"margin:6px\">Are you ready for game 2, Tambapps?</p>" +
            "<p style=\"margin:6px\"><button class=\"button notifying\" name=\"send\" value=\"/msgroom battle-gen9vgcbo3-1,/confirmready\">I'm ready!</button></p></div>"
        val waiting = "|c|~|/uhtml controls,<div class=\"infobox\"><p>Are you ready for game 2, Tambapps?</p><p>" +
            "<button class=\"button\" disabled><i class=\"fa fa-check\"></i> I'm ready!</button> &ndash; waiting for opponent...</p></div>"
        assertEquals("/msgroom battle-gen9vgcbo3-1,/confirmready", readBattleLog(start + ask).nextGame?.command)
        assertEquals(NextGamePrompt(null), readBattleLog(start + ask + waiting).nextGame)
        assertNull(readBattleLog(start + ask + "|c|~|/uhtml controls,").nextGame)
        assertTrue(isAppOnlyBattleLine(ask))
        assertTrue(isAppOnlyBattleLine("|request|{}"))
        assertFalse(isAppOnlyBattleLine("|switch|p1a: Incineroar|Incineroar, L50, M|100/100"))
    }

    @Test
    fun recognizesTheRoomOfABestOfSet() {
        // titled with the players' names as its games are
        assertTrue(isBestOfSetInit(ShowdownMessage("game-bestof3-gen9championsvgc2026regmbbo3-1", listOf("|init|battle", "|title|Tambapps vs. Opponent"))))
        assertFalse(isBestOfSetInit(ShowdownMessage("battle-gen9championsvgc2026regmbbo3-2", listOf("|init|battle", "|title|Tambapps vs. Opponent"))))
    }

    private val preview = listOf(
        "|init|battle",
        "|player|p1|Tambapps|102|",
        "|player|p2|Opponent|1|",
        "|gametype|doubles",
        "|clearpoke",
        "|poke|p1|Incineroar, L50, M|item",
        "|poke|p1|Charizard, L50, M|item",
        "|poke|p1|Garchomp, L50, F|item",
        "|poke|p2|Rillaboom, L50, F|item",
        "|poke|p2|Amoonguss, L50, F|item",
        "|poke|p2|Urshifu-*, L50, M|item",
        "|poke|p2|Kangaskhan, L50, F|item",
        "|teampreview|4",
        "|start",
        "|switch|p1a: Incineroar|Incineroar, L50, M|198/198",
        "|switch|p1b: Zard|Charizard, L50, M|153/153",
        "|switch|p2a: Rillaboom|Rillaboom, L50, F|100/100",
        "|switch|p2b: Urshifu|Urshifu-Rapid-Strike, L50, M|100/100",
        "|turn|1",
    )

    @Test
    fun readsTheTeamsFromTeamPreview() {
        val state = readBattleLog(preview)
        val opponent = state.teams.getValue("p2")
        assertEquals(listOf("Rillaboom", "Amoonguss", "Urshifu-Rapid-Strike", "Kangaskhan"), opponent.map { it.species })
        assertEquals(listOf(true, false, true, false), opponent.map { it.isRevealed })
        assertEquals(listOf(true, false, true, false), opponent.map { it.isActive })
        assertEquals("Zard", state.teams.getValue("p1")[1].name)
        assertEquals(1f, opponent[0].hpFraction)
    }

    @Test
    fun followsTheHpAndTheStatusOfTheTeams() {
        val state = readBattleLog(
            preview + listOf(
                "|-damage|p2a: Rillaboom|45/100",
                "|-status|p2a: Rillaboom|brn",
                "|-damage|p2a: Rillaboom|39/100 brn|[from] brn",
                "|-damage|p1b: Zard|51/153",
                "|-status|p1b: Zard|par",
                "|-curestatus|p1b: Zard|par|[msg]",
                "|-heal|p1b: Zard|102/153",
                "|-damage|p2b: Urshifu|0 fnt",
                "|faint|p2b: Urshifu",
                "|switch|p2b: Kanga|Kangaskhan, L50, F|100/100",
                "|detailschange|p2b: Kanga|Kangaskhan-Mega, L50, F",
                "|-status|p2b: Kanga|tox",
                "|switch|p2a: Amoonguss|Amoonguss, L50, F|100/100",
                "|-cureteam|p2a: Amoonguss|[from] move: Aromatherapy",
            )
        )
        val opponent = state.teams.getValue("p2")
        val rillaboom = opponent[0]
        assertEquals(0.39f, rillaboom.hpFraction)
        assertEquals("", rillaboom.status)
        assertFalse(rillaboom.isActive)
        assertTrue(opponent[2].isFainted)
        assertEquals(0f, opponent[2].hpFraction)
        assertEquals("Kangaskhan-Mega", opponent[3].species)
        assertEquals("", opponent[3].status)
        assertEquals(listOf(false, true, false, true), opponent.map { it.isActive })
        val zard = state.teams.getValue("p1")[1]
        assertEquals("", zard.status)
        assertEquals(102f / 153f, zard.hpFraction)
    }

    @Test
    fun readsWhatTheBattleRevealedOfAPokemon() {
        val state = readBattleLog(
            preview + listOf(
                "|move|p2a: Rillaboom|Fake Out|p1a: Incineroar",
                "|move|p2a: Rillaboom|Grassy Glide|p1b: Zard",
                "|move|p2a: Rillaboom|Fake Out|p1a: Incineroar|[still]",
                "|move|p2b: Urshifu|Metronome|p2b: Urshifu",
                "|move|p2b: Urshifu|Thunderbolt|p1a: Incineroar|[from]move: Metronome",
                "|-damage|p1a: Incineroar|150/198|[from] item: Rocky Helmet|[of] p2a: Rillaboom",
                "|-ability|p2b: Urshifu|Unseen Fist",
                "|-enditem|p2b: Urshifu|Focus Sash",
                "|-heal|p1a: Incineroar|160/198|[from] item: Sitrus Berry",
            )
        )
        val (rillaboom, _, urshifu) = state.teams.getValue("p2")
        assertEquals(listOf("Fake Out", "Grassy Glide"), rillaboom.moves)
        assertEquals("Rocky Helmet", rillaboom.item)
        assertFalse(rillaboom.isItemUsed)
        assertEquals(listOf("Metronome"), urshifu.moves)
        assertEquals("Unseen Fist", urshifu.ability)
        assertEquals("Focus Sash", urshifu.item)
        assertTrue(urshifu.isItemUsed)
        assertEquals("Sitrus Berry", state.teams.getValue("p1")[0].item)
    }

    @Test
    fun aBerryIsGoneOnceItHealed() {
        val eaten = preview + listOf(
            "|-enditem|p2a: Rillaboom|Sitrus Berry|[eat]",
            "|-heal|p2a: Rillaboom|70/100|[from] item: Sitrus Berry",
        )
        val rillaboom = readBattleLog(eaten).teams.getValue("p2")[0]
        assertEquals("Sitrus Berry", rillaboom.item)
        assertTrue(rillaboom.isItemUsed)
        // until it gets it back
        val harvested = readBattleLog(eaten + "|-item|p2a: Rillaboom|Sitrus Berry|[from] ability: Harvest")
        assertFalse(harvested.teams.getValue("p2")[0].isItemUsed)
    }

    @Test
    fun aStolenItemChangesHands() {
        val magician = readBattleLog(
            preview + "|-item|p2a: Rillaboom|Leftovers|[from] ability: Magician|[of] p1a: Incineroar"
        )
        val thief = magician.teams.getValue("p2")[0]
        assertEquals("Magician", thief.ability)
        assertEquals("Leftovers", thief.item)
        assertFalse(thief.isItemUsed)
        val victim = magician.teams.getValue("p1")[0]
        assertNull(victim.ability)
        assertEquals("Leftovers", victim.item)
        assertTrue(victim.isItemUsed)

        val pickpocket = readBattleLog(
            preview + listOf(
                "|-enditem|p1a: Incineroar|Leftovers|[silent]|[from] ability: Pickpocket|[of] p1a: Incineroar",
                "|-item|p2a: Rillaboom|Leftovers|[from] ability: Pickpocket|[of] p1a: Incineroar",
            )
        )
        assertEquals("Pickpocket", pickpocket.teams.getValue("p2")[0].ability)
        assertNull(pickpocket.teams.getValue("p1")[0].ability)
        assertTrue(pickpocket.teams.getValue("p1")[0].isItemUsed)
    }

    @Test
    fun tellsWhoseAbilityOrItemAnEffectIs() {
        val state = readBattleLog(
            preview + listOf(
                "|-heal|p2a: Rillaboom|100/100|[from] ability: Water Absorb|[of] p1a: Incineroar",
                "|-heal|p1b: Zard|153/153|[from] item: Shell Bell|[of] p2b: Urshifu",
                "|-item|p2b: Urshifu|Choice Band|[from] ability: Frisk|[of] p1a: Incineroar",
            )
        )
        val (incineroar, zard) = state.teams.getValue("p1")
        val (rillaboom, _, urshifu) = state.teams.getValue("p2")
        assertEquals("Water Absorb", rillaboom.ability)
        assertEquals("Shell Bell", zard.item)
        assertEquals("Frisk", incineroar.ability)
        assertNull(urshifu.ability)
        assertEquals("Choice Band", urshifu.item)
        // healed by its ally
        val healed = readBattleLog(preview + "|-heal|p2a: Rillaboom|100/100|[from] ability: Hospitality|[of] p2b: Urshifu")
        assertNull(healed.teams.getValue("p2")[0].ability)
        assertEquals("Hospitality", healed.teams.getValue("p2")[2].ability)
    }

    @Test
    fun givesWhatAnIllusionDidToThePokemonItWas() {
        val withZoroark = preview.flatMap { if ("Kangaskhan" in it) listOf(it, "|poke|p2|Zoroark-Hisui, L50, M|item") else listOf(it) }
        val state = readBattleLog(
            withZoroark + listOf(
                "|move|p2a: Rillaboom|Fake Out|p1a: Incineroar",
                "|-damage|p2a: Rillaboom|80/100",
                "|switch|p2a: Amoonguss|Amoonguss, L50, F|100/100",
                // Zoroark as Rillaboom
                "|switch|p2a: Rillaboom|Rillaboom, L50, F|100/100",
                "|move|p2a: Rillaboom|Nasty Plot|p2a: Rillaboom",
                "|-boost|p2a: Rillaboom|spa|2",
                "|-damage|p2a: Rillaboom|90/100|[from] item: Life Orb",
                "|-damage|p2a: Rillaboom|30/100",
                "|replace|p2a: Zoro|Zoroark-Hisui, L50, M",
                "|-end|p2a: Zoro|Illusion",
            )
        )
        val team = state.teams.getValue("p2")
        val rillaboom = team[0]
        assertEquals(0.8f, rillaboom.hpFraction)
        assertEquals(listOf("Fake Out"), rillaboom.moves)
        assertNull(rillaboom.item)
        assertFalse(rillaboom.isActive)
        val zoroark = team[4]
        assertEquals("Zoro", zoroark.name)
        assertEquals(0.3f, zoroark.hpFraction)
        assertEquals(listOf("Nasty Plot"), zoroark.moves)
        assertEquals("Life Orb", zoroark.item)
        assertEquals("Illusion", zoroark.ability)
        assertTrue(zoroark.isActive)
        assertEquals(5, team.size)
        // it didn't leave the field
        assertEquals(2, state.field["p2a"]?.boost("spa"))
        assertEquals("Zoroark-Hisui", state.field["p2a"]?.species)
    }

    @Test
    fun aPokemonOnlyImitatedWasNotSentOut() {
        val state = readBattleLog(
            preview + listOf(
                "|switch|p2a: Kanga|Kangaskhan, L50, F|100/100",
                "|-damage|p2a: Kanga|50/100",
                "|replace|p2a: Zoroark|Zoroark, L50, M",
            )
        )
        val team = state.teams.getValue("p2")
        val kangaskhan = team[3]
        assertFalse(kangaskhan.isRevealed)
        assertNull(kangaskhan.name)
        assertEquals(1f, kangaskhan.hpFraction)
        assertEquals("Zoroark", team[4].name)
        assertEquals(0.5f, team[4].hpFraction)
    }

    @Test
    fun readsTheOpenTeamSheets() {
        val state = readBattleLog(preview + "|showteam|p2|Rillaboom||MiracleSeed|GrassySurge|FakeOut,GrassyGlide||||||50|")
        assertEquals(listOf("Fake Out", "Grassy Glide"), state.sheets.getValue("p2").single().moves)
    }

    @Test
    fun keepsTheStatusOfAPokemonOffTheField() {
        val state = readBattleLog(
            preview + listOf(
                "|-status|p2a: Rillaboom|psn",
                "|switch|p2a: Amoonguss|Amoonguss, L50, F|100/100",
            )
        )
        val rillaboom = state.teams.getValue("p2")[0]
        assertEquals("psn", rillaboom.status)
        assertFalse(rillaboom.isActive)
    }

    @Test
    fun followsTheBoostsUntilTheSwitch() {
        val state = readBattleLog(
            start + listOf(
                "|-unboost|p2a: Rillaboom|atk|1",
                "|-unboost|p2b: Amoonguss|atk|1",
                "|-boost|p1b: Zard|spa|2",
                "|-boost|p1b: Zard|spa|6",
                "|-setboost|p1a: Incineroar|atk|6",
                "|-unboost|p1a: Incineroar|def|1",
                "|-clearnegativeboost|p1a: Incineroar",
                "|switch|p2b: Gholdengo|Gholdengo, L50|100/100",
            )
        )
        assertEquals(mapOf("atk" to -1), state.field["p2a"]?.boosts)
        // capped at +6
        assertEquals(6, state.field["p1b"]?.boost("spa"))
        assertEquals(mapOf("atk" to 6), state.field["p1a"]?.boosts)
        // a Pokémon switching in has none
        assertEquals(emptyMap(), state.field["p2b"]?.boosts)
        val hazed = readBattleLog(start + listOf("|-boost|p1b: Zard|spa|1", "|-clearallboost"))
        assertEquals(0, hazed.field["p1b"]?.boost("spa"))
        // kept by a mega evolution and an Ally Switch
        val moved = readBattleLog(
            start + listOf(
                "|-boost|p1b: Zard|spa|1",
                "|detailschange|p1b: Zard|Charizard-Mega-Y, L50, M",
                "|swap|p1b: Zard|0",
            )
        )
        assertEquals(1, moved.field["p1a"]?.boost("spa"))
        assertEquals("Charizard-Mega-Y", moved.field["p1a"]?.species)
    }

    @Test
    fun passesTheBoostsOn() {
        val boosted = start + listOf(
            "|-boost|p1a: Incineroar|atk|2",
            "|-start|p1a: Incineroar|Substitute",
            "|-start|p1a: Incineroar|move: Leech Seed",
            "|-start|p1a: Incineroar|Salt Cure",
        )
        fun switched(from: String) =
            readBattleLog(boosted + "|switch|p1a: Garchomp|Garchomp, L50, F|100/100$from").field.getValue("p1a")

        val passed = switched("|[from] Baton Pass")
        assertEquals("Garchomp", passed.species)
        assertEquals(mapOf("atk" to 2), passed.boosts)
        assertEquals(setOf("Substitute", "Leech Seed"), passed.volatiles)
        // only the substitute
        val shedTail = switched("|[from] Shed Tail")
        assertEquals(emptyMap(), shedTail.boosts)
        assertEquals(setOf("Substitute"), shedTail.volatiles)
        val uTurn = switched("|[from] U-turn")
        assertEquals(emptyMap(), uTurn.boosts)
        assertEquals(emptySet(), uTurn.volatiles)
    }

    @Test
    fun swapsTheBoosts() {
        val boosted = start + listOf(
            "|-boost|p1a: Incineroar|atk|2",
            "|-boost|p1a: Incineroar|def|1",
            "|-unboost|p2a: Rillaboom|def|1",
            "|-boost|p2a: Rillaboom|spd|3",
        )
        val guardSwap = readBattleLog(boosted + "|-swapboost|p1a: Incineroar|p2a: Rillaboom|def, spd|[from] move: Guard Swap").field
        assertEquals(mapOf("atk" to 2, "def" to -1, "spd" to 3), guardSwap["p1a"]?.boosts)
        assertEquals(mapOf("def" to 1), guardSwap["p2a"]?.boosts)
        val heartSwap = readBattleLog(boosted + "|-swapboost|p1a: Incineroar|p2a: Rillaboom|[from] move: Heart Swap").field
        assertEquals(mapOf("def" to -1, "spd" to 3), heartSwap["p1a"]?.boosts)
        assertEquals(mapOf("atk" to 2, "def" to 1), heartSwap["p2a"]?.boosts)
    }

    @Test
    fun followsTheWeatherTerrainsAndSides() {
        val state = readBattleLog(
            start + listOf(
                "|-weather|SunnyDay|[from] ability: Drought|[of] p1b: Zard",
                "|-fieldstart|move: Grassy Terrain|[from] ability: Grassy Surge|[of] p2a: Rillaboom",
                "|-fieldstart|move: Psychic Terrain",
                "|-fieldstart|move: Gravity",
                "|-sidestart|p2: Opponent|Reflect",
                "|-sidestart|p2: Opponent|move: Light Screen",
                "|-sidestart|p1: Tambapps|move: Tailwind",
                "|-sidestart|p1: Tambapps|Spikes",
                "|-sidestart|p1: Tambapps|Spikes",
                "|-sideend|p2: Opponent|Reflect",
                "|-start|p1a: Incineroar|move: Leech Seed",
                "|-start|p1b: Zard|Charge",
                "|-end|p1b: Zard|Charge",
            )
        )
        val conditions = state.conditions
        assertEquals("SunnyDay", conditions.weather)
        assertEquals("Psychic Terrain", conditions.terrain)
        assertTrue("Gravity" in conditions.fieldConditions)
        assertEquals(setOf("Light Screen"), conditions.side("p2").conditions)
        assertTrue(conditions.side("p1").has("Tailwind"))
        assertEquals(2, conditions.side("p1").spikesLayers)
        assertEquals(setOf("Leech Seed"), state.field["p1a"]?.volatiles)
        assertEquals(emptySet(), state.field["p1b"]?.volatiles)
        // the Drought revealed the ability as before
        assertEquals("Drought", state.teams.getValue("p1")[1].ability)
        val ended = readBattleLog(
            start + listOf("|-weather|RainDance", "|-weather|none", "|-fieldstart|move: Gravity", "|-fieldend|move: Gravity")
        )
        assertNull(ended.conditions.weather)
        assertTrue(ended.conditions.fieldConditions.isEmpty())
    }

    @Test
    fun chatSenderId_readsTheWriterOfAChatMessage() {
        assertEquals("opponent", chatSenderId("|c| Opponent|gl hf"))
        assertEquals("tambapps", chatSenderId("|c|+Tam Bapps|a | in the message"))
        assertEquals("opponent", chatSenderId("|c:|1734950000|☆Opponent|gg"))
        assertEquals("opponent", chatSenderId("|chat|Opponent|gg"))
        // Showdown's own messages
        assertEquals("", chatSenderId("|c|~|/uhtml bestof,<b>Game 1</b>"))
        assertNull(chatSenderId("|turn|1"))
        assertNull(chatSenderId("|c"))
    }
}

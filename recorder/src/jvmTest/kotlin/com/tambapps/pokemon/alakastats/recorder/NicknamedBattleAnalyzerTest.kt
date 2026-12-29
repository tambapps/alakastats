package com.tambapps.pokemon.alakastats.recorder

import kotlinx.coroutines.test.runTest
import kotlin.math.roundToInt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * On the text read in 3 ranked double battles of a stream in French, in 720p: the streamer's webcam hides the first
 * row of the team preview, a shiny Charizard holding its Mega Stone, and the opponents gave nicknames to their Pokémon.
 * Some of the opponents' Pokémon are shiny: their sprites aren't recognized
 */
class NicknamedBattleAnalyzerTest {

    private val frames = transcript("/ranked-battles-with-nicknames.transcript.json.gz")

    /** the opponents' team previews, cut out of the video */
    private val video = object : BattleVideo {
        override val durationSeconds = 4597.0
        override suspend fun transcribe(intervalSeconds: Double, onProgress: (Double) -> Unit) = frames
        // the selection isn't what's tested here: only the Pokémon seen in battle
        override suspend fun whiteShare(t: Double, box: Box) = 0.0
        override suspend fun cropPng(t: Double, box: Box) = byteArrayOf(1)
        override suspend fun pixels(t: Double, box: Box): Pixels? {
            // the player's sprites aren't cut out: the hidden row is told by its item
            if (box.x < 0.5) return null
            // nor the icons of the types, smaller
            if (box.w < 0.09) return null
            val index = ((box.y - 0.139) / 0.1165).roundToInt()
            // nor the icons of the HP bars, above
            if (index < 0) return null
            val opponent = when {
                t < 2400 -> "mule"
                t < 3700 -> "acid"
                else -> "lou"
            }
            return teamPreviewSprite("$opponent-$index")
        }
    }

    private suspend fun battles() = BattleAnalyzer(championsDex(), championsSpriteMatcher).analyze(frames, video)

    @Test
    fun theRowHiddenByTheWebcamIsToldByItsMegaStone() = runTest {
        val battles = battles()
        assertEquals(3, battles.size)
        for (battle in battles) {
            assertEquals(
                listOf("charizard", "regidrago", "basculegion", "metagross", "whimsicott", "sneasler"),
                battle.player.team.map { it.speciesId },
            )
            // read "Dracaunte Y" or "Uracautite Y"
            assertEquals("charizardite-y", battle.player.team.first().itemId)
            assertTrue(battle.warnings.none { "of the 6 Pokémon of the player" in it }, "${battle.warnings}")
        }
        // brought: seen in battle, sent out as "Dracaufeu de rang Champion"
        assertEquals(listOf("whimsicott", "sneasler", "charizard", "regidrago"), battles[1].player.picks)
        assertEquals(listOf("whimsicott", "charizard"), battles[2].player.leads)
    }

    @Test
    fun theNicknamesAreToldByTheMovesAbilitiesAndMegaOfTheirPokemon() = runTest {
        val battle = battles()[0]
        assertEquals(
            listOf("excadrill", "salamence", "tyranitar", "indeedee", "sneasler", "corviknight"),
            battle.opponent.preview,
        )
        val nicknames = battle.events.filter { it.nickname != null }.associate { it.nickname to it.speciesId }
        assertEquals<Map<String?, String?>>(
            mapOf(
                // "Le Mence Sana ennemi méga-évolue en Méga-Drattak !"
                "mence sana" to "salamence",
                // "Rapace", "Vent Arrière" and "Atterrissage": only Corviknight learns them all
                "palmieri" to "corviknight",
                // "Cavalerie Lourde", Salamence and Corviknight being taken
                "gervasoni" to "excadrill",
                // "Sable Volant"
                "quando provo" to "tyranitar",
            ),
            nicknames,
        )
        assertEquals(listOf("excadrill", "tyranitar"), battle.opponent.leads)
        assertEquals(listOf("excadrill", "tyranitar", "corviknight", "salamence"), battle.opponent.revealed.map { it.speciesId })
        val salamence = battle.opponent.revealed.last()
        assertTrue(salamence.megaEvolved)
        assertEquals(listOf("salamencite"), salamence.itemIds)
        assertEquals(Side.OPPONENT, battle.winner)
        assertEquals("forfait", battle.endReason)
        // but the selection, not tested here
        assertEquals(emptyList(), battle.warnings.filter { "selected" !in it })
    }

    @Test
    fun aMessageOnTwoLinesIsReadAsOne() = runTest {
        val battle = battles()[1]
        // "AcidReign envoie GoliSlopPod de rang Champion" then "et LifeOrbTrust de rang Champion !"
        val sentOut = battle.events.filter { it.kind == BattleEvent.Kind.SWITCH_IN && it.side == Side.OPPONENT }
        assertEquals(listOf("golisloppod", "lifeorbtrust"), sentOut.take(2).map { it.nickname })
        // its Mega: "Méga-Sarmuraï"
        assertEquals(listOf("golisopod"), battle.opponent.leads)
        assertTrue(battle.opponent.revealed.single().megaEvolved)
        // Fake Out and Parting Shot: Incineroar, Grimmsnarl or others, the shiny Grimmsnarl's sprite not being recognized
        assertTrue("the species of the opponent's Pokémon named \"lifeorbtrust\" wasn't found" in battle.warnings)
        // both leads are known once it's told
        val unknown = battle.opponent.unknownNicknames.single { it.nickname == "lifeorbtrust" }
        assertTrue(unknown.lead)
        assertTrue(battle.warnings.containsAll(unknown.warnings), "${unknown.warnings}")
        assertEquals(2, unknown.warnings.size)
        assertEquals(Side.PLAYER, battle.winner)
    }

    @Test
    fun aNicknameNotFoundHasTheSpeciesNothingRulesOut() {
        val warning = "the species of the opponent's Pokémon named \"jeff\" wasn't found"
        fun event(kind: BattleEvent.Kind, detail: String?, text: String) =
            BattleEvent(10.0, kind, Side.OPPONENT, null, detail, text, "jeff")
        fun unknown(preview: List<String?>, leads: List<String>) = BattleAnalyzer(championsDex(), championsSpriteMatcher).unknownNicknames(
            nicknames = mapOf("jeff" to warning),
            events = listOf(
                event(BattleEvent.Kind.SWITCH_IN, null, "AcidReign envoie Jeff !"),
                event(BattleEvent.Kind.MOVE, "dragon-claw", "Le Jeff ennemi utilise Draco-Griffe !"),
            ),
            preview = preview,
            taken = listOf("golisopod"),
            leads = leads,
        ).single()

        val preview = listOf("venusaur", "garchomp", "golisopod", "charizard", "politoed", "grimmsnarl")
        val leadsWarning = "1 leads of the opponent found instead of 2"
        assertEquals(
            UnknownNickname("jeff", listOf("garchomp", "charizard"), lead = true, warnings = listOf(warning, leadsWarning)),
            unknown(preview, leads = listOf("golisopod")),
        )
        // the other lead wasn't read either: telling this one isn't enough
        assertEquals(listOf(warning), unknown(preview, leads = emptyList()).warnings)
        // one of the preview not recognized may be any of the many others learning it: only those recognized are offered
        assertEquals(
            listOf("garchomp", "charizard"),
            unknown(preview.map { id -> id.takeIf { it != "venusaur" } }, leads = listOf("golisopod")).candidates,
        )
    }

    @Test
    fun aMoveOnlyOneSpeciesLearnsTellsItEvenWithAPokemonOfThePreviewNotRecognized() = runTest {
        val battle = battles()[2]
        // the shiny Dragapult isn't recognized
        assertEquals(null, battle.opponent.preview.first())
        // "Génusection": only Kingambit learns it
        assertEquals("kingambit", battle.events.first { it.nickname == "nepo" }.speciesId)
        assertEquals(listOf("froslass", "kingambit"), battle.opponent.leads)
    }
}

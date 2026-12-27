package com.tambapps.pokemon.alakastats.recorder

import kotlinx.coroutines.test.runTest
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * On three extracts of a stream of battles watched in spectator mode: the text read by Vision every 0.5 s, the sprites of
 * the team previews, and the icons lit or with a K.O. badge at the times they're looked at
 */
class SpectatedBattleAnalyzerTest {

    /** The extract's icons are drawn from what was read on them, see [SideIconsTest] for real ones */
    private class SpectatedVideo(private val name: String, val frames: List<FrameText>) : BattleVideo {
        private val icons = SpectatedVideo::class.java.getResource("/spectated/$name.icons.txt")!!.readText().trim().lines()
            .map { it.split(" ") }
            .associate { (t, side, state) -> (t.toDouble() to (side == "L")) to state }

        override val durationSeconds = frames.last().t
        override suspend fun transcribe(intervalSeconds: Double, onProgress: (Double) -> Unit) = frames
        override suspend fun whiteShare(t: Double, box: Box) = 0.0
        override suspend fun cropPng(t: Double, box: Box) = byteArrayOf(1)

        override suspend fun pixels(t: Double, box: Box): Pixels? {
            val left = box.x < 0.5
            if (box == SideIcons.column(left)) {
                val key = icons.keys.filter { it.second == left }.minBy { abs(it.first - t) }
                val (onField, fainted) = icons.getValue(key).split("/")
                return column(onField.map(Char::digitToInt), fainted.map(Char::digitToInt))
            }
            val index = (box.y - 0.158) / 0.1167
            // a Pokémon of the team preview: the icons are smaller
            if (box.w < 0.09) return null
            return resourcePixels("/spectated/$name-${if (left) "left" else "right"}-${index.roundToInt()}.png")
        }

        private fun column(onField: List<Int>, fainted: List<Int>): Pixels {
            val width = 96
            val height = 570
            val rgba = ByteArray(width * height * 4)
            for (y in 0 until height) for (x in 0 until width) {
                // an icon is 72 pixels wide and high, the next one 100 pixels below
                val index = y / 100
                val color = when {
                    index in fainted && x >= 60 && y % 100 in 36..80 -> listOf(200, 40, 60)
                    index in onField && x < 72 && y % 100 < 72 -> listOf(230, 220, 60)
                    else -> listOf(90, 90, 100)
                }
                color.forEachIndexed { i, c -> rgba[(y * width + x) * 4 + i] = c.toByte() }
            }
            return Pixels(width, height, rgba)
        }
    }

    private suspend fun analyze(name: String, keep: (FrameText) -> Boolean = { true }): List<RecordedBattle> {
        val video = SpectatedVideo(name, transcript("/spectated/$name.transcript.json.gz").filter(keep))
        return BattleAnalyzer(championsDex(), championsSpriteMatcher).analyze(video.frames, video)
    }

    private fun RecordedBattle.fainted() = opponent.revealed.filter { it.fainted }.map { it.speciesId }.toSet()

    @Test
    fun aBattleWatchedIsGivenFromBothSides() = runTest {
        val battle = analyze("series").first()
        val other = assertNotNull(battle.otherSide)
        assertTrue(battle.spectated && other.spectated)
        assertEquals("Noslen" to "Herouka", battle.player.name to battle.opponent.name)
        assertEquals("Herouka" to "Noslen", other.player.name to other.opponent.name)
        assertEquals(Side.OPPONENT, battle.winner)
        assertEquals(Side.PLAYER, other.winner)

        assertEquals(listOf("metagross", "indeedee-f"), battle.player.leads)
        assertEquals(setOf("metagross", "indeedee-f", "whimsicott", "regidrago"), battle.player.picks.toSet())
        assertEquals(battle.player.picks.toSet(), other.opponent.revealed.map { it.speciesId }.toSet())
        // Charizard is a shiny one, not recognized
        assertTrue(battle.player.team.map { it.speciesId }
            .containsAll(listOf("whimsicott", "regidrago", "indeedee-f", "sneasler", "metagross")))
        // only the items revealed
        assertEquals(
            mapOf("metagross" to "metagrossite", "indeedee-f" to "rocky-helmet", "regidrago" to "life-orb"),
            battle.player.team.filter { it.itemId != null }.associate { it.speciesId to it.itemId },
        )

        // all shown under nicknames: "Tynaanocif", "Minotoast", "Drattacos" and "Kesratoria"
        assertEquals(listOf("tyranitar", "excadrill"), battle.opponent.leads)
        assertEquals(listOf("tyranitar", "excadrill", "primarina", "salamence"), battle.opponent.revealed.map { it.speciesId })
        assertTrue(battle.opponent.revealed.last().megaEvolved)
        assertEquals(setOf("tyranitar", "excadrill", "primarina"), battle.fainted())
        assertEquals(
            listOf("tyranitar", "salamence", "sneasler", "excadrill", "primarina", "rillaboom"),
            battle.opponent.preview,
        )
        assertTrue(battle.events.none { it.side != null && it.speciesId == null })
        assertEquals(battle.events.count { it.side == Side.PLAYER }, other.events.count { it.side == Side.OPPONENT })
        assertEquals(emptyList(), battle.warnings)
    }

    @Test
    fun thePartsOfABattleLeftAndJoinedAgainAreOneBattle() = runTest {
        val battle = analyze("cut").single()
        assertEquals("Hera", battle.opponent.name)
        assertEquals(Side.OPPONENT, battle.winner)
        assertEquals("forfait", battle.endReason)
        assertTrue(battle.warnings.any { "wasn't watched" in it }, "${battle.warnings}")
        // "Jones" fainted while it wasn't watched: its place in the column tells it's Basculegion
        assertEquals(listOf("kingambit", "basculegion"), battle.opponent.leads)
        assertEquals(setOf("kingambit", "basculegion", "rillaboom", "salamence"), battle.opponent.revealed.map { it.speciesId }.toSet())
        assertEquals(setOf("kingambit", "basculegion"), battle.fainted())
        assertEquals(setOf("sneasler", "metagross", "whimsicott", "indeedee-f"), battle.player.picks.toSet())
    }

    @Test
    fun theOtherPlayerMayBeOnTheLeft() = runTest {
        val battle = analyze("swapped").single()
        assertEquals("Razorott" to "Noslen", battle.player.name to battle.opponent.name)
        assertEquals(Side.PLAYER, battle.winner)
        // "Primarina": the English name of Oratoria
        assertEquals(listOf("armarouge", "primarina"), battle.player.leads)
        assertTrue(battle.warnings.any { "only 2 of the 4" in it }, "${battle.warnings}")
        assertEquals(listOf("sneasler", "metagross"), battle.opponent.leads)
        assertEquals(setOf("sneasler", "metagross", "whimsicott", "regidrago"), battle.opponent.revealed.map { it.speciesId }.toSet())
        assertEquals(setOf("sneasler", "whimsicott", "regidrago"), battle.fainted())
    }

    @Test
    fun aBattleJoinedAtItsFirstTurnHasItsLeads() = runTest {
        // the players still choose their first actions
        val battle = analyze("swapped") { it.t > 150 }.single()
        assertEquals(setOf("armarouge", "primarina"), battle.player.leads.toSet())
        assertEquals(setOf("sneasler", "metagross"), battle.opponent.leads.toSet())
        assertTrue(battle.warnings.any { "wasn't watched" in it }, "${battle.warnings}")
    }

    @Test
    fun aBattleSeenForAMomentOnlyIsNoBattle() = runTest {
        // e.g. another stream shown by the streamer
        assertEquals(0, analyze("swapped") { it.t in 150.0..155.0 }.size)
    }

    @Test
    fun aBattleJoinedLaterHasNoLeads() = runTest {
        val battle = analyze("swapped") { it.t > 165 }.single()
        assertEquals("Razorott" to "Noslen", battle.player.name to battle.opponent.name)
        assertEquals(Side.PLAYER, battle.winner)
        assertEquals(emptyList(), battle.player.leads)
        assertEquals(emptyList(), battle.opponent.leads)
        assertTrue(battle.warnings.any { "wasn't watched" in it }, "${battle.warnings}")
        assertTrue(battle.player.picks.containsAll(listOf("armarouge", "primarina")), "${battle.player.picks}")
    }

    @Test
    fun aTeamPreviewLeftBeforeTheBattleIsNoBattle() = runTest {
        assertEquals(0, analyze("swapped") { it.t < 60 }.size)
    }
}

/** On the real icons of a side, as [SideIcons.column] cuts them */
class SideIconsTest {
    private fun read(name: String) = SideIcons.read(resourcePixels("/spectated/$name.png")).let { it.onField to it.fainted }

    @Test
    fun readsWhoIsOnTheFieldAndWhoFainted() {
        assertEquals(setOf(5) to setOf(0, 1, 2), read("column-1080p-left"))
        assertEquals(setOf(1) to setOf(0, 3, 4), read("column-1080p-right"))
        assertEquals(setOf(1, 5) to setOf(0, 3), read("column-720p-right"))
    }
}

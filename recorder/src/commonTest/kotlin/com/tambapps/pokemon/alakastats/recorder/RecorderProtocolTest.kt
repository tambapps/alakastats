package com.tambapps.pokemon.alakastats.recorder

import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

class RecorderProtocolTest {

    @Test
    fun givesTheRequestBack() {
        val names = RecorderNames(
            species = listOf(RecorderDex.Named("salamence", "Drattak")), items = emptyList(), abilities = emptyList(),
            moves = emptyList(), learnsets = mapOf("salamence" to setOf("protect")),
            speciesTypes = mapOf("salamence" to listOf("DRAGON", "FLYING")),
        )
        val line = RecorderProtocol.encode(RecorderRequest("/Vidéos/un \"combat\"\n.mp4", names, byteArrayOf(0, -1, 127)))
        assertFalse('\n' in line)
        val request = RecorderProtocol.decodeRequest(line)
        assertEquals("/Vidéos/un \"combat\"\n.mp4", request.videoPath)
        assertContentEquals(byteArrayOf(0, -1, 127), request.sprites)
        assertEquals("salamence", request.names.toDex().species("Drattak")?.id)
        assertEquals(setOf("protect"), request.names.learnsets["salamence"])
        assertEquals(setOf("salamence"), request.names.toDex().speciesOfTypes(listOf(setOf("FLYING"), setOf("DRAGON"))))
    }

    // the images included, and the other side of a battle watched
    @Test
    fun givesTheBattlesBack() {
        fun battle(image: Byte, otherSide: RecordedBattle?) = RecordedBattle(
            startSeconds = 1.5, endSeconds = 2.0, format = "Combat privé",
            player = PlayerSide("Noslen", emptyList(), emptyList(), emptyList()),
            opponent = OpponentSide(null, emptyList(), emptyList(), previewImages = listOf(byteArrayOf(image)), preview = listOf("zard", null)),
            winner = Side.PLAYER, winnerSource = null, events = emptyList(), warnings = emptyList(),
            spectated = true, otherSide = otherSide,
        )
        val line = RecorderProtocol.encode(RecorderMessage.Battles(listOf(battle(1, battle(2, null)))))
        val battle = assertIs<RecorderMessage.Battles>(RecorderProtocol.decodeMessage(line)).battles.single()
        assertEquals("Combat privé", battle.format)
        assertEquals(listOf("zard", null), battle.opponent.preview)
        assertContentEquals(byteArrayOf(1), battle.opponent.previewImages.single())
        assertContentEquals(byteArrayOf(2), battle.otherSide!!.opponent.previewImages.single())
    }

    @Test
    fun tellsAnUnknownDuration() {
        val message = RecorderProtocol.decodeMessage(RecorderProtocol.encode(RecorderMessage.Progress(0.0, Double.NaN)))
        assertTrue(assertIs<RecorderMessage.Progress>(message).durationSeconds.isNaN())
    }
}

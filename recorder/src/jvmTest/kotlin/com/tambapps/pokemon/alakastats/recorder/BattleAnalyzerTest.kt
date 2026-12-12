package com.tambapps.pokemon.alakastats.recorder

import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import java.util.zip.GZIPInputStream
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * On the text read in a video of 2 private double battles in French: the frame every 0.5 s read by Vision
 */
class BattleAnalyzerTest {

    private val frames: List<FrameText> = javaClass.getResourceAsStream("/two-private-battles.transcript.json.gz")!!
        .let { GZIPInputStream(it).readBytes().decodeToString() }
        .let { Json.decodeFromString(it) }

    /** the brought Pokémon of each battle have the white band, the battle 2 starting at 9:28 */
    private val video = object : BattleVideo {
        val brought = listOf(
            setOf("Pohmarmotte", "Félinferno", "Métalosse", "Farfaduvet"),
            setOf("Paragruel", "Farfaduvet", "Pohmarmotte", "Métalosse"),
        )
        override val durationSeconds = 1089.8
        override suspend fun transcribe(intervalSeconds: Double, onProgress: (Double) -> Unit) = frames
        override suspend fun whiteShare(t: Double, box: Box): Double {
            val frame = frames.minBy { kotlin.math.abs(it.t - t) }
            // the name of the row, right of the number in the band
            val name = frame.lines.filter { it.x > box.x + 0.02 && it.midX < 0.34 }
                .minBy { kotlin.math.abs(it.y - (box.y + 0.005)) }.text
            val battle = if (t < 560) 0 else 1
            return if (brought[battle].any { similarity(fold(it), fold(name)) > 0.8 }) 0.24 else 0.03
        }
        override suspend fun cropPng(t: Double, box: Box) = byteArrayOf(1)
    }

    @Test
    fun findsTheTwoBattlesAndTheirSheets() = runTest {
        val battles = BattleAnalyzer(championsDex()).analyze(frames, video)

        assertEquals(2, battles.size)
        val (first, second) = battles
        assertTrue(first.startSeconds < 5 && first.endSeconds in 545.0..555.0, "${first.startSeconds} ${first.endSeconds}")
        assertTrue(second.startSeconds in 560.0..575.0 && second.endSeconds > 1080, "${second.startSeconds} ${second.endSeconds}")

        for (battle in battles) {
            assertEquals(emptyList(), battle.warnings)
            assertEquals("Combat privé", battle.format)
            assertEquals("Noslen", battle.player.name)
            assertEquals("Dresseur", battle.opponent.name)
            assertEquals(Side.PLAYER, battle.winner)
            assertEquals(
                listOf("pawmot", "incineroar", "basculegion", "charizard", "metagross", "whimsicott"),
                battle.player.team.map { it.speciesId },
            )
            assertEquals(
                listOf("focus-sash", "sitrus-berry", "life-orb", "charizardite-y", "metagrossite", "fairy-feather"),
                battle.player.team.map { it.itemId },
            )
            assertEquals(6, battle.opponent.previewImages.size)
        }

        assertEquals(listOf("pawmot", "whimsicott"), first.player.leads)
        assertEquals(setOf("pawmot", "whimsicott", "incineroar", "metagross"), first.player.picks.toSet())
        assertEquals(listOf("salamence", "basculegion"), first.opponent.leads)
        assertEquals(listOf("salamence", "basculegion", "gholdengo", "sneasler"), first.opponent.revealed.map { it.speciesId })
        val salamence = first.opponent.revealed.first()
        assertEquals(listOf("intimidate"), salamence.abilityIds)
        assertTrue(salamence.megaEvolved)
        assertEquals(listOf("life-orb"), first.opponent.revealed[2].itemIds)
        assertEquals(listOf("white-herb"), first.opponent.revealed[3].itemIds)

        assertEquals(listOf("basculegion", "whimsicott"), second.player.leads)
        assertEquals(setOf("basculegion", "whimsicott", "pawmot", "metagross"), second.player.picks.toSet())
        assertEquals(listOf("sneasler", "gholdengo"), second.opponent.leads)
        assertEquals(setOf("sneasler", "gholdengo", "salamence", "basculegion"), second.opponent.revealed.map { it.speciesId }.toSet())
        assertTrue(second.opponent.revealed.all { it.fainted })
    }

    /** the French names of the Champions Pokédex of the app */
    private fun championsDex(): RecorderDex {
        val file = File("../composeApp/src/commonMain/composeResources/files/pokedex/champions.json")
        val json = Json.parseToJsonElement(file.readText()).jsonObject
        fun named(key: String, filter: (JsonObject) -> Boolean = { true }) = json.getValue(key).jsonArray
            .map { it.jsonObject }
            .filter(filter)
            .mapNotNull { o ->
                val name = o["nameFr"]?.jsonPrimitive?.content ?: return@mapNotNull null
                RecorderDex.Named(o.getValue("id").jsonPrimitive.content, name)
            }
        return RecorderDex(
            species = named("species") { it["isMega"]?.jsonPrimitive?.booleanOrNull != true },
            items = named("items"),
            abilities = named("abilities"),
            moves = named("moves"),
        )
    }
}

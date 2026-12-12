package com.tambapps.pokemon.alakastats.recorder

import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * On the text read in a stream of a ranked double battle in French, in 1080p at 60 fps: the streamer's webcam hides
 * the top left of the screen, i.e. the player's name and first Pokémon in the team preview. The clip ends in the team
 * preview of the next battle
 */
class RankedBattleAnalyzerTest {

    private val frames = transcript("/ranked-battle-stream.transcript.json.gz")

    /** what Vision reads in Japanese, on the "VS" screen */
    private val japaneseReads = mutableListOf<Double>()

    /** the selection isn't what's tested here: no white band */
    private val video = object : BattleVideo {
        override val durationSeconds = 356.0
        override suspend fun transcribe(intervalSeconds: Double, onProgress: (Double) -> Unit) = frames
        override suspend fun whiteShare(t: Double, box: Box) = 0.0
        override suspend fun cropPng(t: Double, box: Box) = byteArrayOf(1)
        // as Vision reads it on the frames of the "VS" screen: the dakuten is missed on one
        override suspend fun pixels(t: Double, box: Box) = teamPreviewSprite("stream", box)
        override suspend fun readJapanese(t: Double, box: Box): List<String> {
            japaneseReads.add(t)
            return listOf(if (japaneseReads.size == 2) "ショルノ" else "ジョルノ")
        }
    }

    @Test
    fun readsTheJapaneseNameOfTheOpponentOnTheVsScreen() = runTest {
        val battle = BattleAnalyzer(championsDex()).analyze(frames, video).single()
        // French leaves it out of the "VS" screen, and misreads it in the preview, e.g. "JaNs"
        assertEquals("ジョルノ", battle.opponent.name)
        assertEquals(listOf(44.5, 46.0, 47.0), japaneseReads)
    }

    @Test
    fun aNameInLatinLettersIsntReadInJapanese() = runTest {
        // as if the opponent were "Giorno", the preview only telling "Dresseur"
        val giorno = frames.map { frame ->
            val vsScreen = frame.lines.count { it.y > 0.8 && it.text.startsWith("Cote") } >= 2
            val preview = frame.t < 44.0
            frame.copy(
                lines = frame.lines.map { line ->
                    if (preview && line.y > 0.06 && line.y < 0.14 && line.midX > 0.75) line.copy(text = "Dresseur")
                    else line
                } + listOfNotNull(
                    if (vsScreen) TextLine("Giorno", x = 0.6, y = 0.917, w = 0.08, h = 0.02, confidence = 1.0) else null,
                ),
            )
        }
        val battle = BattleAnalyzer(championsDex()).analyze(giorno, video).single()
        assertEquals("Giorno", battle.opponent.name)
        assertTrue(japaneseReads.isEmpty())
    }

    @Test
    fun recognizesTheOpponentsTeamPreviewDespiteTheWebcam() = runTest {
        val battle = BattleAnalyzer(championsDex(), championsSpriteMatcher).analyze(frames, video).single()
        // the opponent's column isn't hidden, unlike the player's first row
        assertEquals(
            listOf("raichu", "pelipper", "dragonite", "sneasler", "rillaboom", "archaludon"),
            battle.opponent.preview,
        )
        assertEquals(6, battle.opponent.previewImages.size)
        // Dragonite, yellower in Pokémon Champions than the app's sprite, and not seen in battle, is only probable
        assertEquals(
            listOf("dragonite only probably in the opponent's team preview: check it"),
            battle.warnings.filter { "team preview" in it },
        )
    }

    @Test
    fun readsTheRanksAndRatingsOfARankedBattle() = runTest {
        // not a second battle for the preview the clip ends in
        val battle = BattleAnalyzer(championsDex()).analyze(frames, video).single()

        assertEquals("Combat classé", battle.format)
        // from the "VS" screen, the preview's being hidden by the webcam
        assertEquals("Hyden", battle.player.name)
        // before the battle, on the "VS" screen
        assertEquals(Standing(rank = "Master Ball", level = 2, rating = 1875.016), battle.player.standingBefore)
        assertEquals(Standing(rank = "Master Ball", level = 2, rating = 1791.112), battle.opponent.standingBefore)
        // the card after the battle shows the ones before first, then the new ones
        assertEquals(
            Standing(rank = "Master Ball", level = 1, rating = 1887.659, position = 860),
            battle.player.standingAfter,
        )
        assertEquals("forfait", battle.endReason)
        assertEquals(Side.PLAYER, battle.winner)

        assertEquals(listOf("whimsicott", "regidrago"), battle.player.leads)
        // the first one is hidden by the webcam
        assertEquals(
            listOf("whimsicott", "rillaboom", "regidrago", "charizard", "kingambit"),
            battle.player.team.map { it.speciesId },
        )
        assertTrue(battle.warnings.any { "only 5 of the 6" in it }, battle.warnings.toString())
        assertEquals(listOf("pelipper", "archaludon"), battle.opponent.leads)
        assertEquals(
            listOf("pelipper", "archaludon", "sneasler", "raichu"),
            battle.opponent.revealed.map { it.speciesId },
        )
        assertEquals(listOf("drizzle"), battle.opponent.revealed[0].abilityIds)
        assertEquals(listOf("leftovers"), battle.opponent.revealed[1].itemIds)
    }
}

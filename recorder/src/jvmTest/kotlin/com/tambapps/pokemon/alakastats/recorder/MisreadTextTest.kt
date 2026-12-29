package com.tambapps.pokemon.alakastats.recorder

import com.tambapps.pokemon.alakastats.recorder.BattleEvent.Kind
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

/** On texts as Vision read them on real streams, with its mistakes */
class MisreadTextTest {

    private val analyzer = BattleAnalyzer(championsDex())

    private fun line(text: String, x: Double, y: Double) = TextLine(text, x, y, w = 0.1, h = 0.03, confidence = 1.0)

    private fun events(vararg messages: String) =
        analyzer.events(messages.mapIndexed { i, text -> FrameText(i * 10.0, listOf(line(text, 0.13, 0.72))) }, "Noslen")

    @Test
    fun aMessageOnTheOpponentWithoutItsArticleIsStillOnTheOpponent() {
        val events = events("Gromago ennemi utilise Abri !", "Le Gromago ennemi utilise Abri !", "Angoliath ennemi est K.O. !")
        assertEquals(listOf(Side.OPPONENT, Side.OPPONENT, Side.OPPONENT), events.map { it.side })
        assertEquals(listOf("gholdengo", "gholdengo", "grimmsnarl"), events.map { it.speciesId })
    }

    @Test
    fun aMisreadTitleIsNotPartOfTheName() {
        val events = events(
            "Le Dresseur envoie Gorythmicde rang Champion!!",
            "Uroboro envoie Gensha le Maître du Classement !",
            "Usoboro envoie Gensha Je Maitre du Classement !",
        )
        assertEquals("rillaboom", events.first().speciesId)
        assertEquals(listOf("gensha", "gensha"), events.drop(1).map { it.nickname })
    }

    /** read again and again on the frames of a message, the last "!" isn't always there */
    @Test
    fun aMessageIsReadWithoutItsExclamationMark() {
        val events = events(
            "Skraw! envoie Ectoplasma et Oyacata le Maître du Classement",
            "Le Drattak ennemi est K.O",
            "Dracaufeu est K.O.",
            "Le Drattak ennemi est K.O. !",
        )
        assertEquals(
            listOf(Kind.SWITCH_IN to "gengar", Kind.SWITCH_IN to "dondozo", Kind.FAINT to "salamence", Kind.FAINT to "charizard", Kind.FAINT to "salamence"),
            events.map { it.kind to it.speciesId },
        )
        assertEquals(listOf(Side.OPPONENT, Side.PLAYER, Side.OPPONENT), events.drop(2).map { it.side })
    }

    @Test
    fun theLeadsAreThoseOfTheFirstMessageHoweverItIsRead() {
        fun leads(vararg texts: String): List<String> {
            val frames = texts.mapIndexed { i, text -> FrameText(i * 0.5, listOf(line(text, 0.13, 0.72))) } +
                FrameText(60.0, listOf(line("Noslen envoie Métalosse !", 0.13, 0.72)))
            return analyzer.sentOutFirst(analyzer.events(frames, "Noslen"), Side.PLAYER)
        }
        assertEquals(listOf("charizard", "regidrago"), leads("Dracaufeu et Regidrago ! Go !"))
        // the second one is misread on the first frame
        assertEquals(listOf("charizard", "regidrago"), leads("Dracaufeu et R ! Go !", "Dracaufeu et Regidrago! Go!"))
    }

    /** the player reads again what happened: a panel with the messages of each turn, "Tour 14" at its top */
    @Test
    fun theHistoryIsNotReadAsNewMessages() {
        val message = line("Métalosse est K.O. !", 0.13, 0.72)
        val history = line("Tour 14", 0.45, 0.05)
        assertEquals(emptyList(), analyzer.events(listOf(FrameText(0.0, listOf(history, message))), "Noslen"))
        // but the turn of a battle watched, on the right
        assertEquals(1, analyzer.events(listOf(FrameText(0.0, listOf(history.copy(x = 0.88), message))), "Noslen").size)
    }

    @Test
    fun aSpeciesHasTheFormOfTheTeamPreview() {
        val preview = listOf("archaludon", null, "basculegion-f")
        assertEquals("basculegion-f", analyzer.form("basculegion", preview))
        assertEquals("archaludon", analyzer.form("archaludon", preview))
        assertEquals("sneasler", analyzer.form("sneasler", preview))
        assertEquals("basculegion", analyzer.form("basculegion", preview + "basculegion"))
    }

    @Test
    fun aMisreadForfeitIsAForfeit() {
        assertEquals("forfait", analyzer.endReason(listOf(FrameText(0.0, listOf(line("Le combat se termine par un fortait.", 0.13, 0.72))))))
    }

    /** the team sheets a streamer shows: two columns of three Pokémon, not the column of a team preview */
    @Test
    fun aTeamSheetIsNotATeamPreview() = runTest {
        val sheet = listOf(
            line("Raichu", 0.02, 0.31), line("Raichunite Y", 0.12, 0.47), line("Farigiraf", 0.19, 0.31), line("Baie Sitrus", 0.24, 0.47),
            line("Étouraptor", 0.02, 0.52), line("Étouraptorite", 0.12, 0.68), line("Heatran", 0.19, 0.52), line("Orbe Vie", 0.24, 0.68),
            line("Gorythmic", 0.02, 0.73), line("Oratoria", 0.19, 0.73),
        )
        val frames = listOf(FrameText(0.0, sheet), FrameText(0.5, sheet), FrameText(1.0, listOf(line("Heatran est K.O. !", 0.13, 0.72))))
        val video = object : BattleVideo {
            override val durationSeconds = 1.0
            override suspend fun transcribe(intervalSeconds: Double, onProgress: (Double) -> Unit) = frames
            override suspend fun whiteShare(t: Double, box: Box) = 0.0
            override suspend fun cropPng(t: Double, box: Box): ByteArray? = null
        }
        assertEquals(emptyList(), analyzer.analyze(frames, video))
        // each on a row of the team preview
        val rows = listOf("Raichu", "Farigiraf", "Étouraptor", "Heatran").flatMapIndexed { i, name ->
            listOf(line(name, 0.076, 0.161 + i * 0.1165), line("Orbe Vie", 0.1, 0.208 + i * 0.1165))
        }
        assertEquals(1, analyzer.analyze(frames.map { if (it.t < 1) it.copy(lines = rows) else it }, video).size)
    }

    @Test
    fun aMoveOfThePlayerIsStillTheirs() {
        val event = events("Gromago utilise Abri !").single()
        assertEquals(Side.PLAYER to Kind.MOVE, event.side to event.kind)
    }
}

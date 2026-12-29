package com.tambapps.pokemon.alakastats.recorder

import kotlinx.coroutines.test.runTest
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * On the text read in a ranked double battle of a stream in French, in 1080p, whose opponent gave Japanese nicknames to
 * their Pokémon: French reads something else on each frame for them, e.g. "=31" or "t-91"
 */
class JapaneseNicknamesTest {

    private val frames = transcript("/japanese-nicknames/battle.transcript.json.gz")

    private class Read(val t: Double, val x: Double, val y: Double, val lines: List<String>)

    /** what Vision reads in Japanese on the parts of the video the analyzer looks at */
    private val japanese = javaClass.getResource("/japanese-nicknames/japanese.tsv")!!.readText().lines().filter { it.isNotEmpty() }.map {
        val (t, x, y, text) = it.split("\t")
        Read(t.toDouble(), x.toDouble(), y.toDouble(), text.split("|").filter(String::isNotEmpty))
    }

    private val video = object : BattleVideo {
        override val durationSeconds = 9053.0
        override suspend fun transcribe(intervalSeconds: Double, onProgress: (Double) -> Unit) = frames
        override suspend fun whiteShare(t: Double, box: Box) = 0.0
        override suspend fun cropPng(t: Double, box: Box): ByteArray? = null
        override suspend fun readJapanese(t: Double, box: Box): List<String> =
            japanese.firstOrNull { it.t == t && abs(it.x - box.x) < 0.002 && abs(it.y - box.y) < 0.002 }?.lines.orEmpty()

        override suspend fun pixels(t: Double, box: Box): Pixels? {
            // neither the icons of the types nor the player's sprites
            if (box.w < 0.09 || box.x < 0.5) return null
            if (box.y < 0.1) {
                // the icons of ミダーシュ, on the right until タージャン comes on the left
                return if (box.x > 0.7) resourcePixels("/japanese-nicknames/icon-right.png")
                else resourcePixels("/japanese-nicknames/icon-left.png")
            }
            return resourcePixels("/japanese-nicknames/preview-${((box.y - 0.139) / 0.1165).roundToInt()}.png")
        }
    }

    @Test
    fun japaneseNicknamesAreReadInJapaneseAndToldByTheIconsOfTheHpBars() = runTest {
        val battle = BattleAnalyzer(championsDex(), championsSpriteMatcher).analyze(frames, video).single()
        assertEquals("シンヤ", battle.opponent.name)
        assertEquals(
            listOf("raichu", "primarina", "rillaboom", "sneasler", "incineroar", "gholdengo"),
            battle.opponent.preview,
        )
        assertEquals<Map<String?, String?>>(
            // the second one mega evolves, the others are told by their icons
            mapOf("ミダーシュ" to "gholdengo", "ゼーシュ" to "raichu", "タージャン" to "rillaboom"),
            battle.events.filter { it.nickname != null }.associate { it.nickname to it.speciesId },
        )
        assertEquals(listOf("gholdengo", "raichu"), battle.opponent.leads)
        assertEquals(emptyList(), battle.opponent.unknownNicknames)
        assertEquals(
            listOf("gholdengo", "raichu", "rillaboom", "primarina"),
            battle.opponent.revealed.map { it.speciesId },
        )
        val (gholdengo, raichu, rillaboom) = battle.opponent.revealed
        assertEquals(listOf("life-orb"), gholdengo.itemIds)
        assertTrue(raichu.megaEvolved)
        assertEquals(listOf("grassy-surge"), rillaboom.abilityIds)
        assertEquals(listOf(true, true, true, false), battle.opponent.revealed.map { it.fainted })
        // "Le ミダーシュ ennemi utilise Ruee d'Or!", read without the accents
        assertEquals(
            listOf("protect", "make-it-rain"),
            battle.events.filter { it.kind == BattleEvent.Kind.MOVE && it.speciesId == "gholdengo" }.map { it.detail },
        )
    }

    @Test
    fun aJapaneseNameIsTheSameDespiteItsMisreadCharacters() {
        assertEquals(1.0, nameSimilarity("ミダーシュ", "三ダーシユ"))
        assertEquals(1.0, nameSimilarity("ゼーシュ", "セーシュ"))
        assertTrue(nameSimilarity("ミダーシュ", "ゼーシュ") < 0.8)
        // latin names are compared as they are
        assertEquals(similarity("mence sana", "mence sono"), nameSimilarity("mence sana", "mence sono"))
    }

    @Test
    fun aJapaneseNameHasTheSpellingReadTheMost() {
        val spelling = japaneseSpellings(listOf("Le 三ダーシュ ennemi", "Le ミダーシユ ennemi", "Le ミダーシュ ennemi", "二郎", "Le Rapace ennemi"))
        assertEquals("X envoie ミダーシュ et 二郎!", spelling("X envoie 三ダーシユ et 二郎!"))
        assertEquals("Le Rapace ennemi", spelling("Le Rapace ennemi"))
    }
}

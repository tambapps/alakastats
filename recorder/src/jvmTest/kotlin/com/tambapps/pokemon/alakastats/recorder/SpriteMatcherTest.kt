package com.tambapps.pokemon.alakastats.recorder

import java.io.File
import javax.imageio.ImageIO
import kotlin.math.roundToInt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** On the opponent's team preview of real videos, cut as BattleAnalyzer cuts it */
class SpriteMatcherTest {

    private val matcher = championsSpriteMatcher

    @Test
    fun recognizesTheOpponentsPokemonOfAStream() {
        // 1080p
        val matches = (0..5).map { matcher.match(cell("stream-$it")) }
        assertEquals(
            listOf("raichu", "pelipper", "dragonite", "sneasler", "rillaboom", "archaludon"),
            matches.map { it?.speciesId },
        )
        // Dragonite is yellower in Pokémon Champions than the app's sprite
        assertEquals(listOf(true, true, false, true, true, true), matches.map { it?.sure })
    }

    @Test
    fun recognizesTheOpponentsPokemonOfAPrivateBattle() {
        // 720p
        val matches = (0..5).map { matcher.match(cell("private-$it")) }
        assertEquals(
            listOf("salamence", "gholdengo", "tsareena", "sneasler", "basculegion", "sylveon"),
            matches.map { it?.speciesId },
        )
        // Salamence is darker and blurrier in the video than the app's sprite
        assertEquals(listOf(false, true, true, true, true, true), matches.map { it?.sure })
    }

    @Test
    fun theSureOnesAreFarFromTheThresholds() {
        val matches = (0..5).flatMap { listOf(cell("stream-$it"), cell("private-$it")) }.mapNotNull(matcher::match)
            .filter { it.sure }
        assertEquals(10, matches.size)
        assertTrue(matches.all { it.score < SpriteMatcher.MAX_SCORE - 0.15 }, "$matches")
        assertTrue(matches.all { it.margin > SpriteMatcher.SURE_MARGIN + 0.08 }, "$matches")
    }

    private fun cell(name: String) = teamPreviewSprite(name)
}

/** the sprites the iOS app ships, written by recorder_sprite_templates.py */
internal val championsSpriteMatcher by lazy {
    SpriteMatcher(
        SpriteMatcher.templates(File("../composeApp/src/videoRecorderMain/composeResources/files/recorder/sprites.bin").readBytes()),
    )
}

/**
 * A sprite of the opponent's team preview of a real video, as BattleAnalyzer cuts it: "stream-0" to "stream-5" for
 * the 1080p stream of a ranked battle, "private-0" to "private-5" for the 720p private battles
 */
internal fun teamPreviewSprite(name: String): Pixels = resourcePixels("/team-preview/$name.png")

internal fun resourcePixels(resource: String): Pixels {
    val image = ImageIO.read(SpriteMatcherTest::class.java.getResource(resource))
    val rgba = ByteArray(image.width * image.height * 4)
    for (y in 0 until image.height) for (x in 0 until image.width) {
        val argb = image.getRGB(x, y)
        val i = (y * image.width + x) * 4
        rgba[i] = (argb shr 16).toByte()
        rgba[i + 1] = (argb shr 8).toByte()
        rgba[i + 2] = argb.toByte()
        rgba[i + 3] = (argb ushr 24).toByte()
    }
    return Pixels(image.width, image.height, rgba)
}

/** the sprite a box of the opponent's column is, by its row: the icons of the types, smaller, aren't cut out */
internal fun teamPreviewSprite(video: String, box: Box): Pixels? {
    if (box.w < 0.09) return null
    val index = ((box.y - 0.139) / 0.1165).roundToInt()
    return if (index in 0..5) teamPreviewSprite("$video-$index") else null
}

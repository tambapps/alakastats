@file:OptIn(ExperimentalForeignApi::class)

package com.tambapps.pokemon.alakastats.recorder

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.toKString
import kotlinx.coroutines.test.runTest
import platform.posix.getenv
import kotlin.test.Test
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.minutes

/**
 * Reads a real video of a private double battle in French, the game showing "Noslen" as the player, given with
 * ./gradlew :recorder:macosArm64Test -PrecorderVideo=/path/to/video.mp4: skipped without it
 */
class AppleBattleVideoTest {

    @Test
    fun readsTheTextAndTheSelectionOfARealVideo() = runTest(timeout = 30.minutes) {
        val path = getenv("RECORDER_VIDEO")?.toKString() ?: return@runTest
        val video = AppleBattleVideo(path)
        try {
            val frames = video.transcribe()
            val expected = (video.durationSeconds / 0.5).toInt()
            assertTrue(frames.size in expected - 2..expected + 2, "${frames.size} frames for ${video.durationSeconds}s")
            assertTrue(frames.any { frame -> frame.lines.any { it.text == "Le Dresseur a perdu !" } })

            // the team preview: the white band left of the Pokémon brought
            val preview = frames.last { frame -> frame.lines.any { it.text.startsWith("Sélectionnez 4 Pokémon") } }
            val rows = preview.lines.filter { it.midX < 0.34 && it.x > 0.055 && it.y > 0.12 && it.y < 0.85 }
            val shares = listOf("Pohmarmotte", "Paragruel").associateWith { name ->
                val row = rows.first { it.text == name }
                video.whiteShare(preview.t, Box(0.035, row.y - 0.005, 0.045, 0.08))
            }
            assertTrue(shares.getValue("Pohmarmotte") > 0.12 && shares.getValue("Paragruel") < 0.12, "$shares")

            val png = assertNotNull(video.cropPng(preview.t, Box(0.808, 0.15, 0.16, 0.115)))
            assertTrue(png.take(4) == listOf(0x89.toByte(), 'P'.code.toByte(), 'N'.code.toByte(), 'G'.code.toByte()))
        } finally {
            video.close()
        }
    }
}

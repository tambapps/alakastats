package com.tambapps.pokemon.alakastats.recorder

import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * On the text read in the first 45 s of a video of a private battle, which starts on the last 2 s of its team preview.
 * Vision sometimes failing while it loads its models, a frame of it may be without any text
 */
class UnreadPreviewTest {

    private val frames = transcript("/private-battle-start.transcript.json.gz")

    private val video = object : BattleVideo {
        override val durationSeconds = 45.0
        override suspend fun transcribe(intervalSeconds: Double, onProgress: (Double) -> Unit) = frames
        override suspend fun whiteShare(t: Double, box: Box) = 0.0
        override suspend fun cropPng(t: Double, box: Box): ByteArray? = null
    }

    private suspend fun analyze(frames: List<FrameText>) = BattleAnalyzer(championsDex()).analyze(frames, video)

    @Test
    fun aFrameNotReadDoesNotCutTheTeamPreview() = runTest {
        val expected = analyze(frames).single()
        assertEquals(0.0, expected.startSeconds)
        assertEquals(listOf("pawmot", "whimsicott"), expected.player.leads)
        assertEquals(listOf("salamence", "basculegion"), expected.opponent.leads)

        // the battle was cut in two: an empty one from 0 to 0.5 s, and the real one
        assertEquals(listOf(expected), analyze(unread(0.5..0.5)))
        assertEquals(listOf(expected), analyze(unread(0.5..1.5)))
    }

    @Test
    fun aBattleLeftBeforeItsEndIsKeptWhenAnotherOneFollows() = runTest {
        // the video cut during the battle, right before the team preview of another one
        val next = frames.map { it.copy(t = it.t + 45) }
        assertEquals(listOf(0.0, 45.0), analyze(frames + next).map { it.startSeconds })
        // even cut before anything happened in it
        val start = frames.filter { it.t < 8 }
        assertEquals(listOf(0.0, 8.0), analyze(start + frames.map { it.copy(t = it.t + 8) }).map { it.startSeconds })
    }

    /** the frames, Vision having failed on those of the [seconds] */
    private fun unread(seconds: ClosedFloatingPointRange<Double>) =
        frames.map { if (it.t in seconds) it.copy(lines = emptyList()) else it }
}

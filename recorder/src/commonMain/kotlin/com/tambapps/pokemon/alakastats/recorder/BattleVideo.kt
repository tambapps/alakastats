package com.tambapps.pokemon.alakastats.recorder

import kotlinx.serialization.Serializable

/**
 * A line of text read on a frame
 *
 * The box is in fractions of the frame, origin at the top left
 */
@Serializable
data class TextLine(
    val text: String,
    val x: Double,
    val y: Double,
    val w: Double,
    val h: Double,
    val confidence: Double,
) {
    val midX get() = x + w / 2
}

/** The text read on a frame, [t] seconds into the video */
@Serializable
data class FrameText(val t: Double, val lines: List<TextLine>)

/** A part of a frame, in fractions of it, origin at the top left */
data class Box(val x: Double, val y: Double, val w: Double, val h: Double)

/** A video of battles, read by the platform */
interface BattleVideo {
    val durationSeconds: Double

    /** Reads the text of a frame every [intervalSeconds], telling how far it is in seconds into the video */
    suspend fun transcribe(intervalSeconds: Double = 0.5, onProgress: (Double) -> Unit = {}): List<FrameText>

    /** The share of the pixels of the box that are white, without color, on the frame at [t] seconds */
    suspend fun whiteShare(t: Double, box: Box): Double

    /** The box of the frame at [t] seconds, as a PNG */
    suspend fun cropPng(t: Double, box: Box): ByteArray?

    /**
     * The lines of text of the box of the frame at [t] seconds, read as Japanese: [transcribe] reads French, which
     * leaves out the Japanese names. Nothing where the platform can't read Japanese
     */
    suspend fun readJapanese(t: Double, box: Box): List<String> = emptyList()

    /** The box of the frame at [t] seconds, as pixels: null where the platform can't tell them */
    suspend fun pixels(t: Double, box: Box): Pixels? = null
}

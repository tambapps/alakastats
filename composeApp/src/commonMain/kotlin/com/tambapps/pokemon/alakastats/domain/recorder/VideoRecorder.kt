package com.tambapps.pokemon.alakastats.domain.recorder

import com.tambapps.pokemon.alakastats.domain.model.Pokedex
import io.github.vinceglb.filekit.PlatformFile

/**
 * Reads the battles of videos of Pokémon Champions, the game being in French. Only the iOS app has it (and so the iOS
 * app run on a Mac): the other platforms have none
 */
interface VideoRecorder {

    /**
     * @param onProgress how far the reading is, in seconds into the video. Finding the battles in what was read comes
     * after, once at the end
     */
    suspend fun read(
        video: PlatformFile,
        names: VideoRecorderNames,
        onProgress: (VideoReadProgress) -> Unit,
    ): List<VideoBattle>
}

data class VideoReadProgress(val seconds: Double, val durationSeconds: Double) {
    val fraction get() = if (durationSeconds > 0) (seconds / durationSeconds).coerceIn(0.0, 1.0) else 0.0
}

/**
 * The names the game shows, in French, to recognize what is read on a video: the id of each Pokémon, item, ability and
 * move of the Pokédex, and its name
 */
class VideoRecorderNames(
    val species: List<Pair<String, String>>,
    val items: List<Pair<String, String>>,
    val abilities: List<Pair<String, String>>,
    val moves: List<Pair<String, String>>,
)

/**
 * The names of the Pokédex. The Megas aren't needed, the game announcing them, nor the forms only taken in battle,
 * shown with the name of their Pokémon
 */
fun Pokedex.videoRecorderNames() = VideoRecorderNames(
    species = species.filter { !it.isMega && !it.isBattleOnly }.map { it.id to it.name.fr },
    items = items.map { it.id to it.name.fr },
    abilities = abilities.map { it.id to it.name.fr },
    moves = moves.map { it.id to it.name.fr },
)

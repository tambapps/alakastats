package com.tambapps.pokemon.alakastats.domain.recorder

import com.tambapps.pokemon.alakastats.domain.model.Pokedex
import io.github.vinceglb.filekit.PlatformFile

/**
 * Reads the battles of videos of Pokémon Champions, the game being in French. Only the iOS and Mac apps
 * have it: the other platforms have none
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
 * move of the Pokédex, and its name. And by id, what tells a Pokémon shown under a nickname: the moves each species can
 * learn, its abilities, and the species each Mega Stone mega evolves
 *
 * @property foreignSpecies the English names of the species: the game shows so the Pokémon of a player whose game is in
 * English
 * @property speciesTypes the types of each species: the team previews show them, which helps to recognize the shiny ones
 */
class VideoRecorderNames(
    val species: List<Pair<String, String>>,
    val items: List<Pair<String, String>>,
    val abilities: List<Pair<String, String>>,
    val moves: List<Pair<String, String>>,
    val learnsets: Map<String, Set<String>> = emptyMap(),
    val speciesAbilities: Map<String, Set<String>> = emptyMap(),
    val megaStones: Map<String, String> = emptyMap(),
    val foreignSpecies: List<Pair<String, String>> = emptyList(),
    val speciesTypes: Map<String, List<String>> = emptyMap(),
)

/**
 * The names of the Pokédex. The Megas aren't needed, the game announcing them, nor the forms only taken in battle,
 * shown with the name of their Pokémon
 */
fun Pokedex.videoRecorderNames(): VideoRecorderNames {
    val idByName = species.associate { it.pokemonName to it.id }
    return VideoRecorderNames(
        species = species.filter { !it.isMega && !it.isBattleOnly }.map { it.id to it.name.fr },
        items = items.map { it.id to it.name.fr },
        abilities = abilities.map { it.id to it.name.fr },
        moves = moves.map { it.id to it.name.fr },
        learnsets = species.associate { s -> s.id to s.moves.mapTo(mutableSetOf()) { it.id } },
        speciesAbilities = species.associate { s -> s.id to (s.abilities + listOfNotNull(s.hiddenAbility)).mapTo(mutableSetOf()) { it.id } },
        // charizard-mega-y: charizardite-y, of charizard
        megaStones = species.mapNotNull { s ->
            val stone = s.megaStone ?: return@mapNotNull null
            val base = s.megaOf?.let(idByName::get) ?: return@mapNotNull null
            stone.id to base
        }.toMap(),
        foreignSpecies = species.filter { !it.isMega && !it.isBattleOnly }.map { it.id to it.name.en },
        speciesTypes = species.filter { !it.isMega }.associate { s -> s.id to s.types.map { it.name } },
    )
}

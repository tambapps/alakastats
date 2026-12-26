package com.tambapps.pokemon.alakastats.infrastructure.repository.storage.entity

import com.tambapps.pokemon.PokeStats
import com.tambapps.pokemon.PokemonName
import com.tambapps.pokemon.alakastats.util.Identifiable
import kotlin.time.Instant
import kotlinx.serialization.Serializable
import kotlin.uuid.Uuid

@Serializable
data class TeamlyticsEntity(
    override val id: Uuid,
    val name: String,
    val pokePaste: String,
    val replays: List<ReplayAnalyticsEntity>,
    val sdNames: List<String>,
    val data: TeamlyticsDataEntity? = null,
    val notes: TeamlyticsNotesEntity? = null,
    val lastUpdatedAt: Instant?,
    val matchupNotes: List<MatchupNotesEntity>? = null,
    val format: String? = null,
    // kept on this device only, never synced to the cloud
    val localOnly: Boolean = false,
): Identifiable<Uuid>

@Serializable
data class TeamlyticsNotesEntity(
    val teamNotes: String,
    val pokemonNotes: Map<String, String>
)

@Serializable
data class TeamlyticsDataEntity(
    val pokemonData: Map<String, PokemonDataEntity>
)

@Serializable
data class PokemonDataEntity(
    val name: String,
    val moves: Map<String, PokemonMoveEntity>,
    // needed to not crash when parsing old documents
    val baseStatsPerForms: Map<String, List<Int>>? = null,
)

@Serializable
data class PokemonMoveEntity(
    val type: String,
    val damageClass: String,
    val power: Int,
    val accuracy: Int
)

@Serializable
data class TeamlyticsPreviewEntity(
    override val id: Uuid,
    val name: String,
    val sdNames: List<String>,
    val pokemons: List<String>,
    val nbReplays: Int,
    val winrate: Int,
    val lastUpdatedAt: Instant?,
    val localOnly: Boolean = false,
    // the item of each of the pokemons, in the same order. Null for a preview saved before it was stored, shown without
    // the items until its team is saved again
    val items: List<String?>? = null,
): Identifiable<Uuid>

@Serializable
data class MatchupNotesEntity(
    val id: Uuid,
    val name: String,
    val pokePaste: String?,
    val gamePlans: List<GamePlanEntity>
)

@Serializable
data class GamePlanEntity(
    val description: String,
    val composition: List<String>? = null,
    val exampleReplays: List<String>? = null
)

@Serializable
data class TerastallizationEntity(
    val pokemon: String,
    val type: String
)

@Serializable
data class MegaEvolutionEntity(
    val pokemon: String,
    val item: String
)

@Serializable
data class ReplayAnalyticsEntity(
    val players: List<PlayerEntity>,
    val uploadTime: Long,
    val format: String,
    val rating: Int?,
    val version: String,
    val winner: String?,
    val url: String?,
    val reference: String,
    val nextBattleRef: String?,
    // need default values for fields added after having saved some entities in previous version
    val notes: String? = null,
    val bestOf: BestOfEntity? = null,
    val turns: Int? = null,
    val pickCount: Int? = null,
    // a GameEndReason
    val endReason: String? = null,
)

@Serializable
data class BestOfEntity(
    val game: Int,
    val of: Int,
    val seriesRef: String,
)

@Serializable
data class OpenTeamSheetEntity(
    val pokemons: List<OtsPokemonEntity>,
)

@Serializable
data class OtsPokemonEntity(
    val name: String,
    val item: String,
    val ability: String,
    val moves: List<String>,
    val level: Int,
    val teraType: String?,
    // defaults to null, as replays stored before it was handled don't have it
    val nature: String? = null
)

@Serializable
data class TeamPreviewEntity(
    val pokemons: List<TeamPreviewPokemonEntity>,
)

@Serializable
data class TeamPreviewPokemonEntity(
    val name: String,
    val level: Int?
)

@Serializable
data class PlayerEntity(
    val name: String,
    val teamPreview: TeamPreviewEntity,
    val selection: List<String>,
    val beforeElo: Int?,
    val afterElo: Int?,
    val terastallization: TerastallizationEntity?,
    val megaEvolution: MegaEvolutionEntity? = null,
    val ots: OpenTeamSheetEntity?,
    val movesUsage: Map<String, Map<String, Int>>,
    val fainted: List<String> = emptyList(),
    val standingBefore: RankedStandingEntity? = null,
    val standingAfter: RankedStandingEntity? = null,
    val unseen: List<String> = emptyList(),
)

@Serializable
data class RankedStandingEntity(
    val rank: String? = null,
    val level: Int? = null,
    val rating: Double? = null,
    val position: Int? = null,
)
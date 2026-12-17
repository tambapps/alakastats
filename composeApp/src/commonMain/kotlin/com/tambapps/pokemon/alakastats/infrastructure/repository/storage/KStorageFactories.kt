package com.tambapps.pokemon.alakastats.infrastructure.repository.storage

import com.tambapps.pokemon.alakastats.infrastructure.preferences.AppPreferences
import com.tambapps.pokemon.alakastats.infrastructure.repository.storage.entity.PokemonUsageCacheEntity
import com.tambapps.pokemon.alakastats.infrastructure.repository.storage.entity.ShowdownPlayerCheckEntity
import com.tambapps.pokemon.alakastats.infrastructure.repository.storage.entity.ShowdownReplaySummaryEntity
import com.tambapps.pokemon.alakastats.infrastructure.repository.storage.entity.TeamSetEntity
import com.tambapps.pokemon.alakastats.infrastructure.repository.storage.entity.TrainerLadderCacheEntity
import com.tambapps.pokemon.alakastats.infrastructure.repository.storage.entity.UsageRankingCacheEntity
import com.tambapps.pokemon.alakastats.infrastructure.repository.storage.entity.TeamlyticsEntity
import com.tambapps.pokemon.alakastats.infrastructure.repository.storage.entity.TeamlyticsPreviewEntity
import com.tambapps.pokemon.alakastats.infrastructure.sync.SyncState
import io.github.xxfast.kstore.KStore
import kotlin.uuid.Uuid

expect fun createTeamlyticsKStorage(): KStorage<Uuid, TeamlyticsEntity>

expect fun createTeamlyticsPreviewKStorage(): KStorage<Uuid, TeamlyticsPreviewEntity>

expect fun createSyncStateKStore(): KStore<SyncState>

expect fun createAppPreferencesKStore(): KStore<AppPreferences>

/** The sets of the pokemon of the teams saved on this device */
expect fun createTeamSetsKStore(): KStore<List<TeamSetEntity>>

/** For a format, the days having saved Showdown replays, as days since the epoch */
expect fun createShowdownReplayDaysKStore(formatId: String): KStore<List<Long>>

/** The formats having saved Showdown replays, as their Showdown ids */
expect fun createShowdownReplayFormatsKStore(): KStore<List<String>>

/** The Showdown players looked up, to know the bots, by their Showdown id */
expect fun createShowdownPlayerChecksKStore(): KStore<Map<String, ShowdownPlayerCheckEntity>>

/** The Showdown replays of a format uploaded a day */
expect fun createShowdownReplayDayKStore(formatId: String, day: Long): KStore<List<ShowdownReplaySummaryEntity>>

/** @param formatId the id of a ladder's format, e.g. doubles */
expect fun createTrainerLadderKStore(formatId: String): KStore<TrainerLadderCacheEntity>

expect fun createUsageRankingKStore(): KStore<UsageRankingCacheEntity>

/** @param id the id of a Pokémon in MetaRoll's API */
expect fun createPokemonUsageKStore(id: String): KStore<PokemonUsageCacheEntity>

expect suspend fun downloadToFile(fileName: String, extension: String, bytes: ByteArray): Boolean
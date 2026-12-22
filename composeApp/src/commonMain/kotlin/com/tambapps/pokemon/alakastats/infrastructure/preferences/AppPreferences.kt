package com.tambapps.pokemon.alakastats.infrastructure.preferences

import io.github.xxfast.kstore.KStore
import kotlinx.serialization.Serializable

/**
 * How the user likes the app, on this device only: not synced
 */
@Serializable
data class AppPreferences(
    /** in the replays tab, the games of a same series (e.g. a best-of-3) are grouped */
    val groupReplaysBySeries: Boolean = false,
    /** the speed of the replays played in the app, the name of a ReplaySpeed. Null for the default one */
    val replaySpeed: String? = null,
    /** the columns shown in the speed tiers, names of SpeedTierColumn. Null for the default ones */
    val speedTiersColumns: List<String>? = null,
    /** in the speed tiers, the Megas are listed */
    val speedTiersIncludeMegas: Boolean = true,
    /** the matches searched on Showdown may be against a bot, as Showdown's /allowbots: not by default, as there */
    val playAllowBots: Boolean = false,
    /** the matches searched on Showdown are best of 3 */
    val playBestOf3: Boolean = false,
)

class AppPreferencesRepository(private val store: KStore<AppPreferences>) {

    suspend fun get() = store.get() ?: AppPreferences()

    suspend fun update(transform: (AppPreferences) -> AppPreferences) = store.update { transform(it ?: AppPreferences()) }
}

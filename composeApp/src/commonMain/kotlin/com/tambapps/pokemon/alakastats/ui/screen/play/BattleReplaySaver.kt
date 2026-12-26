package com.tambapps.pokemon.alakastats.ui.screen.play

import arrow.core.Either
import com.tambapps.pokemon.PokemonName
import com.tambapps.pokemon.alakastats.domain.error.DomainError
import com.tambapps.pokemon.alakastats.domain.model.BroughtTeam
import com.tambapps.pokemon.alakastats.domain.model.ReplayAnalytics
import com.tambapps.pokemon.alakastats.domain.model.TeamlyticsPreview
import com.tambapps.pokemon.alakastats.domain.model.UserName
import com.tambapps.pokemon.alakastats.domain.model.withUnseenOf
import com.tambapps.pokemon.alakastats.domain.usecase.AddReplaysToTeamUseCase
import com.tambapps.pokemon.alakastats.infrastructure.preferences.AppPreferencesRepository
import com.tambapps.pokemon.alakastats.infrastructure.service.ReplayAnalyticsService
import com.tambapps.pokemon.alakastats.infrastructure.showdown.BattleRequest
import com.tambapps.pokemon.alakastats.infrastructure.showdown.BestOfGame
import com.tambapps.pokemon.alakastats.infrastructure.showdown.ShowdownClient
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.time.Duration.Companion.seconds
import kotlin.uuid.Uuid

/** Where the saving of a game's replay is at: saved on Showdown, then added to the team played with */
sealed interface ReplaySave {
    data object Saving : ReplaySave
    /** Saved on Showdown, without a team to add it to: the app doesn't know the team played with */
    data class Saved(val url: String) : ReplaySave
    data class Adding(val url: String, val teamName: String) : ReplaySave
    /**
     * @param replayRef the replay's reference in the team, for its notes
     * @param wasAlreadyIn whether the team had it already, e.g. saved twice
     */
    data class Added(
        val url: String,
        val teamId: Uuid,
        val teamName: String,
        val replayRef: String,
        val wasAlreadyIn: Boolean,
    ) : ReplaySave
    data class AddFailed(val url: String, val teamId: Uuid, val teamName: String, val message: String) : ReplaySave
    /** Showdown didn't save it */
    data class SaveFailed(val message: String) : ReplaySave

    /** The replay's link, once saved on Showdown */
    val replayUrl: String?
        get() = when (this) {
            is Saved -> url
            is Adding -> url
            is Added -> url
            is AddFailed -> url
            Saving, is SaveFailed -> null
        }
}

/**
 * A game whose replay is saved
 * @param bestOf its place in its best-of set, null when it's not in one
 */
/**
 * @property hasWon whether the player won the game, null for a tie or when not known
 * @property brought the Pokémon the player brought, null when not known
 */
data class GameReplay(
    val roomId: String,
    val bestOf: BestOfGame?,
    val save: ReplaySave,
    val hasWon: Boolean? = null,
    val brought: BroughtTeam? = null,
)

/** The Pokémon the player brought, null when the game ended before team preview did */
internal fun BattleRequest.broughtTeam(): BroughtTeam? =
    brought?.let { pokemons -> BroughtTeam(UserName(side.name), pokemons.map { PokemonName(it.species) }) }

/**
 * Saves each game played as a Showdown replay, and adds it to the app's team it was played with, as a replay link pasted
 * in the team. It lives on its own, not with a battle's screen: the screen of a best-of set's game is replaced by the
 * next game's as soon as it starts
 */
class BattleReplaySaver(
    private val client: ShowdownClient,
    private val replayService: ReplayAnalyticsService,
    private val addReplaysToTeam: AddReplaysToTeamUseCase,
    private val preferences: AppPreferencesRepository,
) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val teamWrites = Mutex()

    private val _games = MutableStateFlow<Map<String, GameReplay>>(emptyMap())
    /** The games whose replay is saved, by room, since the app started */
    val games: StateFlow<Map<String, GameReplay>> = _games.asStateFlow()

    /**
     * Saves the game's replay on Showdown, then adds it to the team it was played with, if the app knows it. Once a
     * game: again only when it failed
     * @param hasWon whether the player won the game, for the end card of the set's next games
     * @param brought the Pokémon the player brought, for the replay to have those it doesn't show
     */
    fun save(roomId: String, bestOf: BestOfGame?, hasWon: Boolean?, brought: BroughtTeam?) {
        when (val save = _games.value[roomId]?.save) {
            null, is ReplaySave.SaveFailed -> Unit
            is ReplaySave.AddFailed -> {
                scope.launch { add(roomId, save.url, save.teamId, save.teamName) }
                return
            }
            else -> return
        }
        set(roomId, ReplaySave.Saving, bestOf, hasWon, brought)
        scope.launch {
            client.saveReplay(roomId, isPrivate = preferences.get().playPrivateReplays).fold(
                ifLeft = { set(roomId, ReplaySave.SaveFailed(it)) },
                ifRight = { url ->
                    val teamId = client.teamIdOf(roomId)
                    // the team may have been deleted since
                    val team = teamId?.let { id -> addReplaysToTeam.listTeams().find { it.id == id } }
                    if (team == null) set(roomId, ReplaySave.Saved(url))
                    else add(roomId, url, team.id, team.name)
                },
            )
        }
    }

    /** The teams to add a replay to, when the app doesn't know the team played with */
    suspend fun listTeams(): List<TeamlyticsPreview> = addReplaysToTeam.listTeams().sortedByDescending { it.lastUpdatedAt }

    /** Adds the game's replay, saved without a team, to the team the user picked */
    fun addTo(roomId: String, team: TeamlyticsPreview) {
        val url = _games.value[roomId]?.save?.replayUrl ?: return
        scope.launch { add(roomId, url, team.id, team.name) }
    }

    private suspend fun add(roomId: String, url: String, teamId: Uuid, teamName: String) {
        set(roomId, ReplaySave.Adding(url, teamName))
        val result = fetch(url).fold(
            ifLeft = { ReplaySave.AddFailed(url, teamId, teamName, "Couldn't download the replay: ${it.message}") },
            ifRight = { fetched ->
                val replay = _games.value[roomId]?.brought?.let(fetched::withUnseenOf) ?: fetched
                // one at a time: each reads the team then saves it with its replay, which another would overwrite
                teamWrites.withLock { addReplaysToTeam.add(teamId, listOf(replay)) }.fold(
                    ifLeft = { ReplaySave.AddFailed(url, teamId, teamName, "Couldn't add it to $teamName: ${it.message}") },
                    ifRight = { added -> ReplaySave.Added(url, teamId, teamName, replay.reference, wasAlreadyIn = added == 0) },
                )
            },
        )
        set(roomId, result)
    }

    /** The notes of a game's replay added to its team, null when it has none */
    suspend fun notesOf(added: ReplaySave.Added): Either<DomainError, String?> =
        addReplaysToTeam.notesOf(added.teamId, added.replayRef)

    /** Sets the notes of a game's replay added to its team */
    suspend fun setNotes(added: ReplaySave.Added, notes: String): Either<DomainError, Unit> =
        teamWrites.withLock { addReplaysToTeam.setNotes(added.teamId, added.replayRef, notes) }

    // the replay just saved may not be served yet: tried again a little later
    private suspend fun fetch(url: String): Either<DomainError, ReplayAnalytics> {
        var result = replayService.fetch(url)
        for (wait in FETCH_RETRY_DELAYS) {
            if (result.isRight()) break
            delay(wait)
            result = replayService.fetch(url)
        }
        return result
    }

    private fun set(
        roomId: String,
        save: ReplaySave,
        bestOf: BestOfGame? = null,
        hasWon: Boolean? = null,
        brought: BroughtTeam? = null,
    ) {
        _games.update { games ->
            val game = games[roomId]
            games + (roomId to GameReplay(roomId, bestOf ?: game?.bestOf, save, hasWon ?: game?.hasWon, brought ?: game?.brought))
        }
    }

    private companion object {
        val FETCH_RETRY_DELAYS = listOf(2.seconds, 5.seconds)
    }
}

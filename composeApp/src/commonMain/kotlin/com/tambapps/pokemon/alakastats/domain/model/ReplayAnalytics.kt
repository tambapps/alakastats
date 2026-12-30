package com.tambapps.pokemon.alakastats.domain.model

import com.tambapps.pokemon.AbilityName
import com.tambapps.pokemon.ItemName
import com.tambapps.pokemon.MoveName
import com.tambapps.pokemon.Nature
import com.tambapps.pokemon.PokeStats
import com.tambapps.pokemon.Pokemon
import com.tambapps.pokemon.PokemonName
import com.tambapps.pokemon.TeraType
import com.tambapps.pokemon.util.MegaUtils.megaEvolvesInto
import com.tambapps.pokemon.alakastats.ui.model.ReplayFilters
import com.tambapps.pokemon.alakastats.util.isSameBattle
import com.tambapps.pokemon.pokepaste.parser.PokePaste
import kotlin.jvm.JvmInline

// showdown names aren't case-sensitive, and the replays of a same player can have different cases
fun List<UserName>.containsName(name: UserName?) = name != null && any { it.matches(name) }

/**
 * Whether the team's player is the player 1. A manual replay's is, by construction: it keeps being the team's even when
 * its name was removed from the sdNames since. An unidentified replay's is said to be the player 2
 */
fun ReplayAnalytics.isYouPlayer1(sdNames: List<UserName>) = isManual || sdNames.containsName(player1.name)

/**
 * Whether no player of the replay is one of the team's sdNames: the app can't tell which one is the team's, so the
 * player 2 is taken for it, maybe wrongly. A manual replay is always identified
 */
fun ReplayAnalytics.isUnidentified(sdNames: List<UserName>) = !isManual && players.none { sdNames.containsName(it.name) }

fun Teamlytics.isUnidentified(replay: ReplayAnalytics) = replay.isUnidentified(sdNames)

val Teamlytics.unidentifiedReplays get() = replays.filter { it.isUnidentified(sdNames) }

/**
 * The names of the players of the unidentified replays, one of which may be a name of the team's missing from its
 * sdNames: the most frequent first, as a name in several of them is more likely the team's
 */
fun Teamlytics.unidentifiedPlayerNames(): List<UnidentifiedPlayerName> = unidentifiedReplays
    .flatMap { replay -> replay.players.map { it.name }.distinctBy { it.value.lowercase() } }
    .groupBy { it.value.lowercase() }
    .map { (_, names) -> UnidentifiedPlayerName(names.first(), names.size) }
    .sortedWith(compareByDescending<UnidentifiedPlayerName> { it.replayCount }.thenBy { it.name.value.lowercase() })

/** @param replayCount the number of unidentified replays the player is in */
data class UnidentifiedPlayerName(val name: UserName, val replayCount: Int)

fun Teamlytics.getOpponentPlayer(replay: ReplayAnalytics) =
    if (replay.isYouPlayer1(sdNames)) replay.player2
    else replay.player1

fun Teamlytics.getYouPlayer(replay: ReplayAnalytics) =
    if (replay.isYouPlayer1(sdNames)) replay.player1
    else replay.player2

fun Teamlytics.getPlayers(replay: ReplayAnalytics): Pair<Player, Player> =
    if (replay.isYouPlayer1(sdNames)) replay.player1 to replay.player2
    else replay.player2 to replay.player1

// a match between two of the team's sdNames: it tells nothing about the team, so it isn't counted in the stats
fun ReplayAnalytics.isInternalMatch(sdNames: List<UserName>) = !isManual && players.all { sdNames.containsName(it.name) }

fun Teamlytics.isInternalMatch(replay: ReplayAnalytics) = replay.isInternalMatch(sdNames)

fun ReplayAnalytics.getGameOutcome(sdNames: List<UserName>) = when {
    // the player 1 is the "you" player
    isManual || isInternalMatch(sdNames) -> when {
        hasWon(player1) -> GameOutcome.WIN
        hasWon(player2) -> GameOutcome.LOOSE
        else -> GameOutcome.UNKNOWN
    }
    sdNames.containsName(winner) -> GameOutcome.WIN
    sdNames.containsName(looser) -> GameOutcome.LOOSE
    else -> GameOutcome.UNKNOWN
}

fun Teamlytics.getGameOutcome(replay: ReplayAnalytics) = replay.getGameOutcome(sdNames)

class TeamlyticsContext(val team: Teamlytics) {
    val ReplayAnalytics.gameOutcome: GameOutcome
        get() = team.getGameOutcome(this)

    val ReplayAnalytics.youPlayer: Player
        get() = team.getYouPlayer(this)

    val ReplayAnalytics.opponentPlayer: Player
        get() = team.getOpponentPlayer(this)

    /** Whether the replay is one the stats are computed from */
    val ReplayAnalytics.countsInStats: Boolean
        get() = gameOutcome != GameOutcome.UNKNOWN && !isInternalMatch(team.sdNames)


    fun ReplayFilters.matches(replay: ReplayAnalytics): Boolean = !leavesOut(replay.showdownPlayers) && matches(
        opponentPlayer = replay.opponentPlayer,
        youPlayer = replay.youPlayer,
        gameOutcome = replay.gameOutcome
    )
}

inline fun <R> Teamlytics.withContext(block: TeamlyticsContext.() -> R): R {
    return TeamlyticsContext(this).block()
}

enum class GameOutcome {
    WIN, LOOSE, UNKNOWN
}

// manually entered replays have no showdown replay to refer to, so their reference is generated
const val MANUAL_REFERENCE_PREFIX = "manual_"

const val MANUAL_REPLAY_VERSION = "1.0"

/** The name of the opponent of a manual replay, when it isn't known */
val MANUAL_OPPONENT_NAME = UserName("opponent")

/** The name of the team's player in its manual replays */
val Teamlytics.manualYouName get() = sdNames.firstOrNull() ?: UserName("you")

/**
 * Whether the link is a showdown replay, that the app can fetch and show. Any other link (e.g. a YouTube video of a
 * manual replay) is only opened
 */
fun isShowdownReplayUrl(url: String) = url.contains("replay.pokemonshowdown.com")

private val LINK_REGEX = Regex("^https?://[^\\s/]+\\.[^\\s]+$")
fun isValidLink(url: String) = LINK_REGEX.matches(url)

/**
 * The place of a game in its series, e.g. the 2nd of a best-of-3
 *
 * @param seriesRef the same for all the games of the series
 */
data class BestOf(val game: Int, val of: Int, val seriesRef: String)

/**
 * How a game ended before a side had no Pokémon left. The loser is the one who forfeited, or whose timer ran out
 */
enum class GameEndReason {
    FORFEIT, TIMER
}

data class ReplayAnalytics(
    val players: List<Player>,
    val uploadTime: Long,
    val format: String,
    val rating: Int?,
    val version: String,
    val winner: UserName?,
    val url: String?,
    val reference: String,
    val nextBattleRef: String?,
    val notes: String?,
    /** null when not a game of a series, or for the replays loaded before it was known */
    val bestOf: BestOf? = null,
    // null for the manual replays, and the ones loaded before they were known
    val turns: Int? = null,
    /** how many Pokémon each player brings, e.g. 4 of 6 in VGC */
    val pickCount: Int? = null,
    /** null when the game ended normally */
    val endReason: GameEndReason? = null,
) {
    val looser get() = when {
        hasWon(player1) -> player2.name
        hasWon(player2) -> player1.name
        else -> null
    }

    val player1 get() = players[0]
    val player2 get() = players[1]

    val isManual get() = reference.startsWith(MANUAL_REFERENCE_PREFIX)

    /** the showdown replay to fetch it again from, null if the replay has no link or another one */
    val showdownUrl get() = url?.takeIf(::isShowdownReplayUrl)

    /**
     * The players having their name on Showdown: none for a manual replay, whose names are those of another game (e.g. a
     * video of Pokémon Champions) or made up
     */
    val showdownPlayers get() = if (isManual || showdownUrl == null) emptyList() else players

    fun hasWon(player: Player) = winner?.matches(player.name) == true

    // complete information of replay from another one. Useful when reloading replays
    fun completedWith(oldReplay: ReplayAnalytics) = copy(
        notes = notes ?: oldReplay.notes,
        players = players.mapIndexed { index, player ->
            val oldPlayer = oldReplay.players.getOrNull(index)
            player.copy(
                beforeElo = player.beforeElo ?: oldPlayer?.beforeElo,
                afterElo = player.afterElo ?: oldPlayer?.afterElo,
                // told by the user, or by the game played from the app: the replay doesn't have them
                unseen = oldPlayer?.unseen.orEmpty().filterNot(player::hasSelected),
            )
        }
    )
}

fun List<ReplayAnalytics>.withComputedElo() = map { replay ->
    if (replay.player1.beforeElo != null) return@map replay
    val next = findNextMatchWithElo(replay) ?: return@map replay

    return@map replay.copy(
        players = replay.players.mapIndexed { index, player ->
            val nextPlayer = next.players.getOrNull(index) ?: player
            player.copy(
                beforeElo = nextPlayer.beforeElo
            )
        }
    )
}

private fun List<ReplayAnalytics>.findNextMatchWithElo(replay: ReplayAnalytics): ReplayAnalytics? {
    val visitedReplays = mutableSetOf<ReplayAnalytics>()
    var r: ReplayAnalytics = replay

    while (r.nextBattleRef != null && !visitedReplays.contains(r)) {
        visitedReplays.add(r)
        val next = find { isSameBattle(r.nextBattleRef, it.reference) } ?: return null
        if (next.player1.beforeElo != null) {
            return next
        }
        r = next
    }
    return null
}

data class Terastallization(
    val pokemon: PokemonName,
    val type: TeraType
)

data class MegaEvolution(
    val pokemon: PokemonName,
    val item: ItemName
)

data class OpenTeamSheet(
    val pokemons: List<OtsPokemon>,
) {

    fun toPokepaste(): PokePaste {
        val pastePokemons = pokemons.map { p ->
            Pokemon(
                name = p.name,
                surname = null,
                gender = null,
                nature = p.nature,
                item = p.item.takeIf { it.value.isNotBlank() },
                shiny = false,
                happiness = 0,
                ability = p.ability.takeIf { it.value.isNotBlank() },
                teraType = p.teraType,
                level = 50,
                moves = p.moves,
                ivs = PokeStats.default(0),
                evs = PokeStats.default(0),
            )
        }
        return PokePaste(pastePokemons, isOts = true)
    }
}

data class OtsPokemon(
    val name: PokemonName,
    val item: ItemName,
    val ability: AbilityName,
    val moves: List<MoveName>,
    val level: Int,
    val teraType: TeraType?,
    val nature: Nature?
)

data class TeamPreview(
    val pokemons: List<TeamPreviewPokemon>,
)

data class TeamPreviewPokemon(
    val name: PokemonName,
    val level: Int?
)

@JvmInline
value class UserName(val value: String) {

    fun matches(other: UserName) = value.equals(other.value, ignoreCase = true)

    fun startsWith(str: String) = value.startsWith(str, ignoreCase = true)
}

/**
 * Where a player stands in Pokémon Champions' ranked battles, e.g. Rang Master Ball, Niveau 2, Cote : 1 875,016
 *
 * Its rating rounded is also the player's Elo, which the rest of the app knows
 *
 * @property rank e.g. "Master Ball"
 * @property rating with its decimals, e.g. 1875.016
 * @property position in the ranking, e.g. 860
 */
data class RankedStanding(val rank: String?, val level: Int?, val rating: Double?, val position: Int? = null)

data class Player(
    val name: UserName,
    val teamPreview: TeamPreview,
    val selection: List<PokemonName>,
    val beforeElo: Int?,
    val afterElo: Int?,
    val terastallization: Terastallization?,
    val megaEvolution: MegaEvolution?,
    val ots: OpenTeamSheet?,
    val movesUsage: Map<PokemonName, Map<MoveName, Int>>,
    // empty for the manual replays, and the ones loaded before it was known
    val fainted: List<PokemonName> = emptyList(),
    /** in Pokémon Champions' ranked battles, e.g. read from a video: null for Showdown's replays */
    val standingBefore: RankedStanding? = null,
    /** after the battle, with the position: only told to the player who recorded it */
    val standingAfter: RankedStanding? = null,
    /**
     * The Pokémon brought that never entered the battle, told by the user, or by the game when played from the app, as
     * the replay doesn't show them. Apart from the [selection], the Pokémon that were played, which the winrates and
     * the leads are computed from
     */
    val unseen: List<PokemonName> = emptyList(),
) {
    /** All the Pokémon known to have been brought, played or not */
    val brought get() = selection + unseen

    // sorted to always have the same order
    val lead get() = selection.take(2).sortedBy { it.baseNormalized.value }

    val teamPokemonNames get() = ots?.pokemons?.map { it.name } ?: teamPreview.pokemons.map { it.name }

    /**
     * The item of each Pokémon of the team preview, in its order, when known: from the OTS, or the Mega Stone of the
     * Pokémon that Mega Evolved
     */
    val teamPreviewItems: List<ItemName?>
        get() = teamPreview.pokemons.map { (name) ->
            ots?.pokemons?.find { it.name.baseMatches(name) }?.item
                ?: megaEvolution?.takeIf { it.pokemon.baseMatches(name) }?.item
        }

    fun hasSelected(pokemonName: PokemonName) = selection.any { pokemonName.baseMatches(it) }

    fun hasBrought(pokemonName: PokemonName) = brought.any { pokemonName.baseMatches(it) }

    fun hasTerastallized(pokemonName: PokemonName) = terastallization?.pokemon?.baseMatches(pokemonName) == true

    fun hasMegaEvolved(pokemonName: PokemonName) = megaEvolution?.pokemon?.baseMatches(pokemonName) == true

    /** Whether a Pokémon Mega Evolved into a Mega: with its Mega Stone (e.g. Charizardite Y for charizard-mega-y, not X) */
    fun hasMegaEvolvedInto(mega: PokemonName): Boolean {
        val megaEvolution = megaEvolution ?: return false
        return megaEvolution.pokemon.megaEvolvesInto(megaEvolution.item, mega)
    }

    /**
     * Whether the team has a Mega: from the OTS, a Pokémon holding its Mega Stone. Without OTS (CTS), the items aren't
     * known: the Pokémon that Mega Evolved into it, so that was played
     */
    fun hasMegaInTeam(mega: PokemonName): Boolean {
        val otsPokemons = ots?.pokemons ?: return hasMegaEvolvedInto(mega)
        return otsPokemons.any { it.name.megaEvolvesInto(it.item, mega) }
    }

    fun isLead(pokemonName: PokemonName) = lead.any { pokemonName.baseMatches(it) }
}
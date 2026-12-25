package com.tambapps.pokemon.alakastats.domain.recorder

import com.tambapps.pokemon.ItemName
import com.tambapps.pokemon.MoveName
import com.tambapps.pokemon.PokemonName
import com.tambapps.pokemon.alakastats.domain.model.MANUAL_OPPONENT_NAME
import com.tambapps.pokemon.alakastats.domain.model.MANUAL_REFERENCE_PREFIX
import com.tambapps.pokemon.alakastats.domain.model.MANUAL_REPLAY_VERSION
import com.tambapps.pokemon.alakastats.domain.model.GameEndReason
import com.tambapps.pokemon.alakastats.domain.model.MegaEvolution
import com.tambapps.pokemon.alakastats.domain.model.RankedStanding
import com.tambapps.pokemon.alakastats.domain.model.Player
import com.tambapps.pokemon.alakastats.domain.model.Pokedex
import com.tambapps.pokemon.alakastats.domain.model.ReplayAnalytics
import com.tambapps.pokemon.alakastats.domain.model.TeamPreview
import com.tambapps.pokemon.alakastats.domain.model.TeamPreviewPokemon
import com.tambapps.pokemon.alakastats.domain.model.Teamlytics
import com.tambapps.pokemon.alakastats.domain.model.TeamlyticsPreview
import com.tambapps.pokemon.alakastats.domain.model.UserName
import com.tambapps.pokemon.alakastats.domain.model.manualYouName
import com.tambapps.pokemon.alakastats.domain.recorder.VideoBattleEvent.Kind
import com.tambapps.pokemon.util.MegaUtils
import com.tambapps.pokemon.util.MegaUtils.toMega
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.uuid.Uuid

/** The Pokémon each player brings */
private const val PICKS = 4
private const val LEADS = 2
private const val TEAM_SIZE = 6

/** With fewer Pokémon in common with the player's team of a battle, a team of the app isn't the one played */
const val MIN_MATCHING_POKEMONS = 4

/**
 * The names of the app for the ids of the Pokédex, e.g. Incineroar for `incineroar`. An id missing from it is kept as
 * the name, being an English name normalized like the app's are
 */
class VideoBattleNames(
    private val species: Map<String, PokemonName> = emptyMap(),
    private val items: Map<String, ItemName> = emptyMap(),
    private val moves: Map<String, MoveName> = emptyMap(),
) {
    fun species(id: String) = species[id] ?: PokemonName(id)
    fun item(id: String) = items[id] ?: ItemName(id)
    fun move(id: String) = moves[id] ?: MoveName(id)
}

fun Pokedex.videoBattleNames() = VideoBattleNames(
    species = species.associate { it.id to it.pokemonName },
    items = items.associate { it.id to it.itemName },
    moves = moves.associate { it.id to it.moveName },
)

private class TeamMatch(val pokemons: Int, val score: Int)

/**
 * How much a team of the app looks like the player's team of the battle: 2 points by Pokémon both have, and 1 more
 * when it holds the same item in both
 */
private fun VideoBattle.match(team: TeamlyticsPreview, names: VideoBattleNames): TeamMatch {
    val matched = mutableSetOf<Int>()
    var score = 0
    for (member in playerTeam) {
        val species = names.species(member.speciesId)
        val index = team.pokemons.indices.firstOrNull { it !in matched && team.pokemons[it].baseMatches(species) }
            ?: continue
        matched.add(index)
        score += 2
        val item = member.itemId?.let(names::item)
        if (item != null && team.items.getOrNull(index)?.matches(item) == true) score++
    }
    return TeamMatch(matched.size, score)
}

/**
 * The team of the app the battle was played with: the one looking the most like the player's team of the battle, in
 * Pokémon and items, with at least [MIN_MATCHING_POKEMONS] Pokémon in common. Null when none does
 *
 * @param preferredTeamId the team chosen among those looking as much like it, e.g. the one the import was opened from
 */
fun VideoBattle.matchingTeam(
    teams: List<TeamlyticsPreview>,
    names: VideoBattleNames,
    preferredTeamId: Uuid? = null,
): TeamlyticsPreview? = bestMatch(teams, names, preferredTeamId)?.first

/**
 * The player of a battle the user is, and the team they played with
 *
 * @property battle the battle, with the user as the player
 * @property ambiguous whether the user may as well be the other player, both having a team that looks like one of the app
 */
class VideoBattleSideMatch(val battle: VideoBattle, val team: TeamlyticsPreview?, val ambiguous: Boolean = false)

/**
 * The player of the battle the user is: the one who recorded a battle played. In a battle watched, either player: the
 * one having a team of the app or, when both do, the one having a name of their team, else the one whose team looks the
 * most like it
 */
fun VideoBattle.matchingSide(
    teams: List<TeamlyticsPreview>,
    names: VideoBattleNames,
    preferredTeamId: Uuid? = null,
): VideoBattleSideMatch {
    val here = bestMatch(teams, names, preferredTeamId)
    val there = otherSide?.bestMatch(teams, names, preferredTeamId)
    if (otherSide == null || there == null) return VideoBattleSideMatch(this, here?.first)
    val otherPlayer = otherSide.withOtherSide(this)
    if (here == null) return VideoBattleSideMatch(otherPlayer, there.first)

    fun isPlayerOf(name: String?, team: TeamlyticsPreview) = name != null && team.sdNames.any { it.equals(name, ignoreCase = true) }
    val hereNamed = isPlayerOf(playerName, here.first)
    val thereNamed = isPlayerOf(otherSide.playerName, there.first)
    // a sprite not recognized may make the difference
    val ambiguous = hereNamed == thereNamed && abs(here.second.pokemons - there.second.pokemons) < 2
    val isHere = if (hereNamed != thereNamed) hereNamed else here.second.score >= there.second.score
    return if (isHere) VideoBattleSideMatch(this, here.first, ambiguous) else VideoBattleSideMatch(otherPlayer, there.first, ambiguous)
}

private fun VideoBattle.bestMatch(
    teams: List<TeamlyticsPreview>,
    names: VideoBattleNames,
    preferredTeamId: Uuid?,
): Pair<TeamlyticsPreview, TeamMatch>? = teams
    .map { it to match(it, names) }
    .filter { (_, match) -> match.pokemons >= MIN_MATCHING_POKEMONS }
    .maxWithOrNull(
        compareBy<Pair<TeamlyticsPreview, TeamMatch>> { it.second.score }
            .thenBy { it.first.id == preferredTeamId }
            .thenBy { it.first.lastUpdatedAt }
    )

/** The reference of the replay of a battle of a video: the same each time the video is read, for it not to be added twice */
fun VideoBattle.replayReference(videoKey: String) =
    "${MANUAL_REFERENCE_PREFIX}video_${videoKey}_${startSeconds.roundToInt()}"

/** e.g. 7:48, 1:02:05 */
fun formatVideoTime(seconds: Double): String {
    val total = seconds.roundToInt().coerceAtLeast(0)
    val (hours, minutes, secs) = Triple(total / 3600, total / 60 % 60, total % 60)
    val minutesAndSeconds = "${if (hours > 0) minutes.toString().padStart(2, '0') else minutes}:${secs.toString().padStart(2, '0')}"
    return if (hours > 0) "$hours:$minutesAndSeconds" else minutesAndSeconds
}

/** The manual replay of a battle, and what may be wrong in it */
class VideoBattleReplay(val replay: ReplayAnalytics, val warnings: List<String>)

/**
 * The manual replay of the battle, for the team it was played with: what the manual replay form would make, with the
 * moves used and the Pokémon that fainted on top of it. The opponent's Pokémon are the ones seen in battle, the game
 * not naming the others
 */
fun VideoBattle.toReplay(
    team: Teamlytics,
    names: VideoBattleNames,
    reference: String,
    uploadTime: Long,
): VideoBattleReplay {
    val warnings = warnings.toMutableList()
    val youName = team.manualYouName
    val opponentUserName = opponentName?.trim()
        ?.takeIf { it.isNotEmpty() && !it.equals(ANONYMOUS_TRAINER, ignoreCase = true) }
        ?.let(::UserName)
        ?.takeUnless { it.matches(youName) }
        ?: MANUAL_OPPONENT_NAME

    // the team's Pokémon by their base form, as the manual replays have them
    val pastePokemons = team.pokePaste.pokemons
    val youNames = pastePokemons.map { it.name.baseNormalized }
    fun youIndex(id: String): Int? {
        val species = names.species(id)
        return youNames.indexOfFirst { it.baseMatches(species) }.takeIf { it >= 0 }
    }
    val youSelectionIndexes = playerPicks.mapNotNull { id ->
        youIndex(id) ?: null.also { warnings.add("${names.species(id).pretty} was brought, but isn't in the team ${team.name}") }
    }.distinct().take(PICKS)
    val youSelection = youSelectionIndexes.map(youNames::get)
    val youMega = events.firstOrNull { it.kind == Kind.MEGA && it.side == VideoBattleSide.PLAYER }
        ?.speciesId?.let(::youIndex)
        ?.takeIf { it in youSelectionIndexes }
        ?.let { index ->
            val name = youNames[index]
            val stone = pastePokemons[index].item?.takeIf { name.toMega(it) != null }
            if (stone == null) warnings.add("${name.pretty} mega evolved, but doesn't hold its Mega Stone in the team")
            stone?.let { MegaEvolution(name, it) }
        }

    // the opponent's base forms, as the manual replays have them: a Mega is told by its stone
    val revealedNames = opponentRevealed.map { names.species(it.speciesId).normalized }.distinct()
    // in the team preview's order, the form told in battle replacing the sprite's, e.g. a gender's
    val recognizedNames = opponentPreview.filterNotNull()
        .map { id -> names.species(id).normalized.let { name -> revealedNames.firstOrNull { it.baseMatches(name) } ?: name } }
    val opponentNames = (recognizedNames + revealedNames).distinct().let { all ->
        if (all.size <= TEAM_SIZE) all
        else {
            // a sprite misrecognized: those seen in battle are surer
            warnings.add("More than $TEAM_SIZE Pokémon of the opponent found: check its team in the Opponent page")
            (revealedNames + recognizedNames.filter { it !in revealedNames }).take(TEAM_SIZE)
        }
    }
    fun opponentName(id: String): PokemonName? {
        val species = names.species(id)
        return opponentNames.firstOrNull { it.baseMatches(species) }
    }
    // the leads first, the manual replays telling them so
    // those seen in battle only: the others of the team preview weren't brought
    val brought = revealedNames.mapNotNull { name -> opponentNames.firstOrNull { it.baseMatches(name) } }
    val opponentSelection = (opponentLeads.mapNotNull(::opponentName) + brought).distinct().take(PICKS)
    if (opponentSelection.size < LEADS) {
        warnings.add("The opponent's leads must be told in the Opponent page")
    }
    val opponentMega = opponentRevealed.firstOrNull { it.megaEvolved }?.let { revealed ->
        val name = names.species(revealed.speciesId).normalized
        val stone = revealed.itemIds.map(names::item).firstOrNull { name.toMega(it) != null }
            ?: MegaUtils.getMegaStones(name).singleOrNull()
        if (stone == null) warnings.add("Which Mega Stone ${name.pretty} held isn't known: tell it in the Opponent page")
        stone?.let { MegaEvolution(name, it) }
    }

    fun nameOf(event: VideoBattleEvent): PokemonName? {
        val id = event.speciesId ?: return null
        return when (event.side) {
            VideoBattleSide.PLAYER -> youIndex(id)?.let(youNames::get)
            VideoBattleSide.OPPONENT -> opponentName(id)
            null -> null
        }
    }
    fun movesUsage(side: VideoBattleSide): Map<PokemonName, Map<MoveName, Int>> = events
        .filter { it.kind == Kind.MOVE && it.side == side }
        .mapNotNull { event -> event.detail?.let { move -> nameOf(event)?.let { it to names.move(move) } } }
        .groupBy({ it.first }, { it.second })
        .mapValues { (_, moves) -> moves.groupingBy { it }.eachCount() }
    fun fainted(side: VideoBattleSide) = events
        .filter { it.kind == Kind.FAINT && it.side == side }
        .mapNotNull(::nameOf)
        .distinct()

    val you = player(
        name = youName,
        teamPreview = pastePokemons.mapIndexed { index, pokemon -> TeamPreviewPokemon(youNames[index], pokemon.level) },
        selection = youSelection,
        megaEvolution = youMega,
        movesUsage = movesUsage(VideoBattleSide.PLAYER),
        fainted = fainted(VideoBattleSide.PLAYER),
        standingBefore = playerStandingBefore?.toRankedStanding(),
        standingAfter = playerStandingAfter?.toRankedStanding(),
    )
    val opponent = player(
        name = opponentUserName,
        teamPreview = opponentNames.map { TeamPreviewPokemon(it, team.format.pokemonLevel) },
        selection = opponentSelection,
        megaEvolution = opponentMega,
        movesUsage = movesUsage(VideoBattleSide.OPPONENT),
        fainted = fainted(VideoBattleSide.OPPONENT),
        standingBefore = opponentStandingBefore?.toRankedStanding(),
        standingAfter = null,
    )
    val replay = ReplayAnalytics(
        // the team's player first, as in the manual replays
        players = listOf(you, opponent),
        uploadTime = uploadTime,
        format = team.format.id,
        rating = null,
        version = MANUAL_REPLAY_VERSION,
        winner = when (winner) {
            VideoBattleSide.PLAYER -> youName
            VideoBattleSide.OPPONENT -> opponentUserName
            null -> null
        },
        url = null,
        reference = reference,
        nextBattleRef = null,
        notes = buildString {
            append("Read from a video, ${formatVideoTime(startSeconds)} – ${formatVideoTime(endSeconds)}")
            format?.let { append(" ($it)") }
            // an end the replays have no reason for, the timer's message not being known yet
            endReason?.takeIf { gameEndReason == null }?.let { append("\nEnded by $it") }
        },
        endReason = gameEndReason,
    )
    return VideoBattleReplay(replay, warnings.distinct())
}

/** The name the game shows instead of the opponent's, sometimes */
private const val ANONYMOUS_TRAINER = "Dresseur"

private fun VideoStanding.toRankedStanding() = RankedStanding(rank, level, rating, position)

/** "Le combat se termine par un forfait." */
private val VideoBattle.gameEndReason get() = if (endReason == "forfait") GameEndReason.FORFEIT else null

private fun player(
    name: UserName,
    teamPreview: List<TeamPreviewPokemon>,
    selection: List<PokemonName>,
    megaEvolution: MegaEvolution?,
    movesUsage: Map<PokemonName, Map<MoveName, Int>>,
    fainted: List<PokemonName>,
    standingBefore: RankedStanding?,
    standingAfter: RankedStanding?,
) = Player(
    name = name,
    teamPreview = TeamPreview(teamPreview),
    selection = selection,
    // the Elo of the app's replays is an integer: e.g. 1875 for a rating of 1 875,016
    beforeElo = standingBefore?.rating?.roundToInt(),
    afterElo = standingAfter?.rating?.roundToInt(),
    standingBefore = standingBefore,
    standingAfter = standingAfter,
    terastallization = null,
    megaEvolution = megaEvolution,
    ots = null,
    movesUsage = movesUsage,
    fainted = fainted,
)

/** What a manual replay misses, as its form asks it: null when it can be saved */
fun ReplayAnalytics.missingInManualReplay(): String? = when {
    winner == null -> "Tell whether you won or lost"
    player1.selection.size < PICKS -> "Select the $PICKS Pokémon you brought"
    player2.teamPreview.pokemons.isEmpty() -> "Add the opponent's Pokémon"
    player2.selection.size < LEADS -> "Select the $LEADS Pokémon the opponent led with"
    else -> null
}

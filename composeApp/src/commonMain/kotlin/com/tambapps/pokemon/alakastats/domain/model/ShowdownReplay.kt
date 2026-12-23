package com.tambapps.pokemon.alakastats.domain.model

import com.tambapps.pokemon.ItemName
import com.tambapps.pokemon.PokemonName
import com.tambapps.pokemon.alakastats.ui.model.PokemonFilter
import com.tambapps.pokemon.util.MegaUtils.megaEvolvesInto

/**
 * What the app keeps of a public Showdown replay: enough to show and filter it, the whole log being fetched again from
 * Showdown to watch it
 *
 * @param id the replay's id on Showdown, e.g. gen9championsvgc2026regmc-2711595110
 * @param formatId the format's id on Showdown, e.g. gen9championsvgc2026regmc
 * @param uploadTime in seconds since the epoch
 * @param rating the battle's rating on the ladder, null when not rated
 */
data class ShowdownReplaySummary(
    val id: String,
    val formatId: String,
    val uploadTime: Long,
    val rating: Int?,
    val winner: UserName?,
    val players: List<ShowdownReplayPlayer>,
    val bestOf: BestOf?,
) {
    val url get() = "$SHOWDOWN_REPLAYS_URL/$id"
}

const val SHOWDOWN_REPLAYS_URL = "https://replay.pokemonshowdown.com"

/**
 * The replays with, for the games of a series played before its last one, the series' rating: Showdown rates a series
 * once, on its last game, the others having none. Without it, they'd be left out by a minimum Elo and sorted last
 */
fun List<ShowdownReplaySummary>.withSeriesRatings(): List<ShowdownReplaySummary> {
    val seriesRatings = mapNotNull { replay ->
        val rating = replay.rating ?: return@mapNotNull null
        replay.bestOf?.let { it.seriesRef to rating }
    }.toMap()
    return map { replay ->
        if (replay.rating != null) replay
        else replay.bestOf?.let { seriesRatings[it.seriesRef] }?.let { replay.copy(rating = it) } ?: replay
    }
}

/**
 * The saved replays of a format
 *
 * @param bytes the room they take, as saved
 */
data class ShowdownReplayStorage(val count: Int, val bytes: Long)

/**
 * @param team the 6 Pokémon of the team preview
 * @param items the item of each Pokémon of the team, in its order, when known: from the open team sheet, or the Mega
 * Stone of the Pokémon that Mega Evolved
 * @param brought the Pokémon that went on the field, in the order they did: the first 2 are the lead
 */
data class ShowdownReplayPlayer(
    val name: UserName,
    val team: List<PokemonName>,
    val items: List<ItemName?>,
    val brought: List<PokemonName>,
    val beforeElo: Int?,
    val afterElo: Int?,
) {
    val lead get() = brought.take(2)

    /** The item of each brought Pokémon, in the order of [brought], when known */
    val broughtItems: List<ItemName?>
        get() = brought.map { pokemon -> items.getOrNull(team.indexOfFirst { it.baseMatches(pokemon) }) }

    /**
     * Whether the team has this Pokémon: a Mega from the Mega Stone held, the team preview possibly hiding the form (e.g.
     * Gourgeist for any size). Other forms are different Pokémon (Rotom-Wash isn't Rotom-Heat)
     */
    fun hasInTeam(pokemon: PokemonName): Boolean =
        if (pokemon.isMega) team.indices.any { team[it].megaEvolvesInto(items.getOrNull(it), pokemon) }
        else team.any { it.teamPreviewMatches(pokemon) }

    /** Whether this Pokémon went on the field, among the first 2 [asLead]: a Mega from the Mega Stone of the one brought */
    fun hasBrought(pokemon: PokemonName, asLead: Boolean): Boolean {
        val pokemons = if (asLead) lead else brought
        if (!pokemon.isMega) return pokemons.any { it.cosmeticMatches(pokemon) }
        val items = broughtItems
        return pokemons.indices.any { pokemons[it].megaEvolvesInto(items.getOrNull(it), pokemon) }
    }
}

/** A player's id on Showdown, the same for all the ways to write its name: e.g. mikenike93 for Mike-N-Ike93 */
fun toShowdownUserId(userName: String): String = userName.lowercase().filter { it in 'a'..'z' || it in '0'..'9' }

/**
 * Which players are bots
 *
 * @param bots the Showdown ids of those that are
 * @param done how many players were looked up so far
 * @param failed the ids of those Showdown couldn't tell about: they may be bots
 */
data class ShowdownBotCheck(
    val bots: Set<String> = emptySet(),
    val done: Int = 0,
    val total: Int = 0,
    val failed: Set<String> = emptySet(),
)

/**
 * The filters of the saved Showdown replays. The criteria about a player must all be met by the same one, e.g. "Whimsicott
 * in the team" and "the username contains alaka" keeps the replays where alaka played Whimsicott
 *
 * @param teamPokemons Pokémon all in a player's team
 * @param broughtPokemons Pokémon all brought by a player, those as lead among the first 2 that went on the field
 * @param userName a part of a player's name, whatever its case
 * @param minRating the battle's minimum rating: the replays without one are left out
 * @param gameOutcome whether the player meeting the criteria must have won (WIN) or lost (LOOSE), e.g. to see what won
 * or how a team lost: the replays without a winner are left out. UNKNOWN isn't a choice: it is taken as no outcome
 * @param noBots whether the replays with a bot are left out, whichever player it is
 */
data class ShowdownReplayFilters(
    val teamPokemons: List<PokemonName> = emptyList(),
    val broughtPokemons: List<PokemonFilter> = emptyList(),
    val userName: String? = null,
    val minRating: Int? = null,
    val gameOutcome: GameOutcome? = null,
    val noBots: Boolean = false,
) {
    private val outcome get() = gameOutcome?.takeIf { it != GameOutcome.UNKNOWN }

    private val hasPlayerCriteria get() =
        teamPokemons.isNotEmpty() || broughtPokemons.isNotEmpty() || !userName.isNullOrBlank() || outcome != null

    val isEmpty get() = !hasPlayerCriteria && minRating == null && !noBots

    /** @param bots the Showdown ids of the players known to be bots */
    fun matches(replay: ShowdownReplaySummary, bots: Set<String> = emptySet()): Boolean {
        if (minRating != null && (replay.rating ?: return false) < minRating) return false
        if (noBots && replay.players.any { toShowdownUserId(it.name.value) in bots }) return false
        if (!hasPlayerCriteria) return true
        val outcome = outcome
        val players = if (outcome == null) replay.players else {
            val winner = replay.winner ?: return false
            replay.players.filter { player -> winner.matches(player.name) == (outcome == GameOutcome.WIN) }
        }
        return players.any(::matches)
    }

    private fun matches(player: ShowdownReplayPlayer) =
        teamPokemons.all { pokemon -> player.hasInTeam(pokemon) }
            && broughtPokemons.all { filter -> player.hasBrought(filter.name, asLead = filter.asLead) }
            && (userName.isNullOrBlank() || player.name.value.contains(userName.trim(), ignoreCase = true))
}

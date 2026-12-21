package com.tambapps.pokemon.alakastats.ui.navigation

import androidx.navigation3.runtime.NavKey
import com.tambapps.pokemon.PokemonName
import com.tambapps.pokemon.alakastats.domain.model.usageIdOf
import com.tambapps.pokemon.alakastats.ui.screen.teamlytics.TeamlyticsTab
import io.ktor.http.decodeURLPart
import io.ktor.http.encodeURLParameter
import io.ktor.http.encodeURLPathPart
import io.ktor.http.parseQueryString
import kotlin.uuid.Uuid

private const val POKEDEX_PATH = "pokedex"
private const val POKEDEX_POKEMON_PATH = "pokemon"
private const val POKEDEX_MOVES_PATH = "moves"
private const val POKEDEX_ABILITIES_PATH = "abilities"
private const val USAGE_PATH = "usage"
private const val TEAMS_PATH = "teams"
private const val TEAM_POKEMON_PATH = "pokemon"
private const val NEW_TEAM_PATH = "new"
private const val EDIT_TEAM_PATH = "edit"
private const val SPEED_INTERACTIONS_PATH = "speed-interactions"
private const val REPLAY_REF_PARAM = "replayRef"
private const val PLAY_PATH = "play"

/**
 * The screens to open for each fixed path, the last one being shown. The screens below are there for the back button of
 * the screens to work
 */
private val BACK_STACK_BY_PATH: Map<String, List<AppRoute>> = mapOf(
    "" to listOf(AppRoute.Home),
    POKEDEX_PATH to listOf(AppRoute.Home, AppRoute.Pokedex),
    "$POKEDEX_PATH/$POKEDEX_POKEMON_PATH" to listOf(AppRoute.Home, AppRoute.Pokedex, AppRoute.PokedexPokemon()),
    "$POKEDEX_PATH/$POKEDEX_ABILITIES_PATH" to listOf(AppRoute.Home, AppRoute.Pokedex, AppRoute.PokedexAbilities),
    "$POKEDEX_PATH/$POKEDEX_MOVES_PATH" to listOf(AppRoute.Home, AppRoute.Pokedex, AppRoute.PokedexMoves),
    "$POKEDEX_PATH/speed-tiers" to listOf(AppRoute.Home, AppRoute.Pokedex, AppRoute.SpeedTiers),
    "replays" to listOf(AppRoute.Home, AppRoute.ShowdownReplays),
    // a battle has no URL: the login and the connection don't outlive the page
    PLAY_PATH to listOf(AppRoute.Home, AppRoute.Play()),
    "ladder" to listOf(AppRoute.Home, AppRoute.Ladder),
    USAGE_PATH to listOf(AppRoute.Home, AppRoute.ChampionsUsage),
    // where the home screen's Create button leads. Not a team id: they're UUIDs
    "$TEAMS_PATH/$NEW_TEAM_PATH" to listOf(AppRoute.Home, AppRoute.EditTeam()),
    "about" to listOf(AppRoute.Home, AppRoute.About),
    "cloud-sync" to listOf(AppRoute.Home, AppRoute.CloudSync),
    "damage-calc" to listOf(AppRoute.Home, AppRoute.DamageCalc),
    "quizzes" to listOf(AppRoute.Home, AppRoute.Quizzes),
    "quizzes/natures" to listOf(AppRoute.Home, AppRoute.Quizzes, AppRoute.NatureQuizSetup),
    "quizzes/speed-stat" to listOf(AppRoute.Home, AppRoute.Quizzes, AppRoute.SpeedStatQuizSetup),
    "quizzes/$SPEED_INTERACTIONS_PATH" to listOf(AppRoute.Home, AppRoute.Quizzes, AppRoute.SpeedInteractionsHomeSetup),
)

/**
 * The URLs of the web app, as paths relative to its root
 */
internal object WebRoutes {

    /**
     * The screens to open for a path, with its query if it has one. A path that isn't known opens the home screen
     */
    fun backStackOf(url: String): List<AppRoute> {
        val path = url.substringBefore('?')
        val query = url.substringAfter('?', missingDelimiterValue = "")
        val normalizedPath = path.split('/').filter { it.isNotEmpty() }.joinToString("/").lowercase()
        BACK_STACK_BY_PATH[normalizedPath]?.let { return it }
        val segments = normalizedPath.split('/')
        return when {
            // a Pokémon is right under the Pokédex (pokedex/metagross), as it was before the Pokédex had other parts.
            // Its sheet is above the list of the Pokémon, where its back button goes
            segments.size == 2 && segments[0] == POKEDEX_PATH ->
                listOf(AppRoute.Home, AppRoute.Pokedex, AppRoute.PokedexPokemon(), AppRoute.PokedexPokemon(segments[1]))
            // a move's sheet is above the list of the moves
            segments.size == 3 && segments[0] == POKEDEX_PATH && segments[1] == POKEDEX_MOVES_PATH -> {
                // a badly encoded name throws
                val move = runCatching { segments[2].decodeURLPart() }.getOrNull() ?: return listOf(AppRoute.Home)
                listOf(AppRoute.Home, AppRoute.Pokedex, AppRoute.PokedexMoves, AppRoute.PokedexMove(move))
            }
            // an ability's sheet is above the list of the abilities
            segments.size == 3 && segments[0] == POKEDEX_PATH && segments[1] == POKEDEX_ABILITIES_PATH -> {
                // a badly encoded name throws
                val ability = runCatching { segments[2].decodeURLPart() }.getOrNull() ?: return listOf(AppRoute.Home)
                listOf(AppRoute.Home, AppRoute.Pokedex, AppRoute.PokedexAbilities, AppRoute.PokedexAbility(ability))
            }
            // a Pokémon's usage is above the ranking
            segments.size == 2 && segments[0] == USAGE_PATH ->
                listOfNotNull(
                    AppRoute.Home,
                    AppRoute.ChampionsUsage,
                    usageIdOf(segments[1]).takeIf { it.isNotEmpty() }?.let { AppRoute.ChampionsUsagePokemon(it) },
                )
            segments.size in 2..3 && segments[0] == TEAMS_PATH -> teamBackStackOf(segments[1], segments.getOrNull(2), query)
            segments.size == 4 && segments[0] == TEAMS_PATH -> teamScreenBackStackOf(segments[1], segments[2], segments[3])
            else -> listOf(AppRoute.Home)
        }
    }

    /**
     * A tab that isn't known opens the team's first one. Whether the team exists is only known once it's loaded: its
     * screen goes back to the home screen if it doesn't
     */
    private fun teamBackStackOf(teamId: String, tabPath: String?, query: String): List<AppRoute> {
        val id = Uuid.parseOrNull(teamId) ?: return listOf(AppRoute.Home)
        // as from the team's menu: in place of the team's screen, going back to it when leaving. It goes back to the
        // team's screen too if the team can't be edited, which goes back to the home screen if it doesn't exist
        if (tabPath == EDIT_TEAM_PATH) return listOf(AppRoute.Home, AppRoute.EditTeam(id, redirectToTeamlytics = true))
        val tab = TeamlyticsTab.entries.find { it.path == tabPath } ?: TeamlyticsTab.OVERVIEW
        // only the replays tab has replays to scroll to
        val replayRef = if (tab == TeamlyticsTab.REPLAYS) parseQueryString(query)[REPLAY_REF_PARAM]?.ifEmpty { null } else null
        return listOf(AppRoute.Home, AppRoute.Teamlytics(id, tab, replayRef))
    }

    /**
     * A screen above a team's tab. Whether the team and its pokemon exist is only known once loaded: these screens go
     * back to the team's one if they don't, which goes back to the home screen if the team doesn't
     */
    private fun teamScreenBackStackOf(teamId: String, screenPath: String, screenParam: String): List<AppRoute> {
        val id = Uuid.parseOrNull(teamId) ?: return listOf(AppRoute.Home)
        return when {
            screenPath == TEAM_POKEMON_PATH -> {
                // a badly encoded name throws
                val pokemonName = runCatching { PokemonName(screenParam.decodeURLPart()).normalized.value }.getOrNull()
                    ?: return listOf(AppRoute.Home)
                listOf(AppRoute.Home, AppRoute.Teamlytics(id), AppRoute.PokemonDetails(id, pokemonName))
            }
            screenPath == TeamlyticsTab.QUIZZES.path && screenParam == SPEED_INTERACTIONS_PATH ->
                listOf(AppRoute.Home, AppRoute.Teamlytics(id, TeamlyticsTab.QUIZZES), AppRoute.SpeedInteractionsTeamSetup(id))
            else -> listOf(AppRoute.Home)
        }
    }

    /**
     * The path of a back stack: the one of its last screen having one, as not all screens have an URL (e.g. a running
     * quiz is at the URL of its setup)
     */
    fun pathOf(backStack: List<NavKey>): String =
        backStack.asReversed().firstNotNullOfOrNull(::pathOfRoute).orEmpty()

    private fun pathOfRoute(route: NavKey): String? = when (route) {
        is AppRoute.PokedexPokemon -> "$POKEDEX_PATH/${route.form ?: POKEDEX_POKEMON_PATH}"
        is AppRoute.PokedexAbility -> "$POKEDEX_PATH/$POKEDEX_ABILITIES_PATH/${route.ability.encodeURLPathPart()}"
        // ids aren't always URL safe, e.g. king's-shield
        is AppRoute.PokedexMove -> "$POKEDEX_PATH/$POKEDEX_MOVES_PATH/${route.move.encodeURLPathPart()}"
        is AppRoute.ChampionsUsagePokemon -> "$USAGE_PATH/${route.id}"
        is AppRoute.Teamlytics -> {
            val teamPath = "$TEAMS_PATH/${route.teamId}"
            val query = route.replayRef?.let { "?$REPLAY_REF_PARAM=${it.encodeURLParameter()}" }.orEmpty()
            // the first tab is the team's own URL
            if (route.tab == TeamlyticsTab.OVERVIEW) teamPath else "$teamPath/${route.tab.path}$query"
        }
        // whether opened from the home screen or from the team's menu
        is AppRoute.EditTeam -> "$TEAMS_PATH/${route.teamId?.let { "$it/$EDIT_TEAM_PATH" } ?: NEW_TEAM_PATH}"
        // names aren't always URL safe, e.g. Flabébé
        is AppRoute.PokemonDetails -> "$TEAMS_PATH/${route.teamId}/$TEAM_POKEMON_PATH/${route.pokemonName.encodeURLPathPart()}"
        is AppRoute.SpeedInteractionsTeamSetup -> "$TEAMS_PATH/${route.teamId}/${TeamlyticsTab.QUIZZES.path}/$SPEED_INTERACTIONS_PATH"
        // the team it was opened with is only chosen in its lobby
        is AppRoute.Play -> PLAY_PATH
        else -> BACK_STACK_BY_PATH.entries.find { it.value.last() == route }?.key
    }
}

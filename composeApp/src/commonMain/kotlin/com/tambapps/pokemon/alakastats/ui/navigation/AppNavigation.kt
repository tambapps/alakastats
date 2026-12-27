package com.tambapps.pokemon.alakastats.ui.navigation

import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.runtime.result.rememberResultEventBusNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import androidx.savedstate.serialization.SavedStateConfiguration
import com.tambapps.pokemon.Nature
import com.tambapps.pokemon.PokemonName
import com.tambapps.pokemon.alakastats.domain.model.Format
import com.tambapps.pokemon.alakastats.ui.screen.about.AboutScreen
import com.tambapps.pokemon.alakastats.ui.screen.cloudsync.CloudSyncScreen
import com.tambapps.pokemon.alakastats.ui.screen.damagecalc.DamageCalcScreen
import com.tambapps.pokemon.alakastats.ui.screen.editteam.EditTeamScreen
import com.tambapps.pokemon.alakastats.ui.screen.home.HomeScreen
import com.tambapps.pokemon.alakastats.ui.screen.showdownreplays.ShowdownReplaysScreen
import com.tambapps.pokemon.alakastats.ui.screen.championsusage.ChampionsUsageScreen
import com.tambapps.pokemon.alakastats.ui.screen.championsusage.PokemonUsageScreen
import com.tambapps.pokemon.alakastats.ui.screen.ladder.LadderScreen
import com.tambapps.pokemon.alakastats.ui.screen.manualreplay.ManualReplayScreen
import com.tambapps.pokemon.alakastats.ui.screen.play.PlayBattleScreen
import com.tambapps.pokemon.alakastats.ui.screen.play.PlayScreen
import com.tambapps.pokemon.alakastats.ui.screen.pokedex.PokedexHomeScreen
import com.tambapps.pokemon.alakastats.ui.screen.pokedex.PokedexMoveScreen
import com.tambapps.pokemon.alakastats.ui.screen.pokedex.PokedexMovesScreen
import com.tambapps.pokemon.alakastats.ui.screen.pokedex.PokedexPokemonListScreen
import com.tambapps.pokemon.alakastats.ui.screen.pokedex.PokedexScreen
import com.tambapps.pokemon.alakastats.ui.screen.pokedex.PokedexAbilitiesScreen
import com.tambapps.pokemon.alakastats.ui.screen.pokedex.PokedexAbilityScreen
import com.tambapps.pokemon.alakastats.ui.screen.pokedex.SpeedTiersScreen
import com.tambapps.pokemon.alakastats.ui.screen.quizzes.NatureQuizScreen
import com.tambapps.pokemon.alakastats.ui.screen.quizzes.NatureQuizSetupScreen
import com.tambapps.pokemon.alakastats.ui.screen.quizzes.QuizDirection
import com.tambapps.pokemon.alakastats.ui.screen.quizzes.QuizzesHomeScreen
import com.tambapps.pokemon.alakastats.ui.screen.quizzes.SpeedInteractionsHomeSetupScreen
import com.tambapps.pokemon.alakastats.ui.screen.quizzes.SpeedInteractionsMode
import com.tambapps.pokemon.alakastats.ui.screen.quizzes.SpeedInteractionsQuizScreen
import com.tambapps.pokemon.alakastats.ui.screen.quizzes.SpeedInteractionsTeamSetupScreen
import com.tambapps.pokemon.alakastats.ui.screen.quizzes.SpeedStatQuizScreen
import com.tambapps.pokemon.alakastats.ui.screen.quizzes.SpeedStatQuizSetupScreen
import com.tambapps.pokemon.alakastats.ui.screen.teamlytics.TeamlyticsScreen
import com.tambapps.pokemon.alakastats.ui.screen.teamlytics.TeamlyticsTab
import com.tambapps.pokemon.alakastats.ui.screen.teamlytics.detail.PokemonDetailsScreen
import com.tambapps.pokemon.alakastats.ui.screen.videoimport.VideoBattleReviewScreen
import com.tambapps.pokemon.alakastats.ui.screen.videoimport.VideoImportScreen
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.modules.SerializersModule
import kotlinx.serialization.modules.polymorphic
import kotlinx.serialization.modules.subclassesOfSealed
import kotlin.uuid.Uuid

/**
 * The app's screens. They're saved with the back stack (e.g. when the Android activity is recreated): they must only
 * hold what identifies what they show, not the data itself
 */
@Serializable
sealed interface AppRoute : NavKey {
    /** The teams' list */
    @Serializable
    data object Home : AppRoute

    @Serializable
    data object ShowdownReplays : AppRoute

    /**
     * Playing on Showdown from the app, only on Android and iOS: the login, then the lobby
     * @param teamId the team chosen in the lobby when it opens, null for the last one chosen
     */
    @Serializable
    data class Play(val teamId: Uuid? = null) : AppRoute

    /** A battle on Showdown. @param roomId its room, e.g. battle-gen9championsvgc2026regmd-42 */
    @Serializable
    data class PlayBattle(val roomId: String) : AppRoute

    /** The top trainers of Pokémon Champions' ladders */
    @Serializable
    data object Ladder : AppRoute

    /** The most used Pokémon of Pokémon Champions' doubles ladder */
    @Serializable
    data object ChampionsUsage : AppRoute

    /** How a Pokémon is played on Pokémon Champions' doubles ladder. @param id its id in MetaRoll's API */
    @Serializable
    data class ChampionsUsagePokemon(val id: String) : AppRoute

    /** The Pokédex's home screen, leading to its parts */
    @Serializable
    data object Pokedex : AppRoute

    /** The Pokémon of the Pokédex: their list, or the sheet of one. @param form the form shown, null for the list */
    @Serializable
    data class PokedexPokemon(val form: String? = null) : AppRoute

    @Serializable
    data object PokedexAbilities : AppRoute

    @Serializable
    data object PokedexMoves : AppRoute

    /** The sheet of an ability of the Pokédex. @param ability its id in the Pokédex, e.g. intimidate */
    @Serializable
    data class PokedexAbility(val ability: String) : AppRoute

    /** The sheet of a move of the Pokédex. @param move its id in the Pokédex, e.g. trick-room */
    @Serializable
    data class PokedexMove(val move: String) : AppRoute

    /** The level 50 speeds of the Pokémon, grouped by base speed */
    @Serializable
    data object SpeedTiers : AppRoute

    @Serializable
    data object CloudSync : AppRoute

    @Serializable
    data object About : AppRoute

    @Serializable
    data object DamageCalc : AppRoute

    /** @param replayRef the replay to scroll to in the replays tab, null for none */
    @Serializable
    data class Teamlytics(
        val teamId: Uuid,
        val tab: TeamlyticsTab = TeamlyticsTab.OVERVIEW,
        val replayRef: String? = null,
    ) : AppRoute

    /** @param teamId null to create a team */
    @Serializable
    data class EditTeam(val teamId: Uuid? = null, val redirectToTeamlytics: Boolean = false) : AppRoute

    @Serializable
    data class PokemonDetails(val teamId: Uuid, val pokemonName: String) : AppRoute

    /** @param replayReference the manual replay to edit, null to create one */
    @Serializable
    data class ManualReplay(val teamId: Uuid, val replayReference: String? = null) : AppRoute

    /** @param teamId the team it was opened from, null from the navigation drawer */
    @Serializable
    data class VideoImport(val teamId: Uuid? = null) : AppRoute

    /** @param index the battle of the video being imported */
    @Serializable
    data class VideoImportBattle(val index: Int) : AppRoute

    @Serializable
    data object Quizzes : AppRoute

    @Serializable
    data object NatureQuizSetup : AppRoute

    @Serializable
    data class NatureQuiz(val natures: List<Nature>, val direction: QuizDirection) : AppRoute

    @Serializable
    data object SpeedStatQuizSetup : AppRoute

    @Serializable
    data class SpeedStatQuiz(
        val format: Format,
        val allowChoiceScarf: Boolean,
        val useMaxStatPoints: Boolean,
        val useSpeedBoostingNature: Boolean,
    ) : AppRoute

    @Serializable
    data object SpeedInteractionsHomeSetup : AppRoute

    @Serializable
    data class SpeedInteractionsTeamSetup(val teamId: Uuid) : AppRoute

    @Serializable
    data class SpeedInteractionsQuiz(val mode: SpeedInteractionsMode) : AppRoute
}

class AppNavigator(private val backStack: MutableList<NavKey>) {
    fun push(route: AppRoute) {
        backStack.add(route)
    }

    /** Never removes the root screen */
    fun pop() {
        if (backStack.size > 1) backStack.removeLastOrNull()
    }

    /**
     * Goes to one of the parts of the app, right above the root screen: the screens of the part that was shown are
     * left, as a back from a part goes back to the root
     */
    fun navigateToTopLevel(route: AppRoute) {
        // in one go, for what follows the back stack (e.g. the web app's URL) to only see where it ends
        Snapshot.withMutableSnapshot {
            while (backStack.size > 1) backStack.removeLastOrNull()
            if (backStack.firstOrNull() != route) backStack.add(route)
        }
    }

    fun replace(route: AppRoute) {
        backStack[backStack.lastIndex] = route
    }

    /** Replaces the last screen if it still is the given one: another one may just have been pushed above it */
    fun replaceIfCurrent(current: AppRoute, route: AppRoute) {
        if (backStack.lastOrNull() == current) replace(route)
    }

    /**
     * Opens a battle that starts on Showdown: above the lobby, opened above the screen shown if it was left meanwhile,
     * for that screen to be found again after them
     * @param isSearchedHere whether the match was searched from the app: one searched elsewhere only opens in the lobby
     */
    fun openStartedBattle(roomId: String, isSearchedHere: Boolean) {
        val shown = backStack.lastOrNull()
        // a battle's screen opens the next game of its best-of set itself
        if (shown is AppRoute.PlayBattle || shown !is AppRoute.Play && !isSearchedHere) return
        Snapshot.withMutableSnapshot {
            if (backStack.none { it is AppRoute.Play }) backStack.add(AppRoute.Play())
            backStack.add(AppRoute.PlayBattle(roomId))
        }
    }
}

val LocalAppNavigator = staticCompositionLocalOf<AppNavigator> { error("No AppNavigator provided") }

@OptIn(ExperimentalSerializationApi::class)
val appRouteSavedStateConfiguration = SavedStateConfiguration {
    serializersModule = SerializersModule {
        polymorphic(NavKey::class) {
            // rather than a list of the routes, which a new one could be missing from: it would crash when restored
            subclassesOfSealed<AppRoute>()
        }
    }
}

/**
 * @param startRoutes the screens at start, the last one being shown
 * @param backStackEffect what follows the back stack, e.g. the web app's URL
 */
@Composable
fun AppNavDisplay(startRoutes: List<AppRoute>, backStackEffect: @Composable (NavBackStack<NavKey>) -> Unit) {
    val backStack = rememberNavBackStack(appRouteSavedStateConfiguration, *startRoutes.toTypedArray())
    val navigator = remember(backStack) { AppNavigator(backStack) }
    val backInterceptors = remember { BackInterceptors() }
    CompositionLocalProvider(LocalAppNavigator provides navigator, LocalBackInterceptors provides backInterceptors) {
        backStackEffect(backStack)
        ShowdownMatchEffect(backStack, navigator)
        LaunchedEffect(navigator) {
            // the shortcut the app was opened with, at launch or while running
            AppShortcuts.pending.filterNotNull().collect { shortcut ->
                navigator.navigateToTopLevel(shortcut.route)
                AppShortcuts.consume(shortcut)
            }
        }
        WithAppNavigationDrawer(backStack, navigator) {
            NavDisplay(
                backStack = backStack,
                onBack = navigator::pop,
                entryDecorators = listOf(
                    rememberSaveableStateHolderNavEntryDecorator(),
                    rememberViewModelStoreNavEntryDecorator(),
                    rememberResultEventBusNavEntryDecorator(),
                ),
                // the screens aren't animated
                transitionSpec = { ContentTransform(EnterTransition.None, ExitTransition.None) },
                popTransitionSpec = { ContentTransform(EnterTransition.None, ExitTransition.None) },
                predictivePopTransitionSpec = { ContentTransform(EnterTransition.None, ExitTransition.None) },
                entryProvider = entryProvider {
                    entry<AppRoute.Home> { HomeScreen() }
                    entry<AppRoute.ShowdownReplays> { ShowdownReplaysScreen() }
                    entry<AppRoute.Play> { PlayScreen(it.teamId) }
                    entry<AppRoute.PlayBattle> { PlayBattleScreen(it.roomId) }
                    entry<AppRoute.Ladder> { LadderScreen() }
                    entry<AppRoute.ChampionsUsage> { ChampionsUsageScreen() }
                    entry<AppRoute.ChampionsUsagePokemon> { PokemonUsageScreen(it.id) }
                    // the same content whatever the form: changing it keeps the screen, its view model and its animations
                    entry<AppRoute.Pokedex> { PokedexHomeScreen() }
                    // the same sheet whatever the form: changing it keeps the screen, its view model and its animations
                    entry<AppRoute.PokedexPokemon>(clazzContentKey = { if (it.form == null) "pokedex-pokemon-list" else "pokedex-pokemon" }) {
                        val form = it.form
                        if (form == null) PokedexPokemonListScreen() else PokedexScreen(form)
                    }
                    entry<AppRoute.PokedexAbilities> { PokedexAbilitiesScreen() }
                    entry<AppRoute.PokedexAbility> { PokedexAbilityScreen(it.ability) }
                    entry<AppRoute.PokedexMoves> { PokedexMovesScreen() }
                    entry<AppRoute.PokedexMove> { PokedexMoveScreen(it.move) }
                    entry<AppRoute.SpeedTiers> { SpeedTiersScreen() }
                    entry<AppRoute.CloudSync> { CloudSyncScreen() }
                    entry<AppRoute.About> { AboutScreen() }
                    entry<AppRoute.DamageCalc> { DamageCalcScreen() }
                    // the same content whatever the tab: changing it keeps the screen and its view model
                    entry<AppRoute.Teamlytics>(clazzContentKey = { "teamlytics-${it.teamId}" }) {
                        TeamlyticsScreen(it.teamId, it.tab, it.replayRef)
                    }
                    entry<AppRoute.EditTeam> { EditTeamScreen(it.teamId, it.redirectToTeamlytics) }
                    entry<AppRoute.PokemonDetails> { PokemonDetailsScreen(it.teamId, PokemonName(it.pokemonName)) }
                    entry<AppRoute.ManualReplay> { ManualReplayScreen(it.teamId, it.replayReference) }
                    entry<AppRoute.VideoImport> { VideoImportScreen(it.teamId) }
                    entry<AppRoute.VideoImportBattle> { VideoBattleReviewScreen(it.index) }
                    entry<AppRoute.Quizzes> { QuizzesHomeScreen() }
                    entry<AppRoute.NatureQuizSetup> { NatureQuizSetupScreen() }
                    entry<AppRoute.NatureQuiz> { NatureQuizScreen(it.natures, it.direction) }
                    entry<AppRoute.SpeedStatQuizSetup> { SpeedStatQuizSetupScreen() }
                    entry<AppRoute.SpeedStatQuiz> {
                        SpeedStatQuizScreen(it.format, it.allowChoiceScarf, it.useMaxStatPoints, it.useSpeedBoostingNature)
                    }
                    entry<AppRoute.SpeedInteractionsHomeSetup> { SpeedInteractionsHomeSetupScreen() }
                    entry<AppRoute.SpeedInteractionsTeamSetup> { SpeedInteractionsTeamSetupScreen(it.teamId) }
                    entry<AppRoute.SpeedInteractionsQuiz> { SpeedInteractionsQuizScreen(it.mode) }
                },
            )
        }
    }
}

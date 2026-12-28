package com.tambapps.pokemon.alakastats.ui.navigation

import alakastats.composeapp.generated.resources.Res
import alakastats.composeapp.generated.resources.calculate
import alakastats.composeapp.generated.resources.group
import alakastats.composeapp.generated.resources.info
import alakastats.composeapp.generated.resources.leaderboard
import alakastats.composeapp.generated.resources.menu
import alakastats.composeapp.generated.resources.play_arrow
import alakastats.composeapp.generated.resources.pokedex
import alakastats.composeapp.generated.resources.privacy_tip
import alakastats.composeapp.generated.resources.quiz
import alakastats.composeapp.generated.resources.showdown
import alakastats.composeapp.generated.resources.trending_up
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationDrawerItemDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.navigation3.runtime.NavKey
import com.tambapps.pokemon.alakastats.ui.screen.home.PRIVACY_POLICY_URL
import com.tambapps.pokemon.alakastats.ui.theme.LocalIsCompact
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource

/** The sections of the navigation drawer, separated by a divider */
internal enum class DrawerSection { MAIN, CHAMPIONS }

/**
 * The parts of the app, reached from the navigation drawer
 */
internal enum class TopLevelDestination(
    val label: String,
    val icon: DrawableResource,
    val route: AppRoute,
    val section: DrawerSection = DrawerSection.MAIN,
) {
    TEAMS("Teams", Res.drawable.group, AppRoute.Home),
    PLAY("Play", Res.drawable.showdown, AppRoute.Play()),
    SHOWDOWN_REPLAYS("Replays", Res.drawable.play_arrow, AppRoute.ShowdownReplays),
    DAMAGE_CALC("Damage Calc", Res.drawable.calculate, AppRoute.DamageCalc),
    QUIZZES("Quizzes", Res.drawable.quiz, AppRoute.Quizzes),
    POKEDEX("Pokédex", Res.drawable.pokedex, AppRoute.Pokedex),
    LADDER("Champions Ladder", Res.drawable.leaderboard, AppRoute.Ladder, DrawerSection.CHAMPIONS),
    CHAMPIONS_USAGE("Champions Usage", Res.drawable.trending_up, AppRoute.ChampionsUsage, DrawerSection.CHAMPIONS);

    companion object {
        /**
         * The destination a screen is, null for a screen below one of them. By its kind, as Play can be opened with a
         * team
         */
        fun of(route: NavKey?): TopLevelDestination? = route?.let { entries.find { it.route::class == route::class } }
    }
}

/**
 * The navigation between the parts of the app: a drawer, closed until the menu button opens it for it not to take any
 * room. The button is only on the parts of the app, where the screens below them have their back button
 */
@Composable
internal fun WithAppNavigationDrawer(backStack: List<NavKey>, navigator: AppNavigator, content: @Composable () -> Unit) {
    val current = TopLevelDestination.of(backStack.lastOrNull())
    val destinations = TopLevelDestination.entries
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val uriHandler = LocalUriHandler.current
    // a screen without the drawer can't have it open
    LaunchedEffect(current == null) {
        if (current == null) drawerState.snapTo(DrawerValue.Closed)
    }
    ModalNavigationDrawer(
        drawerState = drawerState,
        // only to close it: opening it by dragging would be unexpected with a mouse, and would fight Android's back
        // gesture on phones
        gesturesEnabled = drawerState.isOpen,
        drawerContent = {
            ModalDrawerSheet(Modifier.width(280.dp)) {
                // all the items don't fit on a small phone, or in landscape
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    Text(
                        "Alakastats",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 28.dp, vertical = 24.dp),
                    )
                    for (section in DrawerSection.entries) {
                        for (destination in destinations.filter { it.section == section }) {
                            NavigationDrawerItem(
                                selected = destination == current,
                                onClick = {
                                    scope.launch { drawerState.close() }
                                    if (destination != current) navigator.leaveScreen { navigator.navigateToTopLevel(destination.route) }
                                },
                                icon = { DestinationIcon(destination) },
                                label = { Text(destination.label) },
                                modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding),
                            )
                        }
                        HorizontalDivider(Modifier.padding(horizontal = 28.dp, vertical = 8.dp))
                    }
                    // not a part of the app: opened above the current one, its back button going back to it
                    NavigationDrawerItem(
                        selected = false,
                        onClick = {
                            scope.launch { drawerState.close() }
                            navigator.leaveScreen { navigator.push(AppRoute.About) }
                        },
                        icon = { Icon(painter = painterResource(Res.drawable.info), contentDescription = null, modifier = Modifier.size(24.dp)) },
                        label = { Text("About") },
                        modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding),
                    )
                    // a web page, opened in the browser
                    NavigationDrawerItem(
                        selected = false,
                        onClick = {
                            scope.launch { drawerState.close() }
                            uriHandler.openUri(PRIVACY_POLICY_URL)
                        },
                        icon = { Icon(painter = painterResource(Res.drawable.privacy_tip), contentDescription = null, modifier = Modifier.size(24.dp)) },
                        label = { Text("Privacy policy") },
                        modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding),
                    )
                }
            }
        },
    ) {
        // the content is always at the same place, whether the button is shown or not: it keeps the screens' state
        Box(Modifier.fillMaxSize()) {
            content()
            if (current != null) {
                // where the screens below the parts have their back button, out of the status bar and the notch
                IconButton(
                    onClick = { scope.launch { drawerState.open() } },
                    modifier = Modifier.align(Alignment.TopStart)
                        .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Start))
                        .padding(if (LocalIsCompact.current) 4.dp else 16.dp),
                ) {
                    Icon(painter = painterResource(Res.drawable.menu), contentDescription = "Menu")
                }
            }
        }
    }
}

@Composable
private fun DestinationIcon(destination: TopLevelDestination) {
    Icon(painter = painterResource(destination.icon), contentDescription = null, modifier = Modifier.size(24.dp))
}

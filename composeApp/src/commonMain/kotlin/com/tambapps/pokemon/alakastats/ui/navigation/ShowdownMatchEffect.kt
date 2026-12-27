package com.tambapps.pokemon.alakastats.ui.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.navigation3.runtime.NavKey
import com.tambapps.pokemon.alakastats.infrastructure.showdown.ShowdownClient
import kotlinx.coroutines.flow.combine
import org.koin.compose.koinInject

/**
 * Opens the battles starting on Showdown, and cancels the search for a match once the lobby isn't shown: it would go on
 * unseen. From the back stack rather than the lobby's screen, which also goes away when the device is rotated
 */
@Composable
fun ShowdownMatchEffect(backStack: List<NavKey>, navigator: AppNavigator) {
    val client = koinInject<ShowdownClient>()
    LaunchedEffect(navigator, client) {
        client.battleStarts.collect { roomId -> navigator.openStartedBattle(roomId, client.isSearchedHere(roomId)) }
    }
    LaunchedEffect(backStack, client) {
        // the search too: it only starts once Showdown checked the team, the lobby may be left meanwhile
        combine(snapshotFlow { backStack.lastOrNull() }, client.search) { shown, search ->
            shown !is AppRoute.Play && search.isSearching
        }.collect { isUnseen -> if (isUnseen) client.cancelOwnSearch() }
    }
}

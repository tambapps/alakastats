package com.tambapps.pokemon.alakastats.ui.screen.videoimport

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.tambapps.pokemon.alakastats.ui.LocalSnackBar
import com.tambapps.pokemon.alakastats.ui.SnackBar
import com.tambapps.pokemon.alakastats.ui.navigation.LocalAppNavigator
import com.tambapps.pokemon.alakastats.ui.screen.manualreplay.ManualReplayForm
import com.tambapps.pokemon.alakastats.ui.screen.manualreplay.ManualReplayLoadState
import com.tambapps.pokemon.alakastats.ui.screen.manualreplay.ManualReplayLoaderViewModel
import com.tambapps.pokemon.alakastats.ui.screen.manualreplay.ManualReplayViewModel
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

/**
 * The replay of a battle of the video being imported, in the manual replay form, next to what was read on the video.
 * Done keeps it in the import, saved with the other battles
 *
 * @param index the battle in the import
 */
@Composable
fun VideoBattleReviewScreen(index: Int) {
    val session = koinInject<VideoImportSession>()
    val state by session.state.collectAsState()
    val navigator = LocalAppNavigator.current
    val battle = (state as? VideoImportState.Read)?.battles?.getOrNull(index)
    val teamId = battle?.team?.id
    if (battle?.replay == null || teamId == null) {
        // e.g. the app was closed since, the import being lost
        LaunchedEffect(Unit) { navigator.pop() }
        return
    }
    val loader = koinViewModel<ManualReplayLoaderViewModel> { parametersOf(teamId, null) }
    LaunchedEffect(loader) {
        loader.load()
    }
    when (val loadState = loader.state) {
        ManualReplayLoadState.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        is ManualReplayLoadState.Failed -> {
            val snackBar = LocalSnackBar.current
            LaunchedEffect(Unit) {
                snackBar.show(loadState.message, SnackBar.Severity.ERROR)
                navigator.pop()
            }
        }
        is ManualReplayLoadState.Loaded -> {
            val viewModel = koinViewModel<ManualReplayViewModel> { parametersOf(loadState.team, loadState.formatData) }
            ManualReplayForm(
                viewModel = viewModel,
                replayToEdit = battle.replay,
                title = battle.title(index),
                sidePanelTitle = "Video",
                // what the replay misses, the form tells it
                sidePanel = { modifier -> VideoBattleDetails(battle, modifier, showMissing = false) },
            ) { replay ->
                session.updateReplay(index, replay)
                navigator.pop()
            }
        }
    }
}

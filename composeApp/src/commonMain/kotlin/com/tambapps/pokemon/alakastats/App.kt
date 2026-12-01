package com.tambapps.pokemon.alakastats

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import com.tambapps.pokemon.alakastats.infrastructure.datafiles.DataFilesUpdates
import kotlinx.coroutines.launch
import androidx.compose.runtime.setValue
import com.tambapps.pokemon.alakastats.domain.model.FormatRegistry
import com.tambapps.pokemon.alakastats.domain.repository.FormatIndexRepository
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import com.tambapps.pokemon.alakastats.infrastructure.sync.TeamSyncService
import com.tambapps.pokemon.alakastats.ui.screen.cloudsync.SyncMergeNotifier
import com.tambapps.pokemon.alakastats.ui.SnackBarContext
import com.tambapps.pokemon.alakastats.ui.navigation.AppNavDisplay
import com.tambapps.pokemon.alakastats.ui.navigation.AppRoute
import com.tambapps.pokemon.alakastats.ui.service.LocalPokemonImageService
import com.tambapps.pokemon.alakastats.ui.service.PokemonImageService
import com.tambapps.pokemon.alakastats.ui.theme.AppTheme
import com.tambapps.pokemon.alakastats.ui.theme.ProvideIsCompact
import org.koin.compose.koinInject

/**
 * @param startRoutes the screens at start, the last one being shown, e.g. the ones of the web app's URL
 * @param backStackEffect what follows the back stack, e.g. the web app's URL
 */
@Composable
fun App(
    startRoutes: List<AppRoute> = listOf(AppRoute.Home),
    backStackEffect: @Composable (NavBackStack<NavKey>) -> Unit = {},
) {
    val syncService = koinInject<TeamSyncService>()
    LaunchedEffect(Unit) {
        // syncs only if the user connected a cloud storage
        syncService.start()
    }
    val dataFilesUpdates = koinInject<DataFilesUpdates>()
    val scope = rememberCoroutineScope()
    LifecycleResumeEffect(Unit) {
        // back to the app: changes may have been made on another device
        syncService.syncIfStale()
        // on mobile, at start then from time to time: a new regulation is used from the next start
        scope.launch { dataFilesUpdates.updateIfStale() }
        onPauseOrDispose {}
    }
    // the screens read the formats synchronously: they're shown once the regulations are known
    val formatIndexRepository = koinInject<FormatIndexRepository>()
    var formatsLoaded by remember { mutableStateOf(FormatRegistry.isLoaded) }
    LaunchedEffect(Unit) {
        if (!formatsLoaded) {
            // a bundled file that can't be read (FormatIndexFileTest checks it is): no format is a regulation
            runCatching { formatIndexRepository.get() }.onSuccess(FormatRegistry::set)
            formatsLoaded = true
        }
    }
    AppTheme {
        if (!formatsLoaded) return@AppTheme
        ProvideIsCompact {
            SnackBarContext {
                SyncMergeNotifier(syncService)
                CompositionLocalProvider(LocalPokemonImageService provides koinInject<PokemonImageService>()) {
                    AppNavDisplay(startRoutes, backStackEffect)
                }
            }
        }
    }
}
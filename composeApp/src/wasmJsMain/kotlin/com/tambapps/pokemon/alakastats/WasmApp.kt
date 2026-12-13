package com.tambapps.pokemon.alakastats

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.tambapps.pokemon.alakastats.di.appModules
import com.tambapps.pokemon.alakastats.di.wasmModule
import com.tambapps.pokemon.alakastats.ui.navigation.BrowserHistory
import com.tambapps.pokemon.alakastats.ui.navigation.BrowserNavigationSync
import com.tambapps.pokemon.alakastats.ui.navigation.BrowserPageTitle
import com.tambapps.pokemon.alakastats.ui.navigation.WebRoutes
import org.koin.compose.KoinApplication
import org.koin.core.logger.Level
import org.koin.dsl.koinConfiguration

@Composable
fun WasmApp() {
    KoinApplication(
        configuration = koinConfiguration {
            modules(appModules + wasmModule)
        },
        // this overload sets up a print logger, which we don't want
        logLevel = Level.NONE
    ) {
        val history = remember { BrowserHistory() }
        App(
            startRoutes = remember { WebRoutes.backStackOf(history.path) },
            backStackEffect = {
                BrowserNavigationSync(it, history)
                BrowserPageTitle(it)
            },
        )
    }
}
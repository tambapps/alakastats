package com.tambapps.pokemon.alakastats

import androidx.compose.runtime.Composable
import com.tambapps.pokemon.alakastats.di.appModules
import com.tambapps.pokemon.alakastats.di.desktopModule
import org.koin.compose.KoinApplication
import org.koin.core.logger.Level
import org.koin.dsl.koinConfiguration

@Composable
fun DesktopApp() {
    KoinApplication(
        configuration = koinConfiguration {
            modules(appModules + desktopModule)
        },
        logLevel = Level.NONE
    ) {
        App()
    }
}

package com.tambapps.pokemon.alakastats

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import com.tambapps.pokemon.alakastats.di.appModules
import com.tambapps.pokemon.alakastats.di.iosModule
import org.koin.compose.KoinApplication
import org.koin.core.logger.Level
import org.koin.dsl.koinConfiguration

/**
 * The iPad app run on a Mac (Apple silicon, "Designed for iPad") is shown by macOS at 77% of its size, for iPad
 * layouts to look the size of Mac ones: the app's text and sprites came out ~1.3 times smaller than in Chrome.
 * macOS has no setting for it (only Mac Catalyst apps, which Compose Multiplatform doesn't target, have one), so the
 * app makes up for it with a density of 1 / 0.77: on the Mac it then looks like the web app at 100%, its desktop layout
 * included. The window seeming narrower to the app by as much, it takes the desktop layout from a wider window, like
 * Chrome does. A JVM desktop app would look the same, but isn't worth it: a whole target, and no video import (the
 * recorder runs on AVFoundation/Vision from Kotlin/Native)
 */
private const val MAC_SCALE_COMPENSATION = 1f / 0.77f

@Composable
fun IosApp() {
    KoinApplication(
        configuration = koinConfiguration {
            modules(appModules + iosModule)
        },
        logLevel = Level.NONE
    ) {
        if (isIosAppOnMac) {
            val density = LocalDensity.current
            CompositionLocalProvider(
                LocalDensity provides Density(density.density * MAC_SCALE_COMPENSATION, density.fontScale)
            ) {
                App()
            }
        } else {
            App()
        }
    }
}

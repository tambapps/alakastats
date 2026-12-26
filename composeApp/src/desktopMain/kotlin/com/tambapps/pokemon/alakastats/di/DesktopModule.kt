package com.tambapps.pokemon.alakastats.di

import com.tambapps.pokemon.alakastats.GoogleDesktopClient
import com.tambapps.pokemon.alakastats.domain.recorder.VideoRecorder
import com.tambapps.pokemon.alakastats.infrastructure.cloud.BrowserPkceTokenProvider
import com.tambapps.pokemon.alakastats.infrastructure.cloud.auth.GoogleOAuthClientId
import com.tambapps.pokemon.alakastats.infrastructure.cloud.auth.OAuthTokenProvider
import com.tambapps.pokemon.alakastats.infrastructure.datafiles.cachedDataFilesModule
import com.tambapps.pokemon.alakastats.infrastructure.recorder.MacVideoRecorder
import com.tambapps.pokemon.alakastats.infrastructure.repository.storage.createDataFileKStore
import com.tambapps.pokemon.alakastats.infrastructure.repository.storage.createDataFilesStateKStore
import com.tambapps.pokemon.alakastats.infrastructure.security.SecureStore
import com.tambapps.pokemon.alakastats.macos.MacKeychainStore
import com.tambapps.pokemon.alakastats.ui.service.PokemonImageService
import com.tambapps.pokemon.alakastats.ui.service.PokemonUrlImageService
import org.koin.dsl.module

val desktopModule = module {
    includes(cachedDataFilesModule(::createDataFilesStateKStore, ::createDataFileKStore))
    single<PokemonImageService> { PokemonUrlImageService(get()) }
    single<SecureStore> { MacKeychainStore("com.tambapps.pokemon.alakastats.desktop.showdown") }
    MacVideoRecorder.bundledProgram()?.let { program -> single<VideoRecorder> { MacVideoRecorder(program) } }
    // no cloud sync in a build without the Google client (see local.properties in build.gradle.kts)
    if (GoogleDesktopClient.ID.isNotBlank()) {
        single<OAuthTokenProvider> {
            BrowserPkceTokenProvider(
                oAuthClient = get(),
                secureStore = MacKeychainStore("com.tambapps.pokemon.alakastats.desktop.googledrive"),
                clientId = GoogleOAuthClientId(GoogleDesktopClient.ID, GoogleDesktopClient.SECRET.ifBlank { null }),
            )
        }
    }
}

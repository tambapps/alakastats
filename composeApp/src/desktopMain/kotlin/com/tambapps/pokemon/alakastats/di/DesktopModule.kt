package com.tambapps.pokemon.alakastats.di

import com.tambapps.pokemon.alakastats.infrastructure.datafiles.cachedDataFilesModule
import com.tambapps.pokemon.alakastats.infrastructure.repository.storage.createDataFileKStore
import com.tambapps.pokemon.alakastats.infrastructure.repository.storage.createDataFilesStateKStore
import com.tambapps.pokemon.alakastats.infrastructure.security.SecureStore
import com.tambapps.pokemon.alakastats.macos.MacKeychainStore
import com.tambapps.pokemon.alakastats.ui.service.PokemonImageService
import com.tambapps.pokemon.alakastats.ui.service.PokemonUrlImageService
import org.koin.dsl.module

// not there yet: the Google sign-in (OAuthTokenProvider, so no cloud sync) and the video recorder (VideoRecorder)
val desktopModule = module {
    includes(cachedDataFilesModule(::createDataFilesStateKStore, ::createDataFileKStore))
    single<PokemonImageService> { PokemonUrlImageService(get()) }
    single<SecureStore> { MacKeychainStore("com.tambapps.pokemon.alakastats.desktop.showdown") }
}

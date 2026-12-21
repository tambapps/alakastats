package com.tambapps.pokemon.alakastats.di

import com.tambapps.pokemon.alakastats.infrastructure.cloud.AndroidAuthorizationBridge
import com.tambapps.pokemon.alakastats.infrastructure.cloud.GoogleAuthorizationTokenProvider
import com.tambapps.pokemon.alakastats.infrastructure.cloud.auth.OAuthTokenProvider
import com.tambapps.pokemon.alakastats.infrastructure.datafiles.cachedDataFilesModule
import com.tambapps.pokemon.alakastats.infrastructure.security.AndroidKeystoreSecureStore
import com.tambapps.pokemon.alakastats.infrastructure.security.SecureStore
import com.tambapps.pokemon.alakastats.infrastructure.repository.storage.createDataFileKStore
import com.tambapps.pokemon.alakastats.infrastructure.repository.storage.createDataFilesStateKStore
import com.tambapps.pokemon.alakastats.ui.service.PokemonUrlImageService
import com.tambapps.pokemon.alakastats.ui.service.PokemonImageService
import org.koin.dsl.module

val androidModule = module {
    includes(cachedDataFilesModule(::createDataFilesStateKStore, ::createDataFileKStore))
    single<PokemonImageService> { PokemonUrlImageService(get()) }
    single { AndroidAuthorizationBridge() }
    single<OAuthTokenProvider> { GoogleAuthorizationTokenProvider(get(), get(), get()) }
    single<SecureStore> { AndroidKeystoreSecureStore(get()) }
}

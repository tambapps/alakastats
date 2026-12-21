package com.tambapps.pokemon.alakastats.di

import com.tambapps.pokemon.alakastats.infrastructure.cloud.IosPkceTokenProvider
import com.tambapps.pokemon.alakastats.infrastructure.cloud.KeychainStore
import com.tambapps.pokemon.alakastats.infrastructure.security.SecureStore
import com.tambapps.pokemon.alakastats.infrastructure.cloud.auth.OAuthTokenProvider
import com.tambapps.pokemon.alakastats.domain.recorder.VideoRecorder
import com.tambapps.pokemon.alakastats.infrastructure.datafiles.cachedDataFilesModule
import com.tambapps.pokemon.alakastats.infrastructure.recorder.IosVideoRecorder
import com.tambapps.pokemon.alakastats.infrastructure.repository.storage.createDataFileKStore
import com.tambapps.pokemon.alakastats.infrastructure.repository.storage.createDataFilesStateKStore
import com.tambapps.pokemon.alakastats.ui.service.PokemonUrlImageService
import com.tambapps.pokemon.alakastats.ui.service.PokemonImageService
import org.koin.dsl.module

val iosModule = module {
    includes(cachedDataFilesModule(::createDataFilesStateKStore, ::createDataFileKStore))
    single<PokemonImageService> { PokemonUrlImageService(get()) }
    single<OAuthTokenProvider> { IosPkceTokenProvider(get()) }
    // only the iOS app reads battle videos
    single<VideoRecorder> { IosVideoRecorder() }
    single<SecureStore> { KeychainStore("com.tambapps.pokemon.alakastats.showdown") }
    /* HttpClient to make calls to graphql.pokeApi work on simulator.
    Don't forget the allowOverride(true) in IosApp.kt
    single<HttpClient> {
        HttpClient(Darwin) {
            install(ContentNegotiation) {
                json(get<Json>())
            }
            engine {
                val delegate = KtorNSURLSessionDelegate()
                val session = NSURLSession.sessionWithConfiguration(
                    NSURLSessionConfiguration.ephemeralSessionConfiguration(),
                    delegate,
                    delegateQueue = null
                )
                usePreconfiguredSession(session, delegate)
            }
        }
    }

     */
}

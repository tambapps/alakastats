package com.tambapps.pokemon.alakastats.infrastructure.util

import io.ktor.client.HttpClientConfig
import io.ktor.client.plugins.HttpResponseValidator
import kotlinx.io.IOException

/**
 * Makes the requests that couldn't reach their server fail with an [IOException] on the web too. There, Ktor throws an
 * [Error], which no catch of an [Exception] handles: it would crash the whole app
 */
fun HttpClientConfig<*>.fetchErrorsAsExceptions() {
    HttpResponseValidator {
        handleResponseExceptionWithRequest { cause, request ->
            // exactly this class: its subclasses are actual errors, such as the JVM running out of memory
            if (cause::class == Error::class) {
                throw IOException("${request.url.host} couldn't be reached", cause)
            }
        }
    }
}

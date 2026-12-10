package com.tambapps.pokemon.alakastats.domain.model

import kotlin.time.Duration
import kotlin.time.Instant

/** A value downloaded from an API, to download again only once older than the API asks */
data class Cached<out T>(
    val value: T,
    val fetchedAt: Instant,
    val maxAge: Duration,
) {
    fun isFresh(now: Instant) = now - fetchedAt < maxAge
}

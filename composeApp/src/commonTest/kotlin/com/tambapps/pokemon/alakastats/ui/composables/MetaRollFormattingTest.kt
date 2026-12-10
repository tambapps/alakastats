package com.tambapps.pokemon.alakastats.ui.composables

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

class MetaRollFormattingTest {

    @Test
    fun aRateHasAtMostOneDecimal() {
        assertEquals("80.9", formatTenths(80.9))
        assertEquals("68", formatTenths(68.0))
    }

    @Test
    fun theTimeSinceIsInTheLargestUnit() {
        val now = Instant.parse("2026-12-09T10:00:00Z")
        assertEquals("just now", timeAgo(now - 30.seconds, now))
        assertEquals("25 min ago", timeAgo(now - 25.minutes, now))
        assertEquals("3 h ago", timeAgo(now - 3.hours - 10.minutes, now))
        assertEquals("1 day ago", timeAgo(now - 1.days, now))
        assertEquals("4 days ago", timeAgo(now - 4.days, now))
    }
}

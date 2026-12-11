package com.tambapps.pokemon.alakastats.infrastructure.util

import com.tambapps.pokemon.alakastats.infrastructure.service.ReplayAnalyticsService
import io.ktor.client.HttpClient
import kotlinx.coroutines.test.runTest
import kotlinx.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

class FetchErrorsTest {

    // with the actual engine of the browser, which refuses to fetch on this port
    private val service = ReplayAnalyticsService(HttpClient { fetchErrorsAsExceptions() })

    @Test
    fun anUnreachableServerIsAnErrorRatherThanACrash() = runTest {
        val error = service.fetchLog("http://localhost:1/gen9vgc-1").leftOrNull()!!

        assertEquals("localhost couldn't be reached", error.message)
        assertIs<IOException>(error.cause)
    }
}

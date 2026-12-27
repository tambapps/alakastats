package com.tambapps.pokemon.alakastats.infrastructure.showdown

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TestTimeSource

class OwnSearchTest {

    private val time = TestTimeSource()
    private val search = OwnSearch(time)

    @Test
    fun tellsTheMatchSearchedFromOneSearchedElsewhere() {
        assertFalse(search.onBattleStarted())
        search.onSearched()
        time += 300.seconds
        assertTrue(search.onBattleStarted())
        assertFalse(search.isGoingOn)
        assertFalse(search.onBattleStarted())
    }

    @Test
    fun aMatchFoundWhileCancellingIsStillTheOneSearched() {
        search.onSearched()
        search.onCancelled()
        assertFalse(search.isGoingOn)
        time += 2.seconds
        assertTrue(search.onBattleStarted())

        search.onSearched()
        search.onCancelled()
        time += 60.seconds
        assertFalse(search.onBattleStarted())
    }
}

package com.tambapps.pokemon.alakastats.infrastructure.showdown

import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeMark
import kotlin.time.TimeSource

/**
 * The search for a match made from the app, to tell it from one made elsewhere with the same account, e.g. on
 * Showdown's website: Showdown tells the app of both, and of the battles they start
 */
class OwnSearch(private val timeSource: TimeSource = TimeSource.Monotonic) {

    /** Whether a match was searched from the app, neither found nor cancelled since */
    var isGoingOn = false
        private set
    private var cancelledAt: TimeMark? = null

    fun onSearched() {
        isGoingOn = true
        cancelledAt = null
    }

    fun onCancelled() {
        if (!isGoingOn) return
        isGoingOn = false
        cancelledAt = timeSource.markNow()
    }

    /**
     * Whether the battle starting is the match searched, which then is over. Also just after having cancelled it:
     * Showdown may have found the match before it knew
     */
    fun onBattleStarted(): Boolean {
        val isOwn = isGoingOn || cancelledAt.let { it != null && it.elapsedNow() < LATE_MATCH_DELAY }
        isGoingOn = false
        cancelledAt = null
        return isOwn
    }

    private companion object {
        val LATE_MATCH_DELAY = 10.seconds
    }
}

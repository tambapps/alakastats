package com.tambapps.pokemon.alakastats.ui.model

import com.tambapps.pokemon.alakastats.domain.model.Format
import com.tambapps.pokemon.alakastats.domain.model.GameOutcome
import com.tambapps.pokemon.alakastats.domain.model.MANUAL_REFERENCE_PREFIX
import com.tambapps.pokemon.alakastats.domain.model.Player
import com.tambapps.pokemon.alakastats.domain.model.ReplayAnalytics
import com.tambapps.pokemon.alakastats.domain.model.TeamPreview
import com.tambapps.pokemon.alakastats.domain.model.Teamlytics
import com.tambapps.pokemon.alakastats.domain.model.TeamlyticsData
import com.tambapps.pokemon.alakastats.domain.model.UserName
import com.tambapps.pokemon.alakastats.domain.model.withContext
import com.tambapps.pokemon.pokepaste.parser.PokePaste
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Instant
import kotlin.uuid.Uuid

/** The filter leaving out a team's replays with a bot */
class NoBotsFilterTest {

    private val showdownUrl = "https://replay.pokemonshowdown.com/gen9vgc-1"

    private val team = Teamlytics(
        id = Uuid.random(),
        name = "Team",
        pokePaste = PokePaste(emptyList()),
        replays = emptyList(),
        sdNames = listOf(UserName("me")),
        lastUpdatedAt = Instant.fromEpochMilliseconds(0),
        data = TeamlyticsData(emptyMap()),
        notes = null,
        matchupPlans = emptyList(),
        format = Format.NONE,
    )

    private fun replay(opponent: String, url: String? = showdownUrl, reference: String = "gen9vgc-1") = ReplayAnalytics(
        players = listOf(player("me"), player(opponent)),
        uploadTime = 0,
        format = "gen9vgc",
        rating = null,
        version = "1.0",
        winner = UserName("me"),
        url = url,
        reference = reference,
        nextBattleRef = null,
        notes = null,
    )

    private fun player(name: String) = Player(
        name = UserName(name),
        teamPreview = TeamPreview(emptyList()),
        selection = emptyList(),
        beforeElo = null,
        afterElo = null,
        terastallization = null,
        megaEvolution = null,
        ots = null,
        movesUsage = emptyMap(),
    )

    private fun ReplayFilters.keeps(replay: ReplayAnalytics) = team.withContext { matches(replay) }

    private val noBots = ReplayFilters(bots = setOf("pimplupvgc"))

    @Test
    fun theReplaysAgainstABotAreLeftOutWhateverTheWayItsNameIsWritten() {
        assertFalse(noBots.keeps(replay("PimplupVGC")))
        assertFalse(noBots.keeps(replay("Pimplup-VGC")))
        assertTrue(noBots.keeps(replay("someone")))
    }

    @Test
    fun theReplaysWithABotAreKeptWithoutTheFilter() {
        assertTrue(ReplayFilters().keeps(replay("PimplupVGC")))
        assertFalse(ReplayFilters().hasAny())
    }

    // it's on while the bots are looked for
    @Test
    fun theFilterIsOnBeforeAnyBotIsKnown() {
        val filters = ReplayFilters(bots = emptySet())
        assertTrue(filters.noBots)
        assertTrue(filters.hasAny())
        assertTrue(filters.keeps(replay("PimplupVGC")))
    }

    @Test
    fun theOtherFiltersStillApply() {
        assertTrue(noBots.copy(gameOutcome = GameOutcome.WIN).keeps(replay("someone")))
        assertFalse(noBots.copy(gameOutcome = GameOutcome.LOOSE).keeps(replay("someone")))
    }

    // e.g. read from a video of Pokémon Champions: a player there may have the name of a bot of Showdown
    @Test
    fun aReplayThatIsntOfShowdownIsKept() {
        val manual = replay("PimplupVGC", url = null, reference = "${MANUAL_REFERENCE_PREFIX}1")
        assertTrue(noBots.keeps(manual))
        assertTrue(noBots.keeps(manual.copy(url = "https://www.youtube.com/watch?v=1")))
        assertTrue(noBots.keeps(manual.copy(url = showdownUrl)))
        assertEquals(emptyList(), manual.showdownPlayers)
    }
}

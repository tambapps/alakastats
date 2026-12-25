package com.tambapps.pokemon.alakastats.ui.screen.teamlytics.tabs.usage

import com.tambapps.pokemon.PokemonName
import com.tambapps.pokemon.alakastats.domain.model.Format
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
import kotlin.test.assertNull
import kotlin.time.Instant
import kotlin.uuid.Uuid

class UsageRateTest {

    private val team = Teamlytics(
        id = Uuid.random(),
        name = "Team",
        pokePaste = PokePaste(emptyList()),
        replays = emptyList(),
        sdNames = listOf(UserName("main"), UserName("alt")),
        lastUpdatedAt = Instant.fromEpochMilliseconds(0),
        data = TeamlyticsData(emptyMap()),
        notes = null,
        matchupPlans = emptyList(),
        format = Format.NONE,
    )

    private val withCharizard = listOf("pawmot", "whimsicott", "incineroar", "charizard")
    private val withoutCharizard = listOf("pawmot", "whimsicott", "incineroar", "metagross")

    @Test
    fun incompleteGamesAreIgnored() {
        val replays = listOf(
            replay(withCharizard),
            replay(withoutCharizard),
            replay(listOf("pawmot", "whimsicott")),
            // even when the Pokémon was seen in it
            replay(listOf("charizard", "whimsicott", "pawmot")),
        )
        assertEquals(UsageRate(broughtCount = 1, gameCount = 2, ignoredCount = 2), rate(replays, "charizard"))
        assertEquals(50, rate(replays, "charizard")?.percentage)
        assertEquals(100, rate(replays, "pawmot")?.percentage)
    }

    @Test
    fun allGamesCountWithoutAnyCompleteOne() {
        val replays = listOf(replay(listOf("pawmot", "charizard")), replay(listOf("pawmot", "whimsicott")))
        assertEquals(UsageRate(broughtCount = 1, gameCount = 2, ignoredCount = 0), rate(replays, "charizard"))
    }

    @Test
    fun gamesOutOfTheStatsDoNotLowerTheUsage() {
        val replays = listOf(
            replay(withCharizard),
            replay(withoutCharizard, opponent = "alt"),
            replay(withoutCharizard, winner = null),
        )
        assertEquals(UsageRate(broughtCount = 1, gameCount = 1, ignoredCount = 0), rate(replays, "charizard"))
        assertNull(rate(replays.drop(1), "charizard"))
    }

    @Test
    fun thePickCountIsTheReplaysOrFour() {
        val three = listOf("pawmot", "whimsicott", "charizard")
        assertEquals(0, rate(listOf(replay(three, pickCount = 3)), "charizard")?.ignoredCount)
        val replays = listOf(replay(three, pickCount = null), replay(withoutCharizard, pickCount = null))
        assertEquals(UsageRate(broughtCount = 0, gameCount = 1, ignoredCount = 1), rate(replays, "charizard"))
    }

    @Test
    fun aMegaIsItsBaseForm() {
        assertEquals(100, rate(listOf(replay(withCharizard)), "charizard-mega-y")?.percentage)
    }

    private fun rate(replays: List<ReplayAnalytics>, pokemon: String) =
        team.withContext { computeUsageRate(replays, PokemonName(pokemon)) }

    private fun replay(
        selection: List<String>,
        opponent: String = "stranger",
        winner: String? = "main",
        pickCount: Int? = 4,
    ) = ReplayAnalytics(
        players = listOf(player("main", selection), player(opponent, emptyList())),
        uploadTime = 0,
        format = "gen9vgc",
        rating = null,
        version = "1",
        winner = winner?.let(::UserName),
        url = null,
        reference = "ref",
        nextBattleRef = null,
        notes = null,
        pickCount = pickCount,
    )

    private fun player(name: String, selection: List<String>) = Player(
        name = UserName(name),
        teamPreview = TeamPreview(emptyList()),
        selection = selection.map(::PokemonName),
        beforeElo = null,
        afterElo = null,
        terastallization = null,
        megaEvolution = null,
        ots = null,
        movesUsage = emptyMap(),
    )
}

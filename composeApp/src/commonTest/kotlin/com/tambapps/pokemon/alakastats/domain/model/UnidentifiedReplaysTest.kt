package com.tambapps.pokemon.alakastats.domain.model

import com.tambapps.pokemon.PokemonName
import com.tambapps.pokemon.pokepaste.parser.PokePaste
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Instant
import kotlin.uuid.Uuid

class UnidentifiedReplaysTest {

    private fun team(replays: List<ReplayAnalytics> = emptyList()) = Teamlytics(
        id = Uuid.random(),
        name = "Team",
        pokePaste = PokePaste(emptyList()),
        replays = replays,
        sdNames = listOf(UserName("main"), UserName("alt")),
        lastUpdatedAt = Instant.fromEpochMilliseconds(0),
        data = TeamlyticsData(emptyMap()),
        notes = null,
        matchupPlans = emptyList(),
        format = Format.NONE,
    )

    @Test
    fun replayWithoutAnySdNameIsUnidentified() {
        val team = team()
        assertTrue(team.isUnidentified(replay("stranger", "other")))
        assertFalse(team.isUnidentified(replay("main", "stranger")))
        assertFalse(team.isUnidentified(replay("stranger", "alt")))
    }

    @Test
    fun internalMatchIsIdentified() {
        assertFalse(team().isUnidentified(replay("main", "alt")))
    }

    @Test
    fun identificationIgnoresTheCase() {
        assertFalse(team().isUnidentified(replay("stranger", "ALT")))
    }

    @Test
    fun manualReplayIsAlwaysIdentified() {
        // its player 1 was named with an sdName removed since
        val replay = replay("old-name", "opponent", winner = "old-name", manual = true)
        val team = team(listOf(replay))
        assertFalse(team.isUnidentified(replay))
        assertFalse(team.isInternalMatch(replay))
        assertEquals("old-name", team.getYouPlayer(replay).name.value)
        assertEquals("opponent", team.getOpponentPlayer(replay).name.value)
        assertEquals(GameOutcome.WIN, team.getGameOutcome(replay))
        assertEquals(GameOutcome.LOOSE, team.getGameOutcome(replay.copy(winner = UserName("opponent"))))
        assertEquals(100, computeWinRatePercentage(team.sdNames, team.replays))
        assertTrue(team.unidentifiedReplays.isEmpty())
    }

    @Test
    fun unidentifiedReplaysAreListed() {
        val unidentified = replay("stranger", "other")
        val team = team(listOf(replay("main", "stranger"), unidentified, replay("main", "alt")))
        assertEquals(listOf(unidentified), team.unidentifiedReplays)
    }

    @Test
    fun unidentifiedPlayerNamesAreTheMostFrequentFirst() {
        val team = team(
            listOf(
                replay("newalt", "stranger"),
                replay("other", "NewAlt"),
                replay("main", "ignored"),
                replay("another", "newalt"),
            )
        )
        assertEquals(
            listOf(
                UnidentifiedPlayerName(UserName("newalt"), 3),
                UnidentifiedPlayerName(UserName("another"), 1),
                UnidentifiedPlayerName(UserName("other"), 1),
                UnidentifiedPlayerName(UserName("stranger"), 1),
            ),
            team.unidentifiedPlayerNames(),
        )
    }

    @Test
    fun aPlayerAgainstThemselfCountsOnce() {
        val team = team(listOf(replay("same", "SAME")))
        assertEquals(listOf(UnidentifiedPlayerName(UserName("same"), 1)), team.unidentifiedPlayerNames())
    }

    private fun replay(player1: String, player2: String, winner: String? = null, manual: Boolean = false) = ReplayAnalytics(
        players = listOf(player(player1), player(player2)),
        uploadTime = 0,
        format = "gen9vgc",
        rating = null,
        version = "1",
        winner = winner?.let(::UserName),
        url = null,
        reference = (if (manual) MANUAL_REFERENCE_PREFIX else "") + "$player1-$player2",
        nextBattleRef = null,
        notes = null,
    )

    private fun player(name: String) = Player(
        name = UserName(name),
        teamPreview = TeamPreview(emptyList()),
        selection = listOf(PokemonName("pikachu")),
        beforeElo = null,
        afterElo = null,
        terastallization = null,
        megaEvolution = null,
        ots = null,
        movesUsage = emptyMap(),
    )
}

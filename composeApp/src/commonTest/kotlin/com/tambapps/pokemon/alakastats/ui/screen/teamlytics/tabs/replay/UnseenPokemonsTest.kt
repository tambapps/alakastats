package com.tambapps.pokemon.alakastats.ui.screen.teamlytics.tabs.replay

import com.tambapps.pokemon.PokemonName
import com.tambapps.pokemon.alakastats.domain.model.BroughtTeam
import com.tambapps.pokemon.alakastats.domain.model.Format
import com.tambapps.pokemon.alakastats.domain.model.GameOutcome
import com.tambapps.pokemon.alakastats.domain.model.MANUAL_REFERENCE_PREFIX
import com.tambapps.pokemon.alakastats.domain.model.Player
import com.tambapps.pokemon.alakastats.domain.model.ReplayAnalytics
import com.tambapps.pokemon.alakastats.domain.model.TeamPreview
import com.tambapps.pokemon.alakastats.domain.model.TeamPreviewPokemon
import com.tambapps.pokemon.alakastats.domain.model.Teamlytics
import com.tambapps.pokemon.alakastats.domain.model.TeamlyticsData
import com.tambapps.pokemon.alakastats.domain.model.UserName
import com.tambapps.pokemon.alakastats.domain.model.canEditUnseen
import com.tambapps.pokemon.alakastats.domain.model.missingCountOf
import com.tambapps.pokemon.alakastats.domain.model.unseenCandidates
import com.tambapps.pokemon.alakastats.domain.model.withContext
import com.tambapps.pokemon.alakastats.domain.model.withUnseenOf
import com.tambapps.pokemon.alakastats.domain.model.withYourUnseen
import com.tambapps.pokemon.alakastats.domain.transformer.toDomain
import com.tambapps.pokemon.alakastats.domain.transformer.toEntity
import com.tambapps.pokemon.alakastats.infrastructure.repository.storage.entity.ReplayAnalyticsEntity
import com.tambapps.pokemon.alakastats.ui.model.PokemonFilter
import com.tambapps.pokemon.alakastats.ui.model.ReplayFilters
import com.tambapps.pokemon.alakastats.ui.screen.teamlytics.tabs.usage.computeUsageRate
import com.tambapps.pokemon.pokepaste.parser.PokePaste
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Instant
import kotlin.uuid.Uuid

class UnseenPokemonsTest {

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

    private val preview = names("pawmot", "whimsicott", "incineroar", "charizard", "metagross", "garchomp")
    private val incomplete = replay(seen = names("pawmot", "whimsicott"))

    @Test
    fun theCandidatesAreTheTeamsPokemonNotSeen() {
        assertEquals(names("incineroar", "charizard", "metagross", "garchomp"), team.unseenCandidates(incomplete))
        assertEquals(2, incomplete.missingCountOf(incomplete.player1))
    }

    @Test
    fun onlyAnIncompleteReplayOfTheTeamsCanBeEdited() {
        assertTrue(team.canEditUnseen(incomplete))
        assertFalse(team.canEditUnseen(replay(seen = preview.take(4))))
        assertFalse(team.canEditUnseen(replay(you = "someone")))
        assertFalse(team.canEditUnseen(replay(opponent = "alt")))
        assertFalse(team.canEditUnseen(incomplete.copy(reference = MANUAL_REFERENCE_PREFIX + "1")))
        // to change what was told
        assertTrue(team.canEditUnseen(team.withYourUnseen(incomplete, names("incineroar", "charizard"))))
    }

    @Test
    fun theUnseenAreTheTeamsPlayers() {
        val asPlayer2 = incomplete.copy(players = incomplete.players.reversed())
        val edited = team.withYourUnseen(asPlayer2, names("charizard"))
        assertEquals(names("charizard"), edited.player2.unseen)
        assertEquals(emptyList(), edited.player1.unseen)
    }

    @Test
    fun theUnseenCompleteTheGameInTheUsageButWereNotPlayed() {
        val edited = team.withYourUnseen(incomplete, names("incineroar", "charizard"))
        val replays = listOf(edited, replay(seen = names("pawmot", "whimsicott", "metagross", "garchomp")))
        val rate = team.withContext { computeUsageRate(replays, PokemonName("charizard")) }
        assertEquals(50, rate?.percentage)
        assertEquals(2, rate?.gameCount)
        assertFalse(edited.player1.hasSelected(PokemonName("charizard")))
        assertEquals(names("pawmot", "whimsicott"), edited.player1.lead)
    }

    @Test
    fun theSelectionFilterFindsTheUnseen() {
        val edited = team.withYourUnseen(incomplete, names("charizard"))
        fun matches(asLead: Boolean) = ReplayFilters(yourSelection = listOf(PokemonFilter(PokemonName("charizard"), asLead)))
            .matches(edited.player2, edited.player1, GameOutcome.WIN)
        assertTrue(matches(asLead = false))
        assertFalse(matches(asLead = true))
    }

    @Test
    fun reloadingKeepsTheUnseenExceptTheOnesSeen() {
        val edited = team.withYourUnseen(incomplete, names("incineroar", "charizard"))
        assertEquals(names("incineroar", "charizard"), incomplete.completedWith(edited).player1.unseen)
        val reloaded = replay(seen = names("pawmot", "whimsicott", "charizard"))
        assertEquals(names("incineroar"), reloaded.completedWith(edited).player1.unseen)
    }

    @Test
    fun aGamePlayedFromTheAppIsCompleted() {
        // as Showdown names them, the leads first
        val brought = BroughtTeam(UserName("Main"), names("Whimsicott", "Pawmot", "Charizard", "Garchomp"))
        val completed = incomplete.withUnseenOf(brought)
        assertEquals(names("charizard", "garchomp"), completed.player1.unseen)
        assertEquals(emptyList(), completed.player2.unseen)
        assertEquals(0, completed.missingCountOf(completed.player1))
        // the same as the ones the dialog has picked
        assertEquals(names("charizard", "garchomp"), UnseenEdition.of(team, completed).unseen)
    }

    @Test
    fun aTeamThatIsNotTheReplaysIsIgnored() {
        val pokemons = names("Whimsicott", "Pawmot", "Charizard", "Garchomp")
        assertEquals(incomplete, incomplete.withUnseenOf(BroughtTeam(UserName("someone"), pokemons)))
        // the whole team rather than the Pokémon brought
        assertEquals(incomplete, incomplete.withUnseenOf(BroughtTeam(UserName("main"), preview)))
        val complete = replay(seen = pokemons)
        assertEquals(complete, complete.withUnseenOf(BroughtTeam(UserName("main"), pokemons)))
    }

    @Test
    fun theUnseenAreStoredAndTheReplaysWithoutThemStillRead() {
        val edited = team.withYourUnseen(incomplete, names("charizard"))
        val serializer = ReplayAnalyticsEntity.serializer()
        val json = Json.encodeToString(serializer, edited.toEntity())
        assertEquals(edited, Json.decodeFromString(serializer, json).toDomain())
        // not written when empty, for the sync not to see every replay as changed
        val withoutUnseen = Json.encodeToString(serializer, incomplete.toEntity())
        assertFalse("unseen" in withoutUnseen)
        assertEquals(incomplete, Json.decodeFromString(serializer, withoutUnseen).toDomain())
    }

    @Test
    fun noMorePokemonThanBroughtCanBePicked() {
        val (incineroar, charizard, metagross) = names("incineroar", "charizard", "metagross")
        val edition = UnseenEdition.of(team, incomplete).toggle(incineroar).toggle(charizard)
        assertEquals(listOf(incineroar, charizard), edition.unseen)
        assertFalse(edition.canToggle(metagross))
        assertEquals(edition, edition.toggle(metagross))
        assertEquals(listOf(charizard, metagross), edition.toggle(incineroar).toggle(metagross).unseen)
    }

    private fun names(vararg names: String) = names.map(::PokemonName)

    private fun replay(
        seen: List<PokemonName> = names("pawmot", "whimsicott"),
        you: String = "main",
        opponent: String = "stranger",
    ) = ReplayAnalytics(
        players = listOf(player(you, seen), player(opponent, seen)),
        uploadTime = 0,
        format = "gen9vgc",
        rating = null,
        version = "1",
        winner = UserName(you),
        url = null,
        reference = "ref",
        nextBattleRef = null,
        notes = null,
        pickCount = 4,
    )

    private fun player(name: String, seen: List<PokemonName>) = Player(
        name = UserName(name),
        teamPreview = TeamPreview(preview.map { TeamPreviewPokemon(it, 50) }),
        selection = seen,
        beforeElo = null,
        afterElo = null,
        terastallization = null,
        megaEvolution = null,
        ots = null,
        movesUsage = emptyMap(),
    )
}

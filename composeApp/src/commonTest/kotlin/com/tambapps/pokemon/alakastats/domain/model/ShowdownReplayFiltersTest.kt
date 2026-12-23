package com.tambapps.pokemon.alakastats.domain.model

import com.tambapps.pokemon.ItemName
import com.tambapps.pokemon.PokemonName
import com.tambapps.pokemon.alakastats.ui.model.PokemonFilter
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ShowdownReplayFiltersTest {

    private fun player(name: String, team: List<String>, brought: List<String>) = ShowdownReplayPlayer(
        name = UserName(name),
        team = team.map(::PokemonName),
        items = emptyList(),
        brought = brought.map(::PokemonName),
        beforeElo = null,
        afterElo = null,
    )

    private val replay = ShowdownReplaySummary(
        id = "gen9championsvgc2026regmc-1",
        formatId = "gen9championsvgc2026regmc",
        uploadTime = 0,
        rating = 1500,
        winner = UserName("Alaka"),
        players = listOf(
            player("Alaka", listOf("whimsicott", "incineroar", "garchomp", "sneasler", "kingambit", "basculegion"), listOf("whimsicott", "garchomp", "incineroar")),
            player("Opponent", listOf("pelipper", "archaludon", "amoonguss", "dragonite", "sinistcha", "ursaluna"), listOf("pelipper", "archaludon")),
        ),
        bestOf = null,
    )

    private fun names(vararg names: String) = names.map(::PokemonName)

    private fun brought(vararg names: String) = names.map { PokemonFilter(PokemonName(it), asLead = false) }

    @Test
    fun theBroughtPokemonsHaveTheItemOfTheirTeamsOne() {
        val player = ShowdownReplayPlayer(
            name = UserName("Alaka"),
            team = names("charizard", "whimsicott", "garchomp"),
            items = listOf(com.tambapps.pokemon.ItemName("charizardite-y"), null, com.tambapps.pokemon.ItemName("focus-sash")),
            brought = names("garchomp", "charizard", "whimsicott"),
            beforeElo = null,
            afterElo = null,
        )
        assertEquals(listOf("focus-sash", "charizardite-y", null), player.broughtItems.map { it?.value })
    }

    @Test
    fun noFilterKeepsEverything() {
        assertTrue(ShowdownReplayFilters().matches(replay))
        assertTrue(ShowdownReplayFilters().isEmpty)
    }

    @Test
    fun aPokemonInATeamIsLookedForInBothTeams() {
        assertTrue(ShowdownReplayFilters(teamPokemons = names("whimsicott")).matches(replay))
        assertTrue(ShowdownReplayFilters(teamPokemons = names("amoonguss")).matches(replay))
        assertFalse(ShowdownReplayFilters(teamPokemons = names("rillaboom")).matches(replay))
    }

    // Ursaluna-Bloodmoon, Rotom-Wash or Indeedee-F aren't the Pokémon of their species' other forms
    @Test
    fun aFormIsADifferentPokemon() {
        assertTrue(ShowdownReplayFilters(teamPokemons = names("ursaluna")).matches(replay))
        assertFalse(ShowdownReplayFilters(teamPokemons = names("ursaluna-bloodmoon")).matches(replay))
        assertFalse(ShowdownReplayFilters(teamPokemons = names("basculegion-f")).matches(replay))
        assertFalse(ShowdownReplayFilters(broughtPokemons = brought("garchomp-mega")).matches(replay))
    }

    @Test
    fun ursalunaBloodmoonIsOnlyFoundByItself() {
        val bloodmoon = replay.copy(
            players = listOf(player("Alaka", listOf("ursaluna-bloodmoon", "incineroar"), listOf("ursaluna-bloodmoon", "incineroar"))),
        )
        assertTrue(ShowdownReplayFilters(teamPokemons = names("ursaluna-bloodmoon"), broughtPokemons = brought("ursaluna-bloodmoon")).matches(bloodmoon))
        assertFalse(ShowdownReplayFilters(teamPokemons = names("ursaluna")).matches(bloodmoon))
        assertFalse(ShowdownReplayFilters(broughtPokemons = brought("ursaluna")).matches(bloodmoon))
    }

    private val formsReplay = replay.copy(
        players = listOf(
            player("Alaka", listOf("rotom-wash", "gourgeist", "sinistcha-masterpiece", "tauros-paldea-aqua"), listOf("rotom-wash", "gourgeist-large", "sinistcha-masterpiece")),
        ),
    )

    @Test
    fun aFormHiddenAtTeamPreviewIsInTheTeamButTheSelectionTellsIt() {
        assertTrue(ShowdownReplayFilters(teamPokemons = names("gourgeist-small")).matches(formsReplay))
        assertTrue(ShowdownReplayFilters(broughtPokemons = brought("gourgeist-large")).matches(formsReplay))
        assertFalse(ShowdownReplayFilters(broughtPokemons = brought("gourgeist-small")).matches(formsReplay))
    }

    @Test
    fun aCosmeticFormIsThePokemonButNotAnotherForm() {
        assertTrue(ShowdownReplayFilters(teamPokemons = names("sinistcha"), broughtPokemons = brought("sinistcha")).matches(formsReplay))
        assertFalse(ShowdownReplayFilters(teamPokemons = names("rotom-heat")).matches(formsReplay))
        assertFalse(ShowdownReplayFilters(teamPokemons = names("tauros")).matches(formsReplay))
        assertFalse(ShowdownReplayFilters(teamPokemons = names("tauros-paldea-blaze")).matches(formsReplay))
    }

    private fun megaReplay(team: List<String>, items: List<String?>, brought: List<String>) = replay.copy(
        players = listOf(
            ShowdownReplayPlayer(
                name = UserName("Alaka"),
                team = team.map(::PokemonName),
                items = items.map { it?.let(::ItemName) },
                brought = brought.map(::PokemonName),
                beforeElo = null,
                afterElo = null,
            ),
        ),
    )

    // the Mega Stone held tells the Mega, not the species
    @Test
    fun aMegaIsTheOneOfItsMegaStone() {
        val charizardY = megaReplay(listOf("charizard", "incineroar"), listOf("charizardite-y", null), listOf("charizard", "incineroar"))
        assertTrue(ShowdownReplayFilters(teamPokemons = names("charizard-mega-y")).matches(charizardY))
        assertFalse(ShowdownReplayFilters(teamPokemons = names("charizard-mega-x")).matches(charizardY))
        assertTrue(ShowdownReplayFilters(broughtPokemons = listOf(PokemonFilter(PokemonName("charizard-mega-y"), asLead = true))).matches(charizardY))
        assertFalse(ShowdownReplayFilters(broughtPokemons = brought("charizard-mega-x")).matches(charizardY))
        // its item unknown, nothing tells it was the Mega
        val unknownItem = megaReplay(listOf("charizard", "incineroar"), listOf(null, null), listOf("charizard"))
        assertFalse(ShowdownReplayFilters(teamPokemons = names("charizard-mega-y")).matches(unknownItem))
    }

    @Test
    fun meowsticsMegaIsTheOneOfItsGender() {
        val female = megaReplay(listOf("meowstic-f", "incineroar"), listOf("meowsticite", null), listOf("meowstic-f"))
        assertTrue(ShowdownReplayFilters(teamPokemons = names("meowstic-f-mega"), broughtPokemons = brought("meowstic-f-mega")).matches(female))
        assertFalse(ShowdownReplayFilters(teamPokemons = names("meowstic-m-mega")).matches(female))
    }

    @Test
    fun aPokemonBroughtMustHaveGoneOnTheField() {
        assertTrue(ShowdownReplayFilters(broughtPokemons = brought("garchomp")).matches(replay))
        // in the team, but not brought
        assertFalse(ShowdownReplayFilters(broughtPokemons = brought("kingambit")).matches(replay))
    }

    @Test
    fun thePokemonsMustAllBeOnTheSamePlayersSide() {
        assertTrue(ShowdownReplayFilters(teamPokemons = names("whimsicott", "incineroar")).matches(replay))
        assertFalse(ShowdownReplayFilters(teamPokemons = names("whimsicott", "pelipper")).matches(replay))
        assertFalse(ShowdownReplayFilters(teamPokemons = names("whimsicott"), broughtPokemons = brought("pelipper")).matches(replay))
    }

    @Test
    fun aUserNameIsAPartOfAPlayersNameWhateverItsCase() {
        assertTrue(ShowdownReplayFilters(userName = "alak").matches(replay))
        assertTrue(ShowdownReplayFilters(userName = " OPPO ").matches(replay))
        assertFalse(ShowdownReplayFilters(userName = "someone").matches(replay))
    }

    @Test
    fun aUserNameAndPokemonsMustBeTheSamePlayers() {
        assertTrue(ShowdownReplayFilters(userName = "alaka", teamPokemons = names("whimsicott")).matches(replay))
        assertFalse(ShowdownReplayFilters(userName = "opponent", teamPokemons = names("whimsicott")).matches(replay))
    }

    @Test
    fun aPokemonAsLeadMustBeAmongTheFirstTwoBrought() {
        assertTrue(ShowdownReplayFilters(broughtPokemons = listOf(PokemonFilter(PokemonName("garchomp"), asLead = true))).matches(replay))
        // brought third
        assertFalse(ShowdownReplayFilters(broughtPokemons = listOf(PokemonFilter(PokemonName("incineroar"), asLead = true))).matches(replay))
        assertTrue(ShowdownReplayFilters(broughtPokemons = listOf(PokemonFilter(PokemonName("incineroar"), asLead = false))).matches(replay))
    }

    @Test
    fun aWinLooksForThePokemonsOnTheWinnersSide() {
        assertTrue(ShowdownReplayFilters(teamPokemons = names("whimsicott"), gameOutcome = GameOutcome.WIN).matches(replay))
        assertFalse(ShowdownReplayFilters(teamPokemons = names("pelipper"), gameOutcome = GameOutcome.WIN).matches(replay))
        assertFalse(ShowdownReplayFilters(gameOutcome = GameOutcome.WIN).matches(replay.copy(winner = null)))
        assertFalse(ShowdownReplayFilters(gameOutcome = GameOutcome.WIN).isEmpty)
    }

    @Test
    fun aLossLooksForThePokemonsOnTheLosersSide() {
        assertTrue(ShowdownReplayFilters(teamPokemons = names("pelipper"), gameOutcome = GameOutcome.LOOSE).matches(replay))
        assertFalse(ShowdownReplayFilters(teamPokemons = names("whimsicott"), gameOutcome = GameOutcome.LOOSE).matches(replay))
        assertTrue(ShowdownReplayFilters(userName = "opponent", gameOutcome = GameOutcome.LOOSE).matches(replay))
        assertFalse(ShowdownReplayFilters(userName = "alaka", gameOutcome = GameOutcome.LOOSE).matches(replay))
        // no loser without a winner
        assertFalse(ShowdownReplayFilters(gameOutcome = GameOutcome.LOOSE).matches(replay.copy(winner = null)))
        assertFalse(ShowdownReplayFilters(gameOutcome = GameOutcome.LOOSE).isEmpty)
    }

    @Test
    fun anUnknownOutcomeFiltersNothing() {
        assertTrue(ShowdownReplayFilters(gameOutcome = GameOutcome.UNKNOWN).isEmpty)
        assertTrue(ShowdownReplayFilters(gameOutcome = GameOutcome.UNKNOWN).matches(replay.copy(winner = null)))
    }

    @Test
    fun theReplaysWithABotAreLeftOutWhicheverPlayerItIs() {
        val noBots = ShowdownReplayFilters(noBots = true)
        assertFalse(noBots.isEmpty)
        assertTrue(noBots.matches(replay, bots = setOf("someone")))
        assertFalse(noBots.matches(replay, bots = setOf("opponent")))
        // the other criteria being about the other player
        assertFalse(noBots.copy(userName = "alaka", gameOutcome = GameOutcome.WIN).matches(replay, bots = setOf("opponent")))
        assertTrue(ShowdownReplayFilters().matches(replay, bots = setOf("opponent")))
        // a name is written in several ways, its id being the same
        val bot = replay.copy(players = listOf(player("Pimplup-VGC", listOf("pelipper"), listOf("pelipper"))))
        assertFalse(noBots.matches(bot, bots = setOf("pimplupvgc")))
    }

    @Test
    fun aMinimumRatingLeavesOutTheLowerAndTheUnratedReplays() {
        assertTrue(ShowdownReplayFilters(minRating = 1500).matches(replay))
        assertFalse(ShowdownReplayFilters(minRating = 1501).matches(replay))
        assertFalse(ShowdownReplayFilters(minRating = 1000).matches(replay.copy(rating = null)))
    }
}

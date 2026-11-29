package com.tambapps.pokemon.alakastats.ui.model

import com.tambapps.pokemon.AbilityName
import com.tambapps.pokemon.ItemName
import com.tambapps.pokemon.PokemonName
import com.tambapps.pokemon.alakastats.domain.model.GameOutcome
import com.tambapps.pokemon.alakastats.domain.model.MegaEvolution
import com.tambapps.pokemon.alakastats.domain.model.OpenTeamSheet
import com.tambapps.pokemon.alakastats.domain.model.OtsPokemon
import com.tambapps.pokemon.alakastats.domain.model.Player
import com.tambapps.pokemon.alakastats.domain.model.TeamPreview
import com.tambapps.pokemon.alakastats.domain.model.TeamPreviewPokemon
import com.tambapps.pokemon.alakastats.domain.model.UserName
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** The Pokémon filters of the replays, a Mega's in particular */
class ReplayFiltersTest {

    private val charizard = PokemonName("Charizard")
    private val incineroar = PokemonName("Incineroar")
    private val megaCharizardY = PokemonName("charizard-mega-y")
    private val megaCharizardX = PokemonName("charizard-mega-x")
    private val me = player("me", selection = listOf(incineroar))

    /**
     * An opponent with Charizard and Incineroar in its team preview
     *
     * @param otsCharizardItem Charizard's item in the OTS, no OTS (CTS) when null
     * @param megaStone the Mega Stone Charizard Mega Evolved with, null for none
     */
    private fun opponent(
        selection: List<PokemonName> = listOf(charizard, incineroar),
        otsCharizardItem: String? = null,
        megaStone: String? = null,
    ) = player(
        "opponent",
        selection = selection,
        ots = otsCharizardItem?.let {
            OpenTeamSheet(listOf(otsPokemon(charizard, it), otsPokemon(incineroar, "Sitrus Berry")))
        },
        megaEvolution = megaStone?.let { MegaEvolution(charizard, ItemName(it)) },
    )

    private fun player(
        name: String,
        selection: List<PokemonName>,
        ots: OpenTeamSheet? = null,
        megaEvolution: MegaEvolution? = null,
    ) = Player(
        name = UserName(name),
        teamPreview = TeamPreview(listOf(charizard, incineroar).map { TeamPreviewPokemon(it, 50) }),
        selection = selection,
        beforeElo = null,
        afterElo = null,
        terastallization = null,
        megaEvolution = megaEvolution,
        ots = ots,
        movesUsage = emptyMap(),
    )

    private fun otsPokemon(name: PokemonName, item: String) =
        OtsPokemon(name, ItemName(item), AbilityName("Blaze"), emptyList(), 50, null, null)

    private fun ReplayFilters.matches(opponent: Player) = matches(opponent, me, GameOutcome.WIN)

    private fun team(name: PokemonName, asLead: Boolean = false) =
        ReplayFilters(opponentTeam = listOf(PokemonFilter(name, asLead)))

    private fun selection(name: PokemonName, asLead: Boolean = false) =
        ReplayFilters(opponentSelection = listOf(PokemonFilter(name, asLead)))

    @Test
    fun aPokemonThatIsntAMegaIsFilteredAsBefore() {
        assertTrue(team(charizard).matches(opponent()))
        assertTrue(selection(charizard).matches(opponent()))
        assertFalse(selection(charizard).matches(opponent(selection = listOf(incineroar))))
    }

    // the Mega isn't in the team preview, but its base form
    @Test
    fun withOtsAMegaIsInTheTeamWhenItsMegaStoneIsHeld() {
        assertTrue(team(megaCharizardY).matches(opponent(otsCharizardItem = "Charizardite Y")))
        // the other Mega of the Pokémon
        assertFalse(team(megaCharizardX).matches(opponent(otsCharizardItem = "Charizardite Y")))
        assertFalse(team(megaCharizardY).matches(opponent(otsCharizardItem = "Heavy-Duty Boots")))
    }

    // the OTS tells the items: whether the Pokémon was played doesn't matter
    @Test
    fun withOtsAMegaIsInTheTeamEvenIfItWasntPlayed() {
        assertTrue(team(megaCharizardY).matches(opponent(selection = listOf(incineroar), otsCharizardItem = "Charizardite Y")))
    }

    // the items aren't known: only a Mega Evolution tells
    @Test
    fun withoutOtsAMegaIsInTheTeamWhenThePokemonMegaEvolvedIntoIt() {
        assertTrue(team(megaCharizardY).matches(opponent(megaStone = "Charizardite Y")))
        assertFalse(team(megaCharizardX).matches(opponent(megaStone = "Charizardite Y")))
        assertFalse(team(megaCharizardY).matches(opponent()))
    }

    @Test
    fun aMegaIsSelectedWhenThePokemonWasPlayedAndMegaEvolvedIntoIt() {
        assertTrue(selection(megaCharizardY).matches(opponent(megaStone = "Charizardite Y")))
        assertTrue(selection(megaCharizardY).matches(opponent(otsCharizardItem = "Charizardite Y", megaStone = "Charizardite Y")))
        // played, but not Mega Evolved, even holding its Mega Stone
        assertFalse(selection(megaCharizardY).matches(opponent(otsCharizardItem = "Charizardite Y")))
        // Mega Evolved into the other Mega
        assertFalse(selection(megaCharizardX).matches(opponent(megaStone = "Charizardite Y")))
    }

    // its base form is the one sent in
    @Test
    fun aMegaLeadsAsItsBaseForm() {
        val leading = opponent(selection = listOf(charizard, incineroar), megaStone = "Charizardite Y")
        assertTrue(selection(megaCharizardY, asLead = true).matches(leading))
        val notLeading = opponent(selection = listOf(incineroar, PokemonName("Garchomp"), charizard), megaStone = "Charizardite Y")
        assertFalse(selection(megaCharizardY, asLead = true).matches(notLeading))
        assertTrue(selection(megaCharizardY).matches(notLeading))
    }

    @Test
    fun yourSelectionsMegaIsFilteredTheSameWay() {
        val filters = ReplayFilters(yourSelection = listOf(PokemonFilter(megaCharizardY, asLead = false)))
        val you = opponent(megaStone = "Charizardite Y")
        assertTrue(filters.matches(opponent(), you, GameOutcome.WIN))
        assertFalse(filters.matches(opponent(), opponent(), GameOutcome.WIN))
    }
}

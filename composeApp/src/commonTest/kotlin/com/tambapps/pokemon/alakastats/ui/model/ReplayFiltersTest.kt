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
        team: List<PokemonName> = listOf(charizard, incineroar),
    ) = Player(
        name = UserName(name),
        teamPreview = TeamPreview(team.map { TeamPreviewPokemon(it, 50) }),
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

    // Showdown hides Gourgeist's size at team preview (Gourgeist-*, read as gourgeist), but shows it once sent in
    private val formsOpponent = player(
        "opponent",
        team = listOf("rotom-wash", "gourgeist", "vivillon-polar", "alcremie-ruby-cream").map(::PokemonName),
        selection = listOf("rotom-wash", "gourgeist-large", "alcremie-ruby-cream").map(::PokemonName),
    )

    @Test
    fun aFormIsADifferentPokemonInTheTeam() {
        assertTrue(team(PokemonName("rotom-wash")).matches(formsOpponent))
        assertFalse(team(PokemonName("rotom-heat")).matches(formsOpponent))
        assertFalse(team(PokemonName("rotom")).matches(formsOpponent))
    }

    @Test
    fun ursalunaAndUrsalunaBloodmoonAreDifferentPokemon() {
        val bloodmoon = PokemonName("ursaluna-bloodmoon")
        val ursaluna = PokemonName("ursaluna")
        val withBloodmoon = player("opponent", team = listOf(bloodmoon, incineroar), selection = listOf(bloodmoon, incineroar))
        val withUrsaluna = player("opponent", team = listOf(ursaluna, incineroar), selection = listOf(ursaluna, incineroar))
        assertTrue(team(bloodmoon).matches(withBloodmoon))
        assertTrue(selection(bloodmoon, asLead = true).matches(withBloodmoon))
        assertFalse(team(ursaluna).matches(withBloodmoon))
        assertFalse(selection(ursaluna).matches(withBloodmoon))
        assertTrue(team(ursaluna).matches(withUrsaluna))
        assertFalse(team(bloodmoon).matches(withUrsaluna))
    }

    @Test
    fun aFormHiddenAtTeamPreviewIsInTheTeam() {
        assertTrue(team(PokemonName("gourgeist-large")).matches(formsOpponent))
        assertTrue(team(PokemonName("gourgeist-small")).matches(formsOpponent))
    }

    @Test
    fun aCosmeticFormIsThePokemon() {
        assertTrue(team(PokemonName("vivillon")).matches(formsOpponent))
        assertTrue(team(PokemonName("alcremie")).matches(formsOpponent))
        assertTrue(selection(PokemonName("alcremie")).matches(formsOpponent))
    }

    // once sent in, the form is known
    @Test
    fun theSelectionTellsTheForm() {
        assertTrue(selection(PokemonName("gourgeist-large")).matches(formsOpponent))
        assertFalse(selection(PokemonName("gourgeist-small")).matches(formsOpponent))
        assertFalse(selection(PokemonName("rotom-heat")).matches(formsOpponent))
        assertTrue(selection(PokemonName("rotom-wash"), asLead = true).matches(formsOpponent))
        assertFalse(selection(PokemonName("alcremie"), asLead = true).matches(formsOpponent))
    }

    // the legal Pokémon name Meowstic's Megas by gender, sharing Meowsticite
    @Test
    fun meowsticsMegaIsFilteredByGender() {
        val femaleMega = PokemonName("meowstic-f-mega")
        val maleMega = PokemonName("meowstic-m-mega")
        val withOts = player(
            "opponent",
            team = listOf(PokemonName("meowstic-f"), incineroar),
            selection = listOf(incineroar),
            ots = OpenTeamSheet(listOf(otsPokemon(PokemonName("meowstic-f"), "Meowsticite"))),
        )
        assertTrue(team(femaleMega).matches(withOts))
        assertFalse(team(maleMega).matches(withOts))

        val megaEvolved = player(
            "opponent",
            team = listOf(PokemonName("meowstic"), incineroar),
            selection = listOf(PokemonName("meowstic"), incineroar),
            megaEvolution = MegaEvolution(PokemonName("meowstic"), ItemName("Meowsticite")),
        )
        assertTrue(selection(maleMega).matches(megaEvolved))
        assertFalse(selection(femaleMega).matches(megaEvolved))
    }

    @Test
    fun yourSelectionsMegaIsFilteredTheSameWay() {
        val filters = ReplayFilters(yourSelection = listOf(PokemonFilter(megaCharizardY, asLead = false)))
        val you = opponent(megaStone = "Charizardite Y")
        assertTrue(filters.matches(opponent(), you, GameOutcome.WIN))
        assertFalse(filters.matches(opponent(), opponent(), GameOutcome.WIN))
    }
}

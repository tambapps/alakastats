package com.tambapps.pokemon.alakastats.ui.screen.manualreplay

import com.tambapps.pokemon.PokemonName
import com.tambapps.pokemon.alakastats.domain.model.Format
import com.tambapps.pokemon.alakastats.domain.model.GameOutcome
import com.tambapps.pokemon.alakastats.domain.model.MANUAL_OPPONENT_NAME
import com.tambapps.pokemon.alakastats.domain.model.Teamlytics
import com.tambapps.pokemon.alakastats.domain.model.getGameOutcome
import com.tambapps.pokemon.alakastats.domain.recorder.VideoBattleNames
import com.tambapps.pokemon.alakastats.domain.recorder.rankedVideoBattle
import com.tambapps.pokemon.alakastats.domain.recorder.toReplay
import com.tambapps.pokemon.alakastats.domain.recorder.videoBattle
import com.tambapps.pokemon.alakastats.domain.recorder.videoTeam
import com.tambapps.pokemon.alakastats.domain.model.TeamlyticsData
import com.tambapps.pokemon.alakastats.domain.model.UserName
import com.tambapps.pokemon.alakastats.domain.model.isShowdownReplayUrl
import com.tambapps.pokemon.alakastats.domain.model.isValidLink
import com.tambapps.pokemon.pokepaste.parser.PokePaste
import com.tambapps.pokemon.pokepaste.parser.PokepasteParser
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant
import kotlin.uuid.Uuid

class ManualReplayViewModelTest {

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

    private val video = "https://www.youtube.com/watch?v=abc"

    private val paste = """
        Incineroar @ Sitrus Berry
        Ability: Intimidate
        - Fake Out

        Garchomp @ Choice Scarf
        Ability: Rough Skin
        - Earthquake
    """.trimIndent()

    private val pokepasteParser = PokepasteParser()
    private val requestedUrls = mutableListOf<String>()
    private val httpClient = HttpClient(MockEngine { request ->
        requestedUrls.add(request.url.toString())
        if (request.url.toString() == "https://pokepast.es/abc/raw") respond(paste) else respond("", HttpStatusCode.NotFound)
    })

    private fun viewModel(canLoadPokepasteLinks: Boolean = true) =
        ManualReplayViewModel(team, null, pokepasteParser, httpClient, canLoadPokepasteLinks)

    // no mega in it: the base forms are the normalized names
    private val pasteTeam = pokepasteParser.parse(paste).pokemons.map { it.name.normalized }

    @Test
    fun linksAreShowdownOrOther() {
        assertTrue(isShowdownReplayUrl("https://replay.pokemonshowdown.com/gen9vgc-1"))
        assertFalse(isShowdownReplayUrl(video))
        assertTrue(isValidLink(video))
        assertTrue(isValidLink("https://youtu.be/abc"))
        assertFalse(isValidLink("youtube.com/watch?v=abc"))
        assertFalse(isValidLink("https://my video"))
    }

    @Test
    fun linkIsSavedAndKeptWhenEdited() {
        val creation = viewModel()
        creation.updateLink("  $video ")
        val replay = creation.buildReplayAnalytics()
        assertEquals(video, replay.url)
        assertNull(replay.showdownUrl)

        val edition = viewModel()
        edition.prepareEdition(replay)
        assertEquals(video, edition.link)
        assertEquals(video, edition.buildReplayAnalytics().url)
    }

    @Test
    fun aNewReplayHasChangesOnceSomethingIsEntered() {
        val viewModel = viewModel()
        assertFalse(viewModel.hasChanges)
        viewModel.addOpponentPokemon(PokemonName("Garchomp"))
        assertTrue(viewModel.hasChanges)
        viewModel.removeOpponentPokemon(viewModel.opponentPokemonStates.single())
        assertFalse(viewModel.hasChanges)
        viewModel.updateNotes("lost to Trick Room")
        assertTrue(viewModel.hasChanges)
    }

    @Test
    fun anEditedReplayHasNoChangesUntilOneIsMade() {
        val creation = viewModel()
        creation.addOpponentPokemon(PokemonName("Garchomp"))
        creation.updateWon(true)
        creation.updateNotes("notes")
        val replay = creation.buildReplayAnalytics()

        val edition = viewModel()
        edition.prepareEdition(replay)
        assertFalse(edition.hasChanges)
        edition.updateWon(false)
        assertTrue(edition.hasChanges)
    }

    @Test
    fun blankLinkIsNoLink() {
        val viewModel = viewModel()
        viewModel.updateLink(" ")

        assertNull(viewModel.buildReplayAnalytics().url)
    }

    @Test
    fun pastedTextFillsTheOpponentTeam() = runTest {
        val viewModel = viewModel()
        viewModel.showPokepasteDialog()
        viewModel.updatePokepasteInput(paste)

        viewModel.doLoadOpponentPokepaste()

        assertEquals(pasteTeam, viewModel.opponentPokemonStates.map { it.name })
        assertFalse(viewModel.showPokepasteDialog)
        assertTrue(requestedUrls.isEmpty())
    }

    @Test
    fun pokepasteLinkIsFetchedAndReplacesTheOpponentTeam() = runTest {
        val viewModel = viewModel()
        viewModel.addOpponentPokemon(PokemonName("Pikachu"))
        viewModel.updatePokepasteInput(" https://pokepast.es/abc ")

        viewModel.doLoadOpponentPokepaste()

        assertEquals(listOf("https://pokepast.es/abc/raw"), requestedUrls)
        assertEquals(pasteTeam, viewModel.opponentPokemonStates.map { it.name })
    }

    @Test
    fun pokepasteLinkIsRefusedWhereItCantBeLoaded() = runTest {
        val viewModel = viewModel(canLoadPokepasteLinks = false)
        viewModel.showPokepasteDialog()
        viewModel.updatePokepasteInput("https://pokepast.es/abc")

        viewModel.doLoadOpponentPokepaste()

        assertEquals("Enter the pokepaste content, not the URL", viewModel.pokepasteError)
        assertTrue(requestedUrls.isEmpty())
        assertFalse(viewModel.isLoadingPokepaste)
    }

    @Test
    fun theOpponentHasTheNameEntered() {
        val viewModel = viewModel()
        viewModel.updateOpponentName(" hyden ")
        viewModel.updateWon(false)
        val replay = viewModel.buildReplayAnalytics()
        assertEquals(UserName("hyden"), replay.player2.name)
        assertEquals(UserName("hyden"), replay.winner)
        assertEquals(GameOutcome.LOOSE, team.getGameOutcome(replay))

        // not the name of the team's player, which would make both win
        viewModel.updateOpponentName("ME")
        assertEquals(MANUAL_OPPONENT_NAME, viewModel.buildReplayAnalytics().player2.name)
    }

    @Test
    fun aReplayReadFromAVideoKeepsWhatWasReadOnIt() {
        val team = videoTeam()
        val read = videoBattle(opponentName = "hyden").toReplay(team, VideoBattleNames(), "manual_video_abc_12", 42).replay
        val viewModel = ManualReplayViewModel(team, null, pokepasteParser, httpClient)
        viewModel.prepareEdition(read)

        assertEquals("hyden", viewModel.opponentName)
        assertEquals(true, viewModel.won)
        assertFalse(viewModel.hasChanges)
        val replay = viewModel.buildReplayAnalytics()
        assertEquals(read.reference, replay.reference)
        assertEquals(read.uploadTime, replay.uploadTime)
        assertEquals(read.winner, replay.winner)
        assertEquals(read.notes, replay.notes)
        assertEquals(read.player1.selection, replay.player1.selection)
        assertEquals(read.player1.megaEvolution, replay.player1.megaEvolution)
        assertEquals(read.player1.movesUsage, replay.player1.movesUsage)
        assertEquals(read.player2.name, replay.player2.name)
        assertEquals(read.player2.selection, replay.player2.selection)
        assertEquals(read.player2.megaEvolution, replay.player2.megaEvolution)
        assertEquals(read.player2.movesUsage, replay.player2.movesUsage)
        assertEquals(read.player2.fainted, replay.player2.fainted)

        // a Pokémon no longer brought has no moves used
        viewModel.toggleSelected(viewModel.youSelection.first())
        assertNull(viewModel.buildReplayAnalytics().player1.movesUsage[PokemonName("pawmot")])
    }

    @Test
    fun aRankedReplayReadFromAVideoKeepsItsElo() {
        val team = videoTeam()
        val read = rankedVideoBattle().toReplay(team, VideoBattleNames(), "ref", 0).replay
        val viewModel = ManualReplayViewModel(team, null, pokepasteParser, httpClient)
        viewModel.prepareEdition(read)
        val replay = viewModel.buildReplayAnalytics()
        assertEquals(1875, replay.player1.beforeElo)
        assertEquals(1888, replay.player1.afterElo)
        assertEquals(1791, replay.player2.beforeElo)
        assertEquals(read.player1.standingBefore, replay.player1.standingBefore)
        assertEquals(read.player1.standingAfter, replay.player1.standingAfter)
        assertEquals(read.player2.standingBefore, replay.player2.standingBefore)
        assertEquals(read.endReason, replay.endReason)
        assertEquals(read.notes, replay.notes)
    }

    @Test
    fun aReplayWhoseWinnerIsntKnownAsksIt() {
        val team = videoTeam()
        val read = videoBattle(winner = null).toReplay(team, VideoBattleNames(), "ref", 0).replay
        val viewModel = ManualReplayViewModel(team, null, pokepasteParser, httpClient)
        viewModel.prepareEdition(read)
        assertNull(viewModel.won)
        assertEquals(ManualReplayPage.YOU, viewModel.validationError?.page)
    }

    @Test
    fun unknownPokepasteKeepsTheTeamAndTellsWhy() = runTest {
        val viewModel = viewModel()
        viewModel.showPokepasteDialog()
        viewModel.updatePokepasteInput("https://pokepast.es/unknown")

        viewModel.doLoadOpponentPokepaste()

        assertTrue(viewModel.pokepasteError!!.startsWith("Couldn't load the PokéPaste"))
        assertTrue(viewModel.showPokepasteDialog)
        assertTrue(viewModel.opponentPokemonStates.isEmpty())
    }
}

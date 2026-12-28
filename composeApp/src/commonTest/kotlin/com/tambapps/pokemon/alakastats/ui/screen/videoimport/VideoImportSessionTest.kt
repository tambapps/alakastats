package com.tambapps.pokemon.alakastats.ui.screen.videoimport

import arrow.core.Either
import arrow.core.left
import arrow.core.right
import com.tambapps.pokemon.MoveName
import com.tambapps.pokemon.PokemonName
import com.tambapps.pokemon.alakastats.domain.error.GetPokemonDataError
import com.tambapps.pokemon.alakastats.domain.error.GetTeamlyticsError
import com.tambapps.pokemon.alakastats.domain.error.TeamlyticsNotFound
import com.tambapps.pokemon.alakastats.domain.model.Pokedex
import com.tambapps.pokemon.alakastats.domain.model.Teamlytics
import com.tambapps.pokemon.alakastats.domain.model.TeamlyticsPreview
import com.tambapps.pokemon.alakastats.domain.recorder.VideoBattle
import com.tambapps.pokemon.alakastats.domain.recorder.VideoBattleEvent
import com.tambapps.pokemon.alakastats.domain.recorder.VideoBattleSide
import com.tambapps.pokemon.alakastats.domain.recorder.VideoReadProgress
import com.tambapps.pokemon.alakastats.domain.recorder.VideoUnknownNickname
import com.tambapps.pokemon.alakastats.domain.recorder.preview
import com.tambapps.pokemon.alakastats.domain.recorder.videoBattle
import com.tambapps.pokemon.alakastats.domain.recorder.videoTeam
import com.tambapps.pokemon.alakastats.domain.recorder.watchedOpponentPokemons
import com.tambapps.pokemon.alakastats.domain.recorder.watchedVideoBattle
import com.tambapps.pokemon.alakastats.domain.repository.PokedexRepository
import com.tambapps.pokemon.alakastats.domain.repository.TeamlyticsRepository
import com.tambapps.pokemon.alakastats.domain.usecase.AddReplaysToTeamUseCase
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.uuid.Uuid

class VideoImportSessionTest {

    private class MemoryRepository(vararg teams: Teamlytics) : TeamlyticsRepository {
        val teams = teams.associateBy { it.id }.toMutableMap()

        override suspend fun list() = teams.values.toList()
        override suspend fun get(id: Uuid): Either<GetTeamlyticsError, Teamlytics> =
            teams[id]?.right() ?: TeamlyticsNotFound(id).left()
        override suspend fun listPreviews(): List<TeamlyticsPreview> = teams.values.map { it.preview() }
        override suspend fun save(teamlytics: Teamlytics, base: Teamlytics?): Either<GetTeamlyticsError, Teamlytics> {
            teams[teamlytics.id] = teamlytics
            return teamlytics.right()
        }
        override suspend fun delete(teamlytics: Teamlytics) { teams.remove(teamlytics.id) }
        override suspend fun delete(id: Uuid) { teams.remove(id) }
    }

    // the ids being the names, an empty Pokédex is enough
    private val pokedexRepository = object : PokedexRepository {
        override suspend fun getPokedex(): Either<GetPokemonDataError, Pokedex> =
            Pokedex("gen9championsvgc2026regmc", emptyList(), emptyList(), emptyList(), emptyList(), emptyList()).right()
    }

    private val team = videoTeam()
    private val otherTeam = videoTeam(paste = "Garchomp @ Choice Scarf\nAbility: Rough Skin\n- Earthquake")

    // its coroutines are run by runCurrent, advanceUntilIdle leaving those of the background scope
    private fun TestScope.session(repository: MemoryRepository) =
        VideoImportSession(null, pokedexRepository, repository, AddReplaysToTeamUseCase(repository), scope = backgroundScope)

    private fun VideoImportSession.read(vararg battles: VideoBattle) =
        start("battles.mp4", videoSize = { 1000 }, preferredTeamId = null) { _, onProgress ->
            onProgress(VideoReadProgress(600.0, 600.0))
            battles.toList()
        }

    @Test
    fun theBattlesReadAreInTheTeamsTheyWerePlayedWith() = runTest {
        val repository = MemoryRepository(team, otherTeam)
        val session = session(repository)
        session.read(videoBattle(), videoBattle(warnings = listOf("1 lead of the opponent found instead of 2"), startSeconds = 500.0))
        runCurrent()

        val read = assertIs<VideoImportState.Read>(session.state.value)
        assertEquals("battles.mp4", read.videoName)
        val (first, second) = read.battles
        assertEquals(team.id, first.team?.id)
        assertTrue(first.checked)
        assertTrue(first.isReady)
        // read again, a battle has the same reference
        assertTrue(first.replay!!.reference.startsWith("manual_video_"))
        assertFalse(second.isReady)
        assertEquals(2, read.toSave.size)

        val result = session.save()
        assertEquals(2, result.saved)
        assertEquals(setOf(team.id), result.teamIds)
        assertEquals(2, repository.teams.getValue(team.id).replays.size)
        val saved = assertIs<VideoImportState.Read>(session.state.value)
        assertTrue(saved.battles.all { it.saved })
        assertTrue(saved.toSave.isEmpty())
    }

    @Test
    fun aBattleOfNoTeamIsLeftOutUntilOneIsChosen() = runTest {
        val repository = MemoryRepository(otherTeam)
        val session = session(repository)
        session.read(videoBattle())
        runCurrent()

        val battle = assertIs<VideoImportState.Read>(session.state.value).battles.single()
        assertNull(battle.team)
        assertFalse(battle.checked)
        assertEquals("Choose the team this battle was played with", battle.missing)

        session.setTeam(0, otherTeam.id)
        val chosen = assertIs<VideoImportState.Read>(session.state.value).battles.single()
        assertEquals(otherTeam.id, chosen.team?.id)
        assertTrue(chosen.checked)
    }

    private val herouka = videoTeam(
        paste = watchedOpponentPokemons.joinToString("\n\n") { "$it @ Leftovers\nAbility: Pressure\n- Protect" }
    )

    private val VideoImportSession.battle get() = assertIs<VideoImportState.Read>(state.value).battles.single()

    @Test
    fun aBattleWatchedIsTheOneOfThePlayerHavingATeam() = runTest {
        val session = session(MemoryRepository(herouka))
        session.read(watchedVideoBattle())
        runCurrent()

        assertEquals(herouka.id, session.battle.team?.id)
        assertEquals("Herouka", session.battle.battle.playerName)
        assertEquals("Noslen", session.battle.replay?.player2?.name?.value)
        // Herouka lost
        assertEquals(session.battle.replay?.player2?.name, session.battle.replay?.winner)
        assertTrue(session.battle.checked)

        // the other player has no team
        session.setPlayer(0, other = true)
        assertEquals("Noslen", session.battle.battle.playerName)
        assertNull(session.battle.team)
        assertFalse(session.battle.checked)

        // and back
        session.setPlayer(0, other = true)
        assertEquals("Herouka", session.battle.battle.playerName)
        assertEquals(herouka.id, session.battle.team?.id)
    }

    @Test
    fun aBattleWatchedBetweenTwoTeamsOfTheAppIsLeftOutUntilThePlayerIsTold() = runTest {
        val session = session(MemoryRepository(team, herouka))
        session.read(watchedVideoBattle())
        runCurrent()

        assertFalse(session.battle.checked)
        assertTrue(AMBIGUOUS_SIDE_WARNING in session.battle.warnings)

        val shown = session.battle.battle.playerName
        session.setPlayer(0, other = false)
        assertEquals(shown, session.battle.battle.playerName)
        assertTrue(session.battle.checked)
        assertFalse(AMBIGUOUS_SIDE_WARNING in session.battle.warnings)
    }

    private fun nicknamedBattle(): VideoBattle {
        val jeff = "the species of \"jeff\" wasn't found"
        val thor = "the species of \"thor\" wasn't found"
        val leads = "0 leads of the opponent found instead of 2"
        fun event(kind: VideoBattleEvent.Kind, nickname: String, detail: String? = null) =
            VideoBattleEvent(30.0, kind, VideoBattleSide.OPPONENT, null, detail, nickname)
        return VideoBattle(
            startSeconds = 0.0, endSeconds = 300.0, format = null, playerName = "Noslen",
            playerTeam = videoBattle().playerTeam, playerPicks = videoBattle().playerPicks, playerLeads = videoBattle().playerLeads,
            opponentName = "AcidReign", opponentRevealed = emptyList(), opponentLeads = emptyList(),
            opponentPreviewImages = emptyList(), winner = VideoBattleSide.PLAYER,
            events = listOf(
                event(VideoBattleEvent.Kind.SWITCH_IN, "jeff"),
                event(VideoBattleEvent.Kind.SWITCH_IN, "thor"),
                event(VideoBattleEvent.Kind.MOVE, "jeff", "dragon-claw"),
                event(VideoBattleEvent.Kind.FAINT, "jeff"),
            ),
            warnings = listOf(jeff, thor, leads),
            opponentPreview = listOf("charizard", "garchomp", "raichu", "politoed", "grimmsnarl", "golisopod"),
            unknownNicknames = listOf(
                VideoUnknownNickname("jeff", listOf("charizard", "garchomp"), lead = true, warnings = listOf(jeff, leads)),
                VideoUnknownNickname("thor", listOf("garchomp", "raichu"), lead = true, warnings = listOf(thor, leads)),
            ),
        )
    }

    @Test
    fun theSpeciesToldForTheNicknamesCompleteTheReplay() = runTest {
        val session = session(MemoryRepository(team))
        session.read(nicknamedBattle())
        runCurrent()
        assertEquals(2, session.battle.nicknamesToTell.size)
        assertFalse(session.battle.isReady)

        session.setNickname(0, "jeff", "garchomp")
        val garchomp = PokemonName("garchomp")
        with(session.battle.replay!!.player2) {
            assertEquals(listOf(garchomp), selection)
            assertEquals(mapOf(MoveName("dragon-claw") to 1), movesUsage[garchomp])
            assertEquals(listOf(garchomp), fainted)
        }
        // no longer one of the other's, whose warnings are still there
        val thor = session.battle.nicknamesToTell.last()
        assertEquals(listOf("raichu"), session.battle.candidates(thor))
        assertTrue(session.battle.warnings.none { "jeff" in it })
        assertTrue(session.battle.warnings.any { "thor" in it })
        assertTrue(session.battle.warnings.any { "leads of the opponent" in it })

        session.setNickname(0, "thor", "raichu")
        assertEquals(listOf(garchomp, PokemonName("raichu")), session.battle.replay!!.player2.selection)
        assertEquals(emptyList(), session.battle.warnings)
        assertTrue(session.battle.isReady)

        // changed, then no longer known
        session.setNickname(0, "jeff", "charizard")
        assertEquals(listOf("charizard", "raichu"), session.battle.replay!!.player2.selection.map { it.value })
        session.setNickname(0, "jeff", null)
        assertEquals(listOf("raichu"), session.battle.replay!!.player2.selection.map { it.value })
        assertTrue(session.battle.warnings.any { "jeff" in it })
    }

    @Test
    fun aNicknameNoLongerChangesAReviewedReplay() = runTest {
        val session = session(MemoryRepository(team))
        session.read(nicknamedBattle())
        runCurrent()
        val reviewed = session.battle.replay!!.copy(notes = "reviewed")
        session.updateReplay(0, reviewed)
        assertEquals(emptyList(), session.battle.nicknamesToTell)
        session.setNickname(0, "jeff", "garchomp")
        assertEquals(reviewed, session.battle.replay)
    }

    @Test
    fun aReviewedBattleIsReady() = runTest {
        val session = session(MemoryRepository(team))
        session.read(videoBattle(winner = null))
        runCurrent()

        val battle = assertIs<VideoImportState.Read>(session.state.value).battles.single()
        assertEquals("Tell whether you won or lost", battle.missing)
        // saving it is refused until the user tells it
        assertEquals(0, session.save().saved)

        session.updateReplay(0, battle.replay!!.copy(winner = battle.replay.player1.name))
        val reviewed = assertIs<VideoImportState.Read>(session.state.value).battles.single()
        assertTrue(reviewed.reviewed)
        assertTrue(reviewed.isReady)
        assertEquals(1, session.save().saved)
    }

    @Test
    fun aBattleAlreadyInItsTeamIsntAddedTwice() = runTest {
        val repository = MemoryRepository(team)
        val first = session(repository)
        first.read(videoBattle())
        runCurrent()
        first.save()

        val second = session(repository)
        second.read(videoBattle())
        runCurrent()
        val result = second.save()
        assertEquals(0, result.saved)
        assertEquals(1, result.alreadyThere)
        assertEquals(1, repository.teams.getValue(team.id).replays.size)
    }

    @Test
    fun cancellingStopsTheReading() = runTest {
        val session = session(MemoryRepository(team))
        val neverDone = CompletableDeferred<List<VideoBattle>>()
        session.start("battles.mp4", videoSize = { 1000 }, preferredTeamId = null) { _, _ -> neverDone.await() }
        runCurrent()
        assertIs<VideoImportState.Reading>(session.state.value)

        session.cancel()
        runCurrent()
        assertEquals(VideoImportState.Idle, session.state.value)
    }

    @Test
    fun aVideoThatCantBeReadIsTold() = runTest {
        val session = session(MemoryRepository(team))
        session.start("battles.mp4", videoSize = { 1000 }, preferredTeamId = null) { _, _ -> error("no video track") }
        runCurrent()
        assertEquals(VideoImportState.Failed("battles.mp4", "no video track"), session.state.value)
    }

    @Test
    fun theProgressIsTold() = runTest {
        val session = session(MemoryRepository(team))
        val progressTold = CompletableDeferred<Unit>()
        val neverDone = CompletableDeferred<List<VideoBattle>>()
        session.start("battles.mp4", videoSize = { 1000 }, preferredTeamId = null) { _, onProgress ->
            onProgress(VideoReadProgress(150.0, 600.0))
            progressTold.complete(Unit)
            neverDone.await()
        }
        progressTold.await()
        val reading = assertIs<VideoImportState.Reading>(session.state.value)
        assertEquals(0.25, reading.progress?.fraction)
    }
}

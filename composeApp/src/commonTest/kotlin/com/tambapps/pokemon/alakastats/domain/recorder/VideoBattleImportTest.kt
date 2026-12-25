package com.tambapps.pokemon.alakastats.domain.recorder

import com.tambapps.pokemon.ItemName
import com.tambapps.pokemon.MoveName
import com.tambapps.pokemon.PokemonName
import com.tambapps.pokemon.alakastats.domain.model.Format
import com.tambapps.pokemon.alakastats.domain.model.GameEndReason
import com.tambapps.pokemon.alakastats.domain.model.RankedStanding
import com.tambapps.pokemon.alakastats.domain.transformer.toDomain
import com.tambapps.pokemon.alakastats.domain.transformer.toEntity
import com.tambapps.pokemon.alakastats.domain.model.MANUAL_OPPONENT_NAME
import com.tambapps.pokemon.alakastats.domain.model.Teamlytics
import com.tambapps.pokemon.alakastats.domain.model.TeamlyticsData
import com.tambapps.pokemon.alakastats.domain.model.TeamlyticsPreview
import com.tambapps.pokemon.alakastats.domain.model.UserName
import com.tambapps.pokemon.alakastats.domain.recorder.VideoBattleEvent.Kind
import com.tambapps.pokemon.pokepaste.parser.PokepasteParser
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant
import kotlin.uuid.Uuid

internal val watchedOpponentPokemons = listOf("Tyranitar", "Salamence", "Sneasler", "Excadrill", "Primarina", "Rillaboom")

/** A battle watched in spectator mode, the one of [videoBattle] on the left. No item was revealed on the right */
internal fun watchedVideoBattle(): VideoBattle {
    val left = videoBattle(opponentName = "Herouka")
    val right = VideoBattle(
        startSeconds = left.startSeconds,
        endSeconds = left.endSeconds,
        format = left.format,
        playerName = "Herouka",
        playerTeam = watchedOpponentPokemons.map { VideoTeamMember(it.lowercase(), null) },
        playerPicks = listOf("tyranitar", "excadrill", "salamence", "primarina"),
        playerLeads = listOf("tyranitar", "excadrill"),
        opponentName = "Noslen",
        opponentRevealed = left.playerPicks.map {
            VideoRevealedPokemon(it, emptyList(), emptyList(), megaEvolved = false, fainted = false)
        },
        opponentLeads = left.playerLeads,
        opponentPreviewImages = emptyList(),
        winner = VideoBattleSide.OPPONENT,
        events = emptyList(),
        warnings = emptyList(),
    )
    return left.withOtherSide(right)
}

/** A battle as read on a real video: the player's team, the opponent's leads Salamence and Basculegion */
internal fun videoBattle(
    playerPicks: List<String> = listOf("pawmot", "whimsicott", "incineroar", "metagross"),
    opponentName: String? = "Dresseur",
    winner: VideoBattleSide? = VideoBattleSide.PLAYER,
    warnings: List<String> = emptyList(),
    startSeconds: Double = 12.0,
    playerStandingBefore: VideoStanding? = null,
    playerStandingAfter: VideoStanding? = null,
    opponentStandingBefore: VideoStanding? = null,
    endReason: String? = null,
    opponentPreview: List<String?> = emptyList(),
) = VideoBattle(
    startSeconds = startSeconds,
    endSeconds = 468.0,
    format = "Combat privé",
    playerName = "Noslen",
    playerTeam = listOf(
        VideoTeamMember("pawmot", "focus-sash"),
        VideoTeamMember("incineroar", "sitrus-berry"),
        VideoTeamMember("basculegion", "life-orb"),
        VideoTeamMember("charizard", "charizardite-y"),
        VideoTeamMember("metagross", "metagrossite"),
        VideoTeamMember("whimsicott", "fairy-feather"),
    ),
    playerPicks = playerPicks,
    playerLeads = playerPicks.take(2),
    opponentName = opponentName,
    opponentRevealed = listOf(
        VideoRevealedPokemon("salamence", listOf("intimidate"), emptyList(), megaEvolved = true, fainted = true),
        VideoRevealedPokemon("basculegion", emptyList(), emptyList(), megaEvolved = false, fainted = false),
        VideoRevealedPokemon("gholdengo", emptyList(), listOf("life-orb"), megaEvolved = false, fainted = false),
        VideoRevealedPokemon("sneasler", emptyList(), listOf("white-herb"), megaEvolved = false, fainted = false),
    ),
    opponentLeads = listOf("salamence", "basculegion"),
    opponentPreviewImages = List(6) { byteArrayOf(1) },
    winner = winner,
    events = listOf(
        VideoBattleEvent(20.0, Kind.MOVE, VideoBattleSide.PLAYER, "pawmot", "fake-out"),
        VideoBattleEvent(40.0, Kind.MEGA, VideoBattleSide.PLAYER, "metagross", null),
        VideoBattleEvent(45.0, Kind.MOVE, VideoBattleSide.OPPONENT, "salamence", "draco-meteor"),
        VideoBattleEvent(60.0, Kind.MOVE, VideoBattleSide.PLAYER, "pawmot", "fake-out"),
        VideoBattleEvent(80.0, Kind.FAINT, VideoBattleSide.OPPONENT, "salamence", null),
        VideoBattleEvent(400.0, Kind.LOST, null, null, "le dresseur"),
    ),
    warnings = warnings,
    playerStandingBefore = playerStandingBefore,
    playerStandingAfter = playerStandingAfter,
    opponentStandingBefore = opponentStandingBefore,
    endReason = endReason,
    opponentPreview = opponentPreview,
)

/** a ranked battle won by forfeit, as read on a stream */
internal fun rankedVideoBattle() = videoBattle(
    opponentName = null,
    playerStandingBefore = VideoStanding("Master Ball", 2, 1875.016),
    playerStandingAfter = VideoStanding("Master Ball", 1, 1887.659, position = 860),
    opponentStandingBefore = VideoStanding("Master Ball", 2, 1791.112),
    endReason = "forfait",
)

internal val videoTeamPaste = """
    Pawmot @ Focus Sash
    Ability: Volt Absorb
    - Fake Out

    Incineroar @ Sitrus Berry
    Ability: Intimidate
    - Fake Out

    Basculegion @ Life Orb
    Ability: Adaptability
    - Wave Crash

    Charizard @ Charizardite Y
    Ability: Blaze
    - Heat Wave

    Metagross @ Metagrossite
    Ability: Clear Body
    - Iron Head

    Whimsicott @ Fairy Feather
    Ability: Prankster
    - Tailwind
""".trimIndent()

internal fun videoTeam(id: Uuid = Uuid.random(), paste: String = videoTeamPaste) = Teamlytics(
    id = id,
    name = "Sun",
    pokePaste = PokepasteParser().parse(paste),
    replays = emptyList(),
    sdNames = listOf(UserName("me")),
    lastUpdatedAt = Instant.fromEpochMilliseconds(0),
    data = TeamlyticsData(emptyMap()),
    notes = null,
    matchupPlans = emptyList(),
    format = Format("REGULATION_MC"),
)

internal fun Teamlytics.preview(lastUpdatedAt: Instant = Instant.fromEpochMilliseconds(0)) = TeamlyticsPreview(
    id = id,
    name = name,
    sdNames = sdNames.map { it.value },
    pokemons = pokePaste.pokemons.map { it.name },
    nbReplays = replays.size,
    winrate = 0,
    lastUpdatedAt = lastUpdatedAt,
    items = pokePaste.pokemons.map { it.item },
)

class VideoBattleImportTest {

    private val names = VideoBattleNames()

    private fun preview(pokemons: List<String>, items: List<String?> = emptyList(), id: Uuid = Uuid.random()) =
        TeamlyticsPreview(
            id = id,
            name = pokemons.joinToString(),
            sdNames = emptyList(),
            pokemons = pokemons.map(::PokemonName),
            nbReplays = 0,
            winrate = 0,
            lastUpdatedAt = Instant.fromEpochMilliseconds(0),
            items = items.map { it?.let(::ItemName) },
        )

    private val sixPokemons = listOf("Pawmot", "Incineroar", "Basculegion", "Charizard", "Metagross", "Whimsicott")

    @Test
    fun theTeamLookingTheMostLikeItIsChosen() {
        val four = preview(listOf("Pawmot", "Incineroar", "Basculegion", "Charizard", "Garchomp", "Rillaboom"))
        val six = preview(sixPokemons)
        assertEquals(six, videoBattle().matchingTeam(listOf(four, six), names))
    }

    @Test
    fun theItemsTellTeamsOfTheSamePokemonApart() {
        val otherItems = preview(sixPokemons, listOf("Choice Scarf", "Assault Vest", "Life Orb", null, null, null))
        val sameItems = preview(sixPokemons, listOf("Focus Sash", "Sitrus Berry", "Life Orb", null, null, null))
        assertEquals(sameItems, videoBattle().matchingTeam(listOf(otherItems, sameItems), names))
    }

    @Test
    fun aTeamOfFewerThan4OfItsPokemonIsntTheOnePlayed() {
        val three = preview(listOf("Pawmot", "Incineroar", "Basculegion", "Garchomp", "Rillaboom", "Amoonguss"))
        assertNull(videoBattle().matchingTeam(listOf(three), names))
        // the mega form of a team is its Pokémon
        val withMega = preview(listOf("Pawmot", "Incineroar", "Basculegion", "Charizard-Mega-Y", "Garchomp", "Rillaboom"))
        assertEquals(withMega, videoBattle().matchingTeam(listOf(withMega), names))
    }

    @Test
    fun amongTeamsLookingAsMuchLikeItThePreferredIsChosen() {
        val first = preview(sixPokemons)
        val preferred = preview(sixPokemons)
        assertEquals(preferred, videoBattle().matchingTeam(listOf(first, preferred), names, preferredTeamId = preferred.id))
    }

    @Test
    fun theUserOfABattlePlayedIsItsPlayer() {
        val battle = videoBattle()
        val side = battle.matchingSide(listOf(preview(sixPokemons)), names)
        assertEquals(battle, side.battle)
        assertEquals(sixPokemons, side.team?.pokemons?.map { it.value })
        assertFalse(side.ambiguous)
    }

    @Test
    fun theUserOfABattleWatchedIsThePlayerHavingATeamOfTheApp() {
        val battle = watchedVideoBattle()
        val left = battle.matchingSide(listOf(preview(sixPokemons)), names)
        assertEquals("Noslen", left.battle.playerName)

        val right = battle.matchingSide(listOf(preview(watchedOpponentPokemons)), names)
        assertEquals("Herouka", right.battle.playerName)
        assertEquals("Noslen", right.battle.otherSide?.playerName)
        assertEquals(watchedOpponentPokemons, right.team?.pokemons?.map { it.value })

        val none = battle.matchingSide(emptyList(), names)
        assertEquals(battle, none.battle)
        assertNull(none.team)
    }

    @Test
    fun whenBothPlayersHaveATeamOfTheAppTheirNamesTellTheUser() {
        val battle = watchedVideoBattle()
        val mine = preview(sixPokemons)
        val theirs = preview(watchedOpponentPokemons)
        assertTrue(battle.matchingSide(listOf(mine, theirs), names).ambiguous)

        val named = battle.matchingSide(listOf(mine, theirs.copy(sdNames = listOf("herouka"))), names)
        assertEquals("Herouka", named.battle.playerName)
        assertFalse(named.ambiguous)
    }

    @Test
    fun theBattleIsTheManualReplayOfTheTeam() {
        val team = videoTeam()
        val (replay, warnings) = videoBattle().toReplay(team, names, "manual_video_abc_12", uploadTime = 42).let { it.replay to it.warnings }

        assertEquals(emptyList(), warnings)
        assertEquals("manual_video_abc_12", replay.reference)
        assertTrue(replay.isManual)
        assertEquals(42, replay.uploadTime)
        assertEquals("REGULATION_MC", replay.format)
        assertEquals(UserName("me"), replay.winner)
        assertNull(replay.missingInManualReplay())

        val you = replay.player1
        assertEquals(UserName("me"), you.name)
        assertEquals(6, you.teamPreview.pokemons.size)
        // the leads first
        assertEquals(listOf("pawmot", "whimsicott", "incineroar", "metagross").map(::PokemonName), you.selection)
        assertEquals(PokemonName("metagross"), you.megaEvolution?.pokemon)
        assertEquals(ItemName("Metagrossite"), you.megaEvolution?.item)
        assertEquals(mapOf(MoveName("fake-out") to 2), you.movesUsage[PokemonName("pawmot")])

        val opponent = replay.player2
        // the game shows "Dresseur" instead of the name
        assertEquals(MANUAL_OPPONENT_NAME, opponent.name)
        assertEquals(listOf("salamence", "basculegion", "gholdengo", "sneasler"), opponent.teamPreview.pokemons.map { it.name.value })
        assertEquals(listOf("salamence", "basculegion"), opponent.selection.take(2).map { it.value })
        assertEquals(4, opponent.selection.size)
        assertEquals(PokemonName("salamence"), opponent.megaEvolution?.pokemon)
        assertNotNull(opponent.megaEvolution?.item)
        assertEquals(listOf(PokemonName("salamence")), opponent.fainted)
        assertEquals(mapOf(MoveName("draco-meteor") to 1), opponent.movesUsage[PokemonName("salamence")])
        assertEquals("Read from a video, 0:12 – 7:48 (Combat privé)", replay.notes)
    }

    @Test
    fun aRankedBattleHasTheRatingsAndTheRanks() {
        val replay = rankedVideoBattle().toReplay(videoTeam(), names, "ref", 0).replay
        assertEquals(RankedStanding("Master Ball", 2, 1875.016), replay.player1.standingBefore)
        assertEquals(RankedStanding("Master Ball", 1, 1887.659, position = 860), replay.player1.standingAfter)
        assertEquals(RankedStanding("Master Ball", 2, 1791.112), replay.player2.standingBefore)
        assertNull(replay.player2.standingAfter)
        // the ratings rounded, for what the app does with the Elo
        assertEquals(1875, replay.player1.beforeElo)
        assertEquals(1888, replay.player1.afterElo)
        assertEquals(1791, replay.player2.beforeElo)
        assertNull(replay.player2.afterElo)
        assertEquals(GameEndReason.FORFEIT, replay.endReason)
        assertEquals("Read from a video, 0:12 – 7:48 (Combat privé)", replay.notes)
        // as saved
        assertEquals(replay, replay.toEntity().toDomain())
    }

    @Test
    fun anEndWithoutItsReasonInTheReplaysIsInTheNotes() {
        val replay = videoBattle(endReason = "temps écoulé").toReplay(videoTeam(), names, "ref", 0).replay
        assertNull(replay.endReason)
        assertEquals("Read from a video, 0:12 – 7:48 (Combat privé)\nEnded by temps écoulé", replay.notes)
    }

    @Test
    fun theOpponentsTeamIsTheOneRecognizedInTheTeamPreview() {
        val battle = videoBattle(
            opponentPreview = listOf("salamence", "gholdengo", "tsareena", "sneasler", null, "sylveon"),
        )
        val (replay, warnings) = battle.toReplay(videoTeam(), names, "ref", 0).let { it.replay to it.warnings }
        val opponent = replay.player2
        // in the team preview's order, Basculegion, not recognized but seen in battle, last
        assertEquals(
            listOf("salamence", "gholdengo", "tsareena", "sneasler", "sylveon", "basculegion"),
            opponent.teamPreview.pokemons.map { it.name.value },
        )
        // only those seen in battle were brought, the leads first
        assertEquals(listOf("salamence", "basculegion", "gholdengo", "sneasler"), opponent.selection.map { it.value })
        assertTrue(warnings.none { "opponent" in it }, "$warnings")
    }

    @Test
    fun aMisrecognizedSpriteGivesWayToThePokemonSeenInBattle() {
        // Dragalge instead of Basculegion
        val battle = videoBattle(
            opponentPreview = listOf("salamence", "gholdengo", "tsareena", "sneasler", "dragalge", "sylveon"),
        )
        val imported = battle.toReplay(videoTeam(), names, "ref", 0)
        val team = imported.replay.player2.teamPreview.pokemons.map { it.name.value }
        assertEquals(6, team.size)
        assertTrue(team.containsAll(listOf("salamence", "basculegion", "gholdengo", "sneasler")), "$team")
        assertTrue(imported.warnings.any { "More than 6" in it }, "${imported.warnings}")
    }

    @Test
    fun aPrivateBattleHasNoRating() {
        val replay = videoBattle().toReplay(videoTeam(), names, "ref", 0).replay
        assertNull(replay.player1.beforeElo)
        assertNull(replay.player2.beforeElo)
        assertNull(replay.player1.standingBefore)
        assertNull(replay.endReason)
    }

    @Test
    fun theOpponentKeepsTheNameRead() {
        val replay = videoBattle(opponentName = "hyden", winner = VideoBattleSide.OPPONENT)
            .toReplay(videoTeam(), names, "ref", 0).replay
        assertEquals(UserName("hyden"), replay.player2.name)
        assertEquals(UserName("hyden"), replay.winner)
    }

    @Test
    fun whatIsMissingIsTold() {
        val result = videoBattle(
            playerPicks = listOf("pawmot", "whimsicott", "garchomp"),
            winner = null,
            warnings = listOf("winner not found"),
        ).toReplay(videoTeam(), names, "ref", 0)

        assertEquals(listOf("pawmot", "whimsicott").map(::PokemonName), result.replay.player1.selection)
        assertTrue(result.warnings.any { "Garchomp" in it }, result.warnings.toString())
        assertTrue("winner not found" in result.warnings)
        assertEquals("Tell whether you won or lost", result.replay.missingInManualReplay())
    }

    @Test
    fun theReferenceIsTheSameEachTimeTheVideoIsRead() {
        assertEquals("manual_video_abc_12", videoBattle(startSeconds = 12.4).replayReference("abc"))
    }

    @Test
    fun videoTimes() {
        assertEquals("0:05", formatVideoTime(5.0))
        assertEquals("7:48", formatVideoTime(468.0))
        assertEquals("1:02:05", formatVideoTime(3725.0))
    }
}

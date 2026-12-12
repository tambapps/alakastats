package com.tambapps.pokemon.alakastats.ui.screen.manualreplay

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import arrow.core.Either
import arrow.core.flatMap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.ktor.client.HttpClient
import kotlinx.coroutines.launch
import com.tambapps.pokemon.ItemName
import com.tambapps.pokemon.Pokemon
import com.tambapps.pokemon.PokemonName
import com.tambapps.pokemon.alakastats.domain.model.FormatData
import com.tambapps.pokemon.alakastats.domain.model.GameOutcome
import com.tambapps.pokemon.alakastats.domain.model.MANUAL_OPPONENT_NAME
import com.tambapps.pokemon.alakastats.domain.model.MANUAL_REFERENCE_PREFIX
import com.tambapps.pokemon.alakastats.domain.model.MANUAL_REPLAY_VERSION
import com.tambapps.pokemon.alakastats.domain.model.manualYouName
import com.tambapps.pokemon.alakastats.domain.model.MegaEvolution
import com.tambapps.pokemon.alakastats.domain.model.Player
import com.tambapps.pokemon.alakastats.domain.model.PopularTeam
import com.tambapps.pokemon.alakastats.domain.model.ReplayAnalytics
import com.tambapps.pokemon.alakastats.domain.model.getGameOutcome
import com.tambapps.pokemon.alakastats.domain.model.getPlayers
import com.tambapps.pokemon.alakastats.domain.model.isShowdownReplayUrl
import com.tambapps.pokemon.alakastats.domain.model.isValidLink
import com.tambapps.pokemon.alakastats.domain.model.TeamPreview
import com.tambapps.pokemon.alakastats.domain.model.TeamPreviewPokemon
import com.tambapps.pokemon.alakastats.domain.model.Teamlytics
import com.tambapps.pokemon.alakastats.domain.model.UserName
import com.tambapps.pokemon.alakastats.PlatformType
import com.tambapps.pokemon.alakastats.platform
import com.tambapps.pokemon.alakastats.ui.viewmodels.fetchPokepaste
import com.tambapps.pokemon.alakastats.ui.viewmodels.isVrPasteUrl
import com.tambapps.pokemon.pokepaste.parser.PokepasteParser
import com.tambapps.pokemon.util.MegaUtils
import com.tambapps.pokemon.util.MegaUtils.canMega
import com.tambapps.pokemon.util.MegaUtils.toMega
import kotlin.time.Clock
import kotlin.uuid.Uuid

internal const val MAX_OPPONENT_POKEMONS = 6
internal const val MAX_SELECTION = 4
internal const val LEAD_SIZE = 2

enum class ManualReplayPage(val title: String) {
    YOU("You"),
    OPPONENT("Opponent"),
    NOTES("Notes")
}

data class ManualReplayValidationError(val page: ManualReplayPage, val message: String)

class ManualReplayViewModel(
    private val team: Teamlytics,
    formatData: FormatData?,
    private val pokepasteParser: PokepasteParser,
    private val httpClient: HttpClient,
    // on the web, the browser blocks the request to pokepast.es (CORS)
    val canLoadPokepasteLinks: Boolean = platform.type != PlatformType.Web,
) : ViewModel() {

    val popularTeams = formatData?.popularTeams.orEmpty()

    val youPokemonStates = team.pokePaste.pokemons.map(::YouPokemonState)

    // ordered, as the first selected pokemons are the lead
    val youSelection = mutableStateListOf<ManualPokemonState>()

    val opponentPokemonStates = mutableStateListOf<OpponentPokemonState>()

    val opponentSelection = mutableStateListOf<ManualPokemonState>()

    // null until the user tells the outcome of the game
    var won by mutableStateOf<Boolean?>(null)
        private set

    var notes by mutableStateOf("")
        private set

    /** e.g. a YouTube video of the game, opened from the replay */
    var link by mutableStateOf("")
        private set

    /** Empty when not known */
    var opponentName by mutableStateOf("")
        private set

    val isEditing get() = editedReplay != null

    private val youName = team.manualYouName

    // the replay being edited, if we're not creating a new one
    private var editedReplay: ReplayAnalytics? = null

    /** What the user entered, to tell whether they changed it. The megas are in the names shown */
    private fun formState() = listOf(
        youPokemonStates.map { it.displayedName },
        youSelection.map { it.displayedName },
        opponentPokemonStates.map { it.displayedName },
        opponentSelection.map { it.displayedName },
        won,
        notes,
        link,
        opponentName,
    )

    // the empty form, or the replay being edited once restored
    private var initialFormState = formState()

    /** Whether leaving would lose what the user entered */
    val hasChanges get() = formState() != initialFormState

    // restores the state of an already entered replay, so that it can be edited
    fun prepareEdition(replay: ReplayAnalytics) {
        if (editedReplay != null) {
            return
        }
        editedReplay = replay
        val (youPlayer, opponentPlayer) = team.getPlayers(replay)
        // e.g. a replay read from a video whose winner wasn't found
        won = when (team.getGameOutcome(replay)) {
            GameOutcome.WIN -> true
            GameOutcome.LOOSE -> false
            GameOutcome.UNKNOWN -> null
        }
        notes = replay.notes.orEmpty()
        link = replay.url.orEmpty()
        opponentName = opponentPlayer.name.takeUnless { it.matches(MANUAL_OPPONENT_NAME) }?.value.orEmpty()

        opponentPokemonStates.addAll(
            opponentPlayer.teamPreview.pokemons.map { OpponentPokemonState(it.name) }
        )
        restoreSelection(youPlayer, youPokemonStates, youSelection)
        restoreSelection(opponentPlayer, opponentPokemonStates, opponentSelection)
        restoreMega(youPlayer, youPokemonStates)
        restoreMega(opponentPlayer, opponentPokemonStates)
        initialFormState = formState()
    }

    private fun restoreSelection(
        player: Player,
        pokemonStates: List<ManualPokemonState>,
        selection: MutableList<ManualPokemonState>
    ) {
        player.selection.forEach { selected ->
            pokemonStates.find { it.name.baseMatches(selected) && it !in selection }
                ?.let(selection::add)
        }
    }

    private fun restoreMega(player: Player, pokemonStates: List<ManualPokemonState>) {
        val megaEvolution = player.megaEvolution ?: return
        pokemonStates.find { it.name.baseMatches(megaEvolution.pokemon) }
            ?.let { applyMega(it, megaEvolution.item) }
    }

    var showSelectPokemonDialog by mutableStateOf(false)
        private set

    var showPopularTeamsDialog by mutableStateOf(false)
        private set

    // the pokemon we're asking the mega stone of, when it has several ones
    var megaStoneSelectionFor by mutableStateOf<ManualPokemonState?>(null)
        private set

    val canAddOpponentPokemon get() = opponentPokemonStates.size < MAX_OPPONENT_POKEMONS

    // only the first missing thing, as there is no point overwhelming the user with all of them
    val validationError get() = when {
        // without it the replay has no known outcome, and doesn't count in any stat
        won == null -> ManualReplayValidationError(
            ManualReplayPage.YOU,
            "Tell whether you won or lost this game"
        )
        youSelection.size < MAX_SELECTION -> ManualReplayValidationError(
            ManualReplayPage.YOU,
            "Select the $MAX_SELECTION pokemons you brought"
        )
        opponentPokemonStates.isEmpty() -> ManualReplayValidationError(
            ManualReplayPage.OPPONENT,
            "Add at least one pokemon of the opponent's team"
        )
        // the opponent's lead is always known, whatever happened next
        opponentSelection.size < LEAD_SIZE -> ManualReplayValidationError(
            ManualReplayPage.OPPONENT,
            "Select at least the $LEAD_SIZE pokemons the opponent led with"
        )
        link.isNotBlank() && !isValidLink(link.trim()) -> ManualReplayValidationError(
            ManualReplayPage.NOTES,
            "The link must be a web address, starting with https://"
        )
        // a manual replay with a showdown link would be replaced by the showdown one when reloaded
        link.isNotBlank() && isShowdownReplayUrl(link) -> ManualReplayValidationError(
            ManualReplayPage.NOTES,
            "Showdown replays are added from the Replays tab, with their link"
        )
        else -> null
    }

    val canBuildReplayAnalytics get() = validationError == null

    fun updateWon(won: Boolean) {
        this.won = won
    }

    fun updateNotes(notes: String) {
        this.notes = notes
    }

    fun updateLink(link: String) {
        this.link = link
    }

    fun updateOpponentName(opponentName: String) {
        this.opponentName = opponentName
    }

    // the team's player keeps their name, the opponent being the other one
    private val opponentUserName
        get() = opponentName.trim().takeIf { it.isNotEmpty() }?.let(::UserName)
            ?.takeUnless { it.matches(youName) }
            ?: MANUAL_OPPONENT_NAME

    fun showSelectPokemonDialog() {
        showSelectPokemonDialog = true
    }

    fun hideSelectPokemonDialog() {
        showSelectPokemonDialog = false
    }

    fun showPopularTeamsDialog() {
        showPopularTeamsDialog = true
    }

    fun hidePopularTeamsDialog() {
        showPopularTeamsDialog = false
    }

    // replaces whatever was entered, a popular team is a starting point
    fun selectPopularTeam(popularTeam: PopularTeam) {
        setOpponentTeam(popularTeam.pokemons)
        hidePopularTeamsDialog()
    }

    private fun setOpponentTeam(pokemons: List<PokemonName>) {
        opponentPokemonStates.clear()
        opponentSelection.clear()
        // the team only tells a pokemon can mega evolve, whether it did in this game is up to the user
        pokemons.forEach { addOpponentBaseForm(it) }
    }

    var showPokepasteDialog by mutableStateOf(false)
        private set

    /** the paste itself, or the link to it */
    var pokepasteInput by mutableStateOf("")
        private set

    var isLoadingPokepaste by mutableStateOf(false)
        private set

    var pokepasteError by mutableStateOf<String?>(null)
        private set

    fun showPokepasteDialog() {
        pokepasteInput = ""
        pokepasteError = null
        showPokepasteDialog = true
    }

    fun hidePokepasteDialog() {
        if (!isLoadingPokepaste) showPokepasteDialog = false
    }

    fun updatePokepasteInput(input: String) {
        pokepasteInput = input
        pokepasteError = null
    }

    /**
     * Fills the opponent's team with the pokemons of the paste, replacing whatever was entered, like a popular team
     */
    fun loadOpponentPokepaste() {
        if (pokepasteInput.isBlank() || isLoadingPokepaste) return
        isLoadingPokepaste = true
        viewModelScope.launch { doLoadOpponentPokepaste() }
    }

    internal suspend fun doLoadOpponentPokepaste() {
        val input = pokepasteInput.trim()
        val paste = when {
            !isValidLink(input) -> Either.Right(input)
            canLoadPokepasteLinks -> httpClient.fetchPokepaste(input)
            else -> {
                pokepasteError = "Enter the pokepaste content, not the URL"
                isLoadingPokepaste = false
                return
            }
        }
        paste.mapLeft {
            if (isVrPasteUrl(input)) "Couldn't load the VRPaste (${it.message}): copy its content and paste it"
            else "Couldn't load the PokéPaste: ${it.message}"
        }
            .flatMap { text ->
                Either.catch { pokepasteParser.parse(text) }
                    .mapLeft { it.message ?: "Invalid PokéPaste" }
            }
            .flatMap { pokePaste ->
                if (pokePaste.pokemons.isEmpty()) Either.Left("No pokemon found in this PokéPaste")
                else Either.Right(pokePaste)
            }
            .fold(
                ifLeft = { pokepasteError = it },
                ifRight = { pokePaste ->
                    setOpponentTeam(pokePaste.pokemons.map { it.name })
                    showPokepasteDialog = false
                }
            )
        isLoadingPokepaste = false
    }

    fun containsOpponentPokemon(pokemonName: PokemonName) =
        opponentPokemonStates.any { it.name == pokemonName.baseForm }

    fun addOpponentPokemon(pokemonName: PokemonName) {
        val pokemonState = addOpponentBaseForm(pokemonName) ?: return
        if (pokemonName.isMega) {
            megaStoneOf(pokemonName)?.let { applyMega(pokemonState, it) }
        }
        hideSelectPokemonDialog()
    }

    private fun addOpponentBaseForm(pokemonName: PokemonName): OpponentPokemonState? {
        if (!canAddOpponentPokemon || containsOpponentPokemon(pokemonName)) {
            return null
        }
        return OpponentPokemonState(pokemonName.baseForm).also(opponentPokemonStates::add)
    }

    // mega forms are stored as their base form, with the mega switch turned on
    // (keeping the gender deciding the mega, e.g. meowstic-f for meowstic-f-mega)
    private val PokemonName.baseForm get() = if (isMega) MegaUtils.getPokemonOfMega(this) else normalized

    // the picked mega form tells us which mega stone it holds
    private fun megaStoneOf(megaName: PokemonName) = MegaUtils.getMegaStonesOf(megaName).firstOrNull()

    fun removeOpponentPokemon(pokemonState: OpponentPokemonState) {
        opponentPokemonStates.remove(pokemonState)
        opponentSelection.remove(pokemonState)
    }

    fun selectionIndexOf(pokemonState: ManualPokemonState) =
        selectionOf(pokemonState).indexOf(pokemonState)

    fun toggleSelected(pokemonState: ManualPokemonState) {
        val selection = selectionOf(pokemonState)
        if (selection.remove(pokemonState)) {
            // it can't have mega evolved in a battle it wasn't brought to
            applyMega(pokemonState, null)
        } else if (selection.size < MAX_SELECTION) {
            selection.add(pokemonState)
        }
    }

    private fun selectionOf(pokemonState: ManualPokemonState) =
        if (pokemonState is YouPokemonState) youSelection else opponentSelection

    fun updateMegaSelected(pokemonState: ManualPokemonState, megaSelected: Boolean) {
        if (!megaSelected) {
            applyMega(pokemonState, null)
            return
        }
        // no need to ask when we already know the stone it holds
        pokemonState.heldMegaStone?.let {
            applyMega(pokemonState, it)
            return
        }
        val megaStones = MegaUtils.getMegaStones(pokemonState.name)
        if (megaStones.size > 1) {
            // we can't guess which one it mega evolved into, let the user tell us
            megaStoneSelectionFor = pokemonState
        } else {
            applyMega(pokemonState, megaStones.firstOrNull())
        }
    }

    fun selectMegaStone(pokemonState: ManualPokemonState, megaStone: ItemName) {
        applyMega(pokemonState, megaStone)
        hideMegaStoneSelectionDialog()
    }

    fun hideMegaStoneSelectionDialog() {
        megaStoneSelectionFor = null
    }

    // only one pokemon can mega evolve per battle, for each player
    private fun applyMega(pokemonState: ManualPokemonState, megaStone: ItemName?) {
        val playerStates =
            if (pokemonState is YouPokemonState) youPokemonStates
            else opponentPokemonStates
        playerStates.forEach {
            it.updateMega(if (it === pokemonState) megaStone else null)
        }
    }

    fun buildReplayAnalytics() = ReplayAnalytics(
        players = listOf(youPlayer(), opponentPlayer()),
        // an edited replay keeps identifying with what it was created with
        uploadTime = editedReplay?.uploadTime ?: Clock.System.now().epochSeconds,
        format = team.format.id,
        rating = null,
        version = MANUAL_REPLAY_VERSION,
        winner = when (won) {
            true -> youName
            false -> opponentUserName
            null -> null
        },
        url = link.trim().takeIf { it.isNotEmpty() },
        reference = editedReplay?.reference ?: (MANUAL_REFERENCE_PREFIX + Uuid.random()),
        nextBattleRef = null,
        notes = notes.takeIf { it.isNotBlank() },
        // not on this screen: e.g. a forfeit read from a video
        endReason = editedReplay?.endReason,
    )

    private fun youPlayer() = emptyPlayer(
        name = youName,
        teamPreviewPokemons = youPokemonStates.map { TeamPreviewPokemon(it.name, it.pokemon.level) },
        selection = youSelection.map { it.name },
        megaEvolution = megaEvolutionOf(youPokemonStates),
        edited = editedReplay?.let { team.getPlayers(it).first },
    )

    private fun opponentPlayer() = emptyPlayer(
        name = opponentUserName,
        teamPreviewPokemons = opponentPokemonStates.map {
            TeamPreviewPokemon(it.name, team.format.pokemonLevel)
        },
        selection = opponentSelection.map { it.name },
        megaEvolution = megaEvolutionOf(opponentPokemonStates),
        edited = editedReplay?.let { team.getPlayers(it).second },
    )

    private fun megaEvolutionOf(playerStates: List<ManualPokemonState>) =
        playerStates.firstNotNullOfOrNull { pokemonState ->
            pokemonState.megaStone?.let { MegaEvolution(pokemonState.name, it) }
        }

    /**
     * Only what was entered on this screen is known, everything else is left empty. But what the [edited] player has
     * that this screen doesn't show, e.g. read from a video, is kept: the Elo and the ranked standings, and the moves
     * used and the Pokémon that fainted, for the Pokémon still brought
     */
    private fun emptyPlayer(
        name: UserName,
        teamPreviewPokemons: List<TeamPreviewPokemon>,
        selection: List<PokemonName> = emptyList(),
        megaEvolution: MegaEvolution? = null,
        edited: Player? = null,
    ) = Player(
        name = name,
        teamPreview = TeamPreview(teamPreviewPokemons),
        selection = selection,
        beforeElo = edited?.beforeElo,
        afterElo = edited?.afterElo,
        terastallization = null,
        megaEvolution = megaEvolution,
        ots = null,
        movesUsage = edited?.movesUsage.orEmpty().filterKeys { pokemon -> selection.any { it.baseMatches(pokemon) } },
        fainted = edited?.fainted.orEmpty().filter { pokemon -> selection.any { it.baseMatches(pokemon) } },
        standingBefore = edited?.standingBefore,
        standingAfter = edited?.standingAfter,
    )
}

sealed class ManualPokemonState(val name: PokemonName) {
    var megaStone by mutableStateOf<ItemName?>(null)
        private set

    val megaSelected get() = megaStone != null

    open val canMega get() = name.canMega

    // can differ from name as name is the base form, because it's simpler to handle megas
    protected open val actualName get() = name

    // the mega stone tells which mega form it evolved into (charizard-mega-x vs charizard-mega-y)
    val displayedName get() = megaStone?.let { name.toMega(it) } ?: actualName

    // the mega stone we already know it holds, if any
    open val heldMegaStone: ItemName? get() = null

    open fun updateMega(megaStone: ItemName?) {
        this.megaStone = megaStone
    }
}

// a pokemon of the user's team, it is already known, it just has to be selected.
// pokepastes sometimes reference the mega form itself, we always start from the base one
class YouPokemonState(val pokemon: Pokemon) : ManualPokemonState(pokemon.name.baseNormalized) {

    // the team's pokemon form (ogerpon-hearthflame, landorus-therian...), unless it is the mega one
    override val actualName = if (pokemon.name.isMega) name else pokemon.name

    override val heldMegaStone = pokemon.item?.takeIf { pokemon.name.baseNormalized.toMega(it) != null }

    // we know the user's items, it can only mega evolve if it holds the right stone
    override val canMega get() = heldMegaStone != null
}

// a pokemon of the opponent's team, only known from the team preview
class OpponentPokemonState(name: PokemonName) : ManualPokemonState(name)

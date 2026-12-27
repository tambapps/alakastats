package com.tambapps.pokemon.alakastats.ui.screen.play

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.tambapps.pokemon.ItemName
import com.tambapps.pokemon.alakastats.domain.model.Format
import com.tambapps.pokemon.alakastats.domain.model.Pokedex
import com.tambapps.pokemon.alakastats.domain.model.TeamlyticsPreview
import com.tambapps.pokemon.alakastats.domain.repository.PokedexRepository
import com.tambapps.pokemon.alakastats.domain.repository.PresetSetRepository
import com.tambapps.pokemon.alakastats.domain.repository.TeamlyticsRepository
import com.tambapps.pokemon.alakastats.infrastructure.preferences.AppPreferencesRepository
import com.tambapps.pokemon.alakastats.infrastructure.showdown.BattleChoice
import com.tambapps.pokemon.alakastats.infrastructure.showdown.BattleRequest
import com.tambapps.pokemon.alakastats.infrastructure.showdown.ShowdownBattleLog
import com.tambapps.pokemon.alakastats.infrastructure.showdown.ShowdownBattleState
import com.tambapps.pokemon.alakastats.infrastructure.showdown.ShowdownClient
import com.tambapps.pokemon.alakastats.infrastructure.showdown.ShowdownStatus
import com.tambapps.pokemon.alakastats.infrastructure.showdown.TeamSheetPokemon
import com.tambapps.pokemon.alakastats.infrastructure.showdown.TurnChoices
import com.tambapps.pokemon.alakastats.infrastructure.showdown.chatSenderId
import com.tambapps.pokemon.alakastats.infrastructure.showdown.formatOfRoom
import com.tambapps.pokemon.alakastats.infrastructure.showdown.isAppOnlyBattleLine
import com.tambapps.pokemon.alakastats.infrastructure.showdown.BattleError
import com.tambapps.pokemon.alakastats.infrastructure.showdown.BestOfGame
import com.tambapps.pokemon.alakastats.infrastructure.showdown.parseBattleError
import com.tambapps.pokemon.alakastats.infrastructure.showdown.parseBestOfGame
import com.tambapps.pokemon.alakastats.infrastructure.showdown.parsePackedTeam
import com.tambapps.pokemon.alakastats.infrastructure.showdown.needsTarget
import com.tambapps.pokemon.alakastats.infrastructure.showdown.readBattleLog
import com.tambapps.pokemon.alakastats.infrastructure.showdown.showdownId
import com.tambapps.pokemon.alakastats.infrastructure.showdown.teamChoice
import com.tambapps.pokemon.alakastats.infrastructure.showdown.withNamesOf
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/**
 * A move picked for the current slot, waiting for its target (doubles)
 * @param moveSlot its 1-based index in the request
 */
data class PendingMove(val moveSlot: Int, val name: String, val targetType: String?)

/**
 * A battle on Showdown: its lines, read into what the player can do, and the choices they make, sent to Showdown
 * @param roomId the battle's room
 */
class PlayBattleViewModel(
    val roomId: String,
    private val client: ShowdownClient,
    private val pokedexRepository: PokedexRepository,
    private val replaySaver: BattleReplaySaver,
    presetSetRepository: PresetSetRepository,
    teamlyticsRepository: TeamlyticsRepository,
    calcMemory: BattleCalcMemory,
    private val preferences: AppPreferencesRepository,
) : ViewModel() {

    /** The ids of the users whose messages the chat hides, kept between launches, as Showdown's /ignore */
    var hiddenChatUsers by mutableStateOf<Set<String>>(emptySet())
        private set

    /** Hides the messages of a user from the chat, those shown and those to come, in all the battles */
    fun hideChatFrom(name: String) {
        val userId = showdownId(name)
        if (userId.isEmpty() || userId in hiddenChatUsers) return
        hiddenChatUsers = hiddenChatUsers + userId
        viewModelScope.launch {
            preferences.update { saved ->
                if (saved.playHiddenChatUsers.any { showdownId(it) == userId }) saved
                else saved.copy(playHiddenChatUsers = saved.playHiddenChatUsers + name)
            }
        }
    }

    /**
     * The messages of the chat written by other players (not Showdown's own, nor those of the users hidden) so far,
     * for the log's button to tell when one came while the log is hidden
     */
    val othersChatMessageCount: Int
        get() = log?.lines.orEmpty().count { line ->
            val userId = chatSenderId(line)
            !userId.isNullOrEmpty() && userId !in hiddenChatUsers && !isMe(userId) && !isAppOnlyBattleLine(line)
        }

    /** Whether a user is the player, whose own messages have nothing to hide or report */
    fun isMe(userId: String): Boolean = userName?.let(::showdownId) == userId

    /** The damage calc of the battle, filled from it */
    val calc = BattleCalc(calcMemory)

    /**
     * The replays of the games ended: this game's, after the previous games' of its best-of set, in the set's order.
     * Saved on Showdown and added to the team played with
     */
    var replays by mutableStateOf<List<GameReplay>>(emptyList())
        private set

    /** The teams to add this game's replay to, when the app doesn't know the team played with, null when not asked */
    var teamsToPick by mutableStateOf<List<TeamlyticsPreview>?>(null)
        private set

    /** The Pokédex, for the opponent's Pokémon's Speed, null until loaded or when it couldn't be */
    var pokedex by mutableStateOf<Pokedex?>(null)
        private set

    /** All the lines of the battle, for the field */
    var log by mutableStateOf<ShowdownBattleLog?>(null)
        private set
    var state by mutableStateOf(ShowdownBattleState())
        private set

    /** At team preview, the 1-based slots of the Pokémon picked so far, the leads first */
    var teamOrder by mutableStateOf<List<Int>>(emptyList())
        private set
    /** The choices of the turn being made, null when there's nothing to choose */
    var turnChoices by mutableStateOf<TurnChoices?>(null)
        private set
    var pendingMove by mutableStateOf<PendingMove?>(null)
        private set
    private var megaEvolveState by mutableStateOf(false)
    /**
     * Whether the Pokémon of the current slot mega evolves with the move picked. The player turning it on or off shows
     * it mega evolved or not in the calc, which stays so once the choice is made, until it mega evolves
     */
    var megaEvolve: Boolean
        get() = megaEvolveState
        set(value) {
            megaEvolveState = value
            calc.setMegaPreview(currentSlotPokemonName(), value)
        }

    /** The nickname of the Pokémon whose choice is being made, null when there's none */
    fun currentSlotPokemonName(): String? {
        val turn = turnChoices ?: return null
        return turn.currentSlot?.let { turn.request.side.pokemon.getOrNull(it)?.name }
    }

    /** The index of the line of the request the choice was sent for: the player waits for the opponent */
    private var answeredRequestIndex by mutableStateOf(-1)
    // the index of the line of the request the last choice was sent for, undone or not
    private var sentRequestIndex = -1
    // the index of the line of the request whose choice Showdown refused to undo
    private var standingRequestIndex by mutableStateOf(-1)

    /** Whether the choice made can be undone, as far as the app knows: Showdown may still refuse */
    val canUndo: Boolean
        get() = state.request?.let { it.kind != BattleRequest.Kind.WAIT && !it.noCancel } == true &&
            standingRequestIndex != state.requestIndex
    var isSending by mutableStateOf(false)
        private set
    /** Why Showdown refused the last choice, a message or a command, or why it couldn't be sent, until another choice */
    var error by mutableStateOf<String?>(null)
        private set
    // whether onGameEnded ran, once a game
    private var isGameEndHandled = false
    // the last request received: a battle joined again once ended doesn't have it anymore
    private var lastRequest: BattleRequest? = null

    /** Whether the battle ended while the connection was down, without its result: Showdown closed its room */
    var isLost by mutableStateOf(false)
        private set

    /** Whether there's nothing left to play, the battle being ended or lost: leaving it doesn't forfeit */
    val isOver: Boolean get() = state.isEnded || isLost

    val status: StateFlow<ShowdownStatus> = client.status
    /** The rooms of the battles starting: the next game of a best-of set */
    val battleStarts: SharedFlow<String> = client.battleStarts

    /** The name the player is logged in with */
    val userName: String? get() = (status.value as? ShowdownStatus.Connected)?.user?.name

    val mySide: String? get() = state.mySide(userName)

    /** The side of the opponent, `p1` or `p2` */
    val opponentName: String? get() = mySide?.let { side -> state.players[if (side == "p1") "p2" else "p1"] }

    /** The battle's format, [Format.NONE] when the app doesn't know it */
    val format: Format = formatOfRoom(roomId)

    /** The opponent's open team sheet, once both players accepted to show them */
    val opponentSheet: List<TeamSheetPokemon>?
        get() = mySide?.let { state.sheets[if (it == "p1") "p2" else "p1"] }

    /**
     * The sheet of a Pokémon of the player from Showdown's request, which always has its item, ability and moves, by
     * their ids (sitrusberry) the Pokédex names: no nature. For when there's no other sheet (the app restarted, a
     * battle not searched from the lobby, without open team sheets)
     */
    fun requestSheetOf(name: String?): TeamSheetPokemon? {
        val requested = state.request?.side?.pokemon?.find { it.name == name } ?: return null
        return TeamSheetPokemon(
            species = requested.species,
            // empty once used up or knocked off
            item = requested.item.ifEmpty { null },
            ability = requested.ability.ifEmpty { null },
            moves = requested.moves,
            nature = null,
        ).named()
    }

    // as it is until the Pokédex is loaded
    private fun TeamSheetPokemon.named() = pokedex?.let { withNamesOf(it) } ?: this

    private fun ShowdownBattleState.withNamedSheets() = copy(sheets = sheets.mapValues { (_, sheet) -> sheet.map { it.named() } })

    /** The sheet of the player's team: the one they searched this battle with (nature included), else the open team sheet */
    val mySheet: List<TeamSheetPokemon>
        get() = myTeamSheet.map { it.named() }.ifEmpty { mySide?.let { state.sheets[it] }.orEmpty() }
    private val myTeamSheet = parsePackedTeam(client.packedTeamOf(roomId))

    /** Whether the player made their choice and waits for the opponent, or for the battle to go on */
    val isWaiting: Boolean
        get() = state.request?.kind == BattleRequest.Kind.WAIT || answeredRequestIndex == state.requestIndex && answeredRequestIndex >= 0

    /** Whether Showdown waits for the player's choice, the only time it takes from their timer */
    private val isChoosing: Boolean
        get() = state.request != null && !isWaiting && !isSending && !isOver

    /**
     * The seconds the player has left this turn, counted down from what Showdown last said, null when it didn't.
     * Paused once their choice is sent, as Showdown's timer is, until the next one or until they undo it
     */
    var timerSecondsLeft by mutableStateOf<Int?>(null)
        private set
    private var countdown: Job? = null

    /** Whether the player must hurry: the timer is about to run out and their choice isn't made */
    val isTimeShort: Boolean
        get() = state.timer.isOn && isChoosing && timerSecondsLeft.let { it != null && it <= SHORT_TIME_SECONDS }

    /**
     * That the opponent is disconnected, with the time they have to come back before losing, null when they aren't. It
     * isn't counted down: Showdown only takes from it while the opponent has a choice to make, which the player can't know
     */
    val opponentDisconnection: String?
        get() {
            val name = opponentName ?: return null
            val disconnections = state.timer.disconnections
            if (showdownId(name) !in disconnections || isOver && state.nextGame == null) return null
            val seconds = disconnections[showdownId(name)]
            return "$name is disconnected" + if (seconds != null) ", with at most ${seconds}s to come back" else ""
        }

    private fun startCountdown(seconds: Int?) {
        countdown?.cancel()
        timerSecondsLeft = seconds
        if (seconds == null) return
        countdown = viewModelScope.launch {
            var left: Int = seconds
            while (left > 0 && !state.isEnded) {
                delay(1000)
                if (isChoosing) timerSecondsLeft = --left
            }
        }
    }

    /**
     * The seconds before the next game of the best-of set starts on its own, counted down, null when not known: the
     * battle was opened or joined again since the last one ended, until Showdown says it, every 10 seconds
     */
    var nextGameSecondsLeft by mutableStateOf<Int?>(null)
        private set
    private var nextGameCountdown: Job? = null

    private fun startNextGameCountdown(seconds: Int?) {
        nextGameCountdown?.cancel()
        nextGameSecondsLeft = seconds
        if (seconds == null) return
        nextGameCountdown = viewModelScope.launch {
            for (left in seconds - 1 downTo 0) {
                delay(1000)
                nextGameSecondsLeft = left
            }
        }
    }

    /** Whether the player won, once the battle ended. Null for a tie */
    val hasWon: Boolean?
        get() = state.winner?.let { winner -> userName != null && showdownId(winner) == showdownId(userName!!) }

    init {
        viewModelScope.launch {
            hiddenChatUsers = preferences.get().playHiddenChatUsers.mapTo(mutableSetOf(), ::showdownId) + hiddenChatUsers
        }
        viewModelScope.launch {
            client.battleLog(roomId).collect { log -> if (log != null) onLog(log) }
        }
        viewModelScope.launch {
            // stays so while leaving, which makes the client forget it
            client.lostBattles.collect { lost -> if (roomId in lost) isLost = true }
        }
        viewModelScope.launch {
            val loaded = pokedexRepository.getPokedex().getOrNull()
            pokedex = loaded
            if (loaded != null) {
                calc.onItemNamesLoaded { id -> loaded.item(ItemName(id))?.name?.en }
                state = state.withNamedSheets()
                calc.update(state, mySide, opponentName)
            }
        }
        viewModelScope.launch { presetSetRepository.get().onRight(calc::onPresetSetsLoaded) }
        client.teamIdOf(roomId)?.let { teamId ->
            viewModelScope.launch { teamlyticsRepository.get(teamId).onRight { calc.onTeamLoaded(it.pokePaste.pokemons) } }
        }
        viewModelScope.launch {
            replaySaver.games.collect { games ->
                val game = games[roomId]
                val set = game?.bestOf?.setRoomId
                replays = when {
                    game == null -> emptyList()
                    set == null -> listOf(game)
                    else -> games.values.filter { it.bestOf?.setRoomId == set }.sortedBy { it.bestOf?.number }
                }
            }
        }
    }

    private fun onLog(newLog: ShowdownBattleLog) {
        val previous = state
        val isRestart = log?.generation != newLog.generation
        log = newLog
        val newState = readBattleLog(newLog.lines).withNamedSheets()
        state = newState
        newState.request?.let { lastRequest = it }
        calc.update(newState, mySide, opponentName)
        if (isRestart) {
            // the lines' indexes start over
            answeredRequestIndex = -1
            sentRequestIndex = -1
            standingRequestIndex = -1
        }
        val clock = newState.timer.clockOf(userName)
        if (isRestart || clock != previous.timer.clockOf(userName)) startCountdown(clock?.seconds)
        when {
            // how long ago the lines were received isn't known
            isRestart -> startNextGameCountdown(null)
            newState.nextGameClock != previous.nextGameClock -> startNextGameCountdown(newState.nextGameClock?.seconds)
            // Showdown then asks whether the players are ready, if there's a next game
            newState.isEnded && !previous.isEnded -> startNextGameCountdown(NEXT_GAME_SECONDS)
        }
        if (isRestart || newState.requestIndex != previous.requestIndex) startRequest(newState.request)
        // joined again after a reconnection, the choice already made
        if (newState.isChoiceSent && (isRestart || !previous.isChoiceSent || newState.requestIndex != previous.requestIndex)) {
            answeredRequestIndex = newState.requestIndex
            sentRequestIndex = newState.requestIndex
        }
        // not those the log already had when the screen opened
        if (!isRestart && newState.lastErrorIndex != previous.lastErrorIndex) newState.lastError?.let(::onError)
        // e.g. turned on again too soon after having been turned off
        if (!isRestart && newState.timer.refusalIndex > previous.timer.refusalIndex) error = newState.timer.message
        if (newState.isEnded && !isGameEndHandled) {
            isGameEndHandled = true
            onGameEnded()
        }
    }

    // Showdown's errors, which the log doesn't show
    private fun onError(text: String) {
        val battleError = parseBattleError(text)
        error = battleError.message
        when (battleError.kind) {
            BattleError.Kind.CHOICE_REFUSED -> if (answeredRequestIndex == state.requestIndex) {
                answeredRequestIndex = -1
                startRequest(state.request)
            }
            // waiting again, the choices begun since the undo forgotten. Not when it's the previous request's: this one
            // is still to answer
            BattleError.Kind.CHOICE_STANDS -> if (sentRequestIndex == state.requestIndex) {
                startRequest(state.request)
                answeredRequestIndex = sentRequestIndex
                standingRequestIndex = sentRequestIndex
            }
            // the choice made, if any, goes on
            BattleError.Kind.UNRELATED -> Unit
        }
    }

    private fun startRequest(request: BattleRequest?) {
        teamOrder = emptyList()
        pendingMove = null
        // the calc keeps showing the Mega chosen until it evolves
        megaEvolveState = false
        turnChoices = request
            ?.takeIf { it.kind == BattleRequest.Kind.MOVE || it.kind == BattleRequest.Kind.FORCE_SWITCH }
            ?.let(TurnChoices::of)
    }

    /**
     * Once the game's `|win|` or `|tie|` line arrived: its replay is saved on Showdown and added to the team played with
     */
    private fun onGameEnded() {
        pendingMove = null
        turnChoices = null
        saveReplay()
    }

    /** Saves this game's replay and adds it to the team played with, again after it failed */
    fun saveReplay() {
        replaySaver.save(roomId, log?.lines?.let(::parseBestOfGame), hasWon, lastRequest?.broughtTeam())
    }

    /**
     * Whether the saving of the game's replay can be tried again: adding it to its team, or saving it on Showdown, which
     * only this game's room can, the previous games' being left
     */
    fun canRetry(game: GameReplay) = game.save is ReplaySave.AddFailed || game.save is ReplaySave.SaveFailed && game.roomId == roomId

    fun retry(game: GameReplay) {
        if (canRetry(game)) replaySaver.save(game.roomId, game.bestOf, game.hasWon, game.brought)
    }

    /** The game whose replay's notes are being written, once added to its team, null when the dialog is closed */
    var notesGame by mutableStateOf<GameReplay?>(null)
        private set
    var notesText by mutableStateOf("")
    /** Whether the notes the replay has already are being read, or the notes written saved */
    var isNotesBusy by mutableStateOf(false)
        private set
    var notesError by mutableStateOf<String?>(null)
        private set
    /** The rooms of the games whose replay has notes, as far as this screen knows */
    var notedRooms by mutableStateOf<Set<String>>(emptySet())
        private set

    /** Opens the notes of the game's replay, with the notes it already has */
    fun openNotes(game: GameReplay) {
        val added = game.save as? ReplaySave.Added ?: return
        notesGame = game
        notesText = ""
        notesError = null
        isNotesBusy = true
        viewModelScope.launch {
            replaySaver.notesOf(added).fold(
                ifLeft = { notesError = "Couldn't read the replay's notes: ${it.message}" },
                ifRight = { notesText = it.orEmpty() },
            )
            isNotesBusy = false
        }
    }

    fun closeNotes() {
        notesGame = null
    }

    /** Saves the notes written on the replay, in its team */
    fun saveNotes() {
        val game = notesGame ?: return
        val added = game.save as? ReplaySave.Added ?: return
        if (isNotesBusy) return
        isNotesBusy = true
        notesError = null
        viewModelScope.launch {
            val notes = notesText
            replaySaver.setNotes(added, notes).fold(
                ifLeft = { notesError = "Couldn't save the notes: ${it.message}" },
                ifRight = {
                    notedRooms = if (notes.isBlank()) notedRooms - game.roomId else notedRooms + game.roomId
                    notesGame = null
                },
            )
            isNotesBusy = false
        }
    }

    /** Opens the team picker, to add the replays saved without a team to one */
    fun askTeam() {
        viewModelScope.launch { teamsToPick = replaySaver.listTeams() }
    }

    fun dismissTeamPicker() {
        teamsToPick = null
    }

    /** Adds the replays of the games (of the set) saved without a team to the team picked */
    fun addReplaysTo(team: TeamlyticsPreview) {
        teamsToPick = null
        replays.filter { it.save is ReplaySave.Saved }.forEach { replaySaver.addTo(it.roomId, team) }
    }

    fun toggleTeamMember(slot: Int) {
        val request = state.request ?: return
        teamOrder = when {
            slot in teamOrder -> teamOrder - slot
            teamOrder.size < request.teamSize -> teamOrder + slot
            else -> teamOrder
        }
    }

    fun confirmTeam() {
        val request = state.request ?: return
        if (teamOrder.size != request.teamSize) return
        send(teamChoice(teamOrder))
    }

    /** Picks a move for the current slot, then its target when it needs one */
    fun chooseMove(moveSlot: Int) {
        val turn = turnChoices ?: return
        val slot = turn.currentSlot ?: return
        val move = turn.request.active.getOrNull(slot)?.moves?.getOrNull(moveSlot - 1) ?: return
        if (needsTarget(move.target, turn.request.activeCount)) {
            pendingMove = PendingMove(moveSlot, move.name, move.target)
        } else choose(BattleChoice.Move(moveSlot, null, megaEvolutionChosen(turn, slot)))
    }

    fun chooseTarget(target: Int) {
        val turn = turnChoices ?: return
        val slot = turn.currentSlot ?: return
        val move = pendingMove ?: return
        choose(BattleChoice.Move(move.moveSlot, target, megaEvolutionChosen(turn, slot)))
    }

    fun cancelTarget() {
        pendingMove = null
    }

    fun chooseSwitch(pokemonSlot: Int) = choose(BattleChoice.Switch(pokemonSlot))

    /** Leaves the current slot empty, the last Pokémon going in the other one, see [TurnChoices.canPass] */
    fun passSlot() = choose(BattleChoice.Pass)

    /** Back to the choice of the previous Pokémon of the turn */
    fun previousSlot() {
        pendingMove = null
        megaEvolveState = false
        turnChoices = turnChoices?.back()
    }

    private fun megaEvolutionChosen(turn: TurnChoices, slot: Int) = turn.megaEvolution(slot)?.takeIf { megaEvolve }

    private fun choose(choice: BattleChoice) {
        val turn = turnChoices?.choose(choice) ?: return
        pendingMove = null
        megaEvolveState = false
        turnChoices = turn
        if (turn.isComplete) send(turn.command())
    }

    /** Takes back the choice sent, while the opponent hasn't made theirs. Showdown only answers when it refuses */
    fun undo() {
        error = null
        viewModelScope.launch {
            if (client.undoChoice(roomId)) {
                answeredRequestIndex = -1
                startRequest(state.request)
            } else error = NOT_CONNECTED
        }
    }

    private fun send(choice: String) {
        val request = state.request ?: return
        error = null
        isSending = true
        // before sending it, for Showdown's answer to always come after
        answeredRequestIndex = state.requestIndex
        sentRequestIndex = state.requestIndex
        viewModelScope.launch {
            if (!client.choose(roomId, choice, request.rqid)) {
                error = NOT_CONNECTED
                answeredRequestIndex = -1
                startRequest(state.request)
            }
            isSending = false
        }
    }

    /** The message being written in the battle's chat */
    var chatMessage by mutableStateOf("")

    /**
     * Sends [chatMessage] to the battle's chat, where the log shows it as the opponent's. A message starting with `/`
     * is doubled, `//`, which Showdown sends as it is rather than read as a command
     */
    fun sendChat() {
        val message = chatMessage.trim()
        if (message.isEmpty()) return
        viewModelScope.launch {
            if (client.send(roomId, if (message.startsWith("/")) "/$message" else message)) chatMessage = ""
            else error = NOT_CONNECTED
        }
    }

    /** Sends the command of one of Showdown's buttons in the field's log, e.g. accepting the open team sheets */
    fun sendFieldCommand(command: String) {
        viewModelScope.launch { if (!client.send(roomId, command)) error = NOT_CONNECTED }
    }

    /** Turns the timer on, or says the player no longer wants it, telling why when it stays on: Showdown doesn't always */
    fun setTimer(isOn: Boolean) {
        error = if (isOn) null else state.timer.whyStaysOn(userName)
        viewModelScope.launch { if (!client.setTimer(roomId, isOn)) error = NOT_CONNECTED }
    }

    /**
     * Forfeits, staying in the battle: its screen shows its end, from which the player leaves (and later adds notes to
     * the replay)
     */
    fun forfeit() {
        viewModelScope.launch { if (!client.forfeit(roomId)) error = NOT_CONNECTED }
    }

    /** The place of the battle in its best-of set, null when it's not in one */
    val bestOf: BestOfGame? get() = log?.lines?.let(::parseBestOfGame)

    /** Whether there's something to forfeit: the battle, or its best-of set while waiting for the next game */
    val canForfeit: Boolean get() = !isOver || state.nextGame != null && bestOf != null

    // e.g. the connection is down
    private var couldNotForfeitSeries by mutableStateOf(false)

    /**
     * Whether leaving is only by forfeiting: the battle, or its best-of set between two games, as the next one starts on
     * its own within seconds and only this screen opens it. Unless the set couldn't be forfeited, not to be stuck here
     */
    val mustForfeitToLeave: Boolean get() = canForfeit && !(isOver && couldNotForfeitSeries)

    /** Whether the player forfeited the best-of set, which the lines of the battle don't tell once it ended */
    var isSeriesForfeited by mutableStateOf(false)
        private set

    /** As [forfeit], the whole best-of set, during a game or between two: no next game starts */
    fun forfeitSeries() {
        val set = bestOf?.setRoomId ?: return
        viewModelScope.launch {
            if (client.forfeitSeries(set)) isSeriesForfeited = true
            else {
                couldNotForfeitSeries = true
                error = "Couldn't forfeit the series: not connected to it"
            }
        }
    }

    /** Leaves the battle once it ended */
    fun leave(onDone: () -> Unit) {
        viewModelScope.launch {
            client.leaveBattle(roomId)
            onDone()
        }
    }

    /** Says the player is ready for the next game of the best-of set, which then opens on its own */
    fun readyForNextGame() {
        val command = state.nextGame?.command ?: return
        viewModelScope.launch { if (!client.send(roomId, command)) error = NOT_CONNECTED }
    }

    /** Connects again once the client gave up doing it on its own, joining the battle again */
    fun reconnect() = client.connect()

    fun dismissError() {
        error = null
    }

    private companion object {
        const val NOT_CONNECTED = "Not connected to Showdown"
        const val SHORT_TIME_SECONDS = 10
        // Showdown's BEST_OF_IN_BETWEEN_TIME (server/room-battle-bestof.ts)
        const val NEXT_GAME_SECONDS = 40
    }
}

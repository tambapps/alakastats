package com.tambapps.pokemon.alakastats.ui.screen.play

import alakastats.composeapp.generated.resources.Res
import alakastats.composeapp.generated.resources.calculate
import alakastats.composeapp.generated.resources.notes
import alakastats.composeapp.generated.resources.pokeball_icon
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeContentPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.tambapps.pokemon.alakastats.infrastructure.showdown.ShowdownStatus
import com.tambapps.pokemon.alakastats.ui.composables.BackIconButton
import com.tambapps.pokemon.alakastats.ui.composables.HtmlView
import com.tambapps.pokemon.alakastats.ui.screen.teamlytics.tabs.replay.OtsDialog
import com.tambapps.pokemon.alakastats.ui.navigation.AppRoute
import com.tambapps.pokemon.alakastats.ui.navigation.InterceptBack
import com.tambapps.pokemon.alakastats.ui.navigation.LocalAppNavigator
import com.tambapps.pokemon.alakastats.ui.theme.LocalIsCompact
import com.tambapps.pokemon.alakastats.ui.theme.isDarkThemeEnabled
import org.jetbrains.compose.resources.painterResource
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

// the battle of Showdown's field, which scales down to the width it has below 640px
private const val FIELD_ASPECT_RATIO = 640f / 360f
private val FIELD_MAX_WIDTH = 640.dp
private val FIELD_MAX_HEIGHT = 360.dp
// the width from which the page puts the log beside the battle (see liveBattleHtml), below it otherwise
private val LOG_BESIDE_MIN_WIDTH = 900.dp
private val LOG_BELOW_HEIGHT = 160.dp
// past it, the log's lines get long to read: the room goes to the teams below it
private val LOG_MAX_WIDTH = 404.dp
// the margin between the battle and the log beside it in the page (see liveBattleHtml)
private val LOG_GAP = 4.dp
// the width from which the teams get a column of their own, two cards side by side
private val THREE_COLUMNS_MIN_WIDTH = 1450.dp
private val TEAMS_COLUMN_WIDTH = 260.dp

/**
 * A battle on Showdown, full screen: Showdown's own field fed live with the battle's lines, and native buttons to
 * choose. The field is on top and the actions below: on a phone the log replaces the actions from its button, on a
 * wide screen it is beside the field, and the teams beside the actions (in a sheet otherwise). Going back before the
 * end forfeits, after asking, staying on the screen: it shows the end, from which the player leaves. Between two games
 * of a best-of set too, for the next one not to start unseen
 * @param roomId the battle's room
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlayBattleScreen(roomId: String) {
    val navigator = LocalAppNavigator.current
    val viewModel = koinViewModel<PlayBattleViewModel>(key = roomId) { parametersOf(roomId) }
    val isCompact = LocalIsCompact.current
    val dark = isDarkThemeEnabled()
    var showLog by rememberSaveable { mutableStateOf(false) }
    // the message of the chat clicked, to hide its writer's messages or report it
    var chatMessage by remember { mutableStateOf<BattleChatMessage?>(null) }
    val field = remember(roomId) {
        LiveBattleField(
            roomId,
            dark,
            showLog = !isCompact || showLog,
            onCommand = viewModel::sendFieldCommand,
            onChatMessageClick = { message -> if (!viewModel.isMe(message.userId)) chatMessage = message },
        )
    }
    LaunchedEffect(viewModel.hiddenChatUsers) { field.setHiddenChatUsers(viewModel.hiddenChatUsers) }
    // the other players' messages read: those that came while the log was shown
    val chatMessageCount = remember(viewModel.log, viewModel.hiddenChatUsers) { viewModel.othersChatMessageCount }
    var readChatMessageCount by rememberSaveable { mutableIntStateOf(0) }
    LaunchedEffect(isCompact, showLog, chatMessageCount) {
        if (!isCompact || showLog) readChatMessageCount = chatMessageCount
    }
    var askForfeit by remember { mutableStateOf(false) }

    LaunchedEffect(viewModel.log) { viewModel.log?.let(field::update) }
    val mySide = viewModel.mySide
    LaunchedEffect(mySide) { mySide?.let(field::setViewpoint) }
    LaunchedEffect(isCompact, showLog) { field.changeShowLog(!isCompact || showLog) }
    // the next game of a best-of set, once this one ended, opens in place of it
    LaunchedEffect(viewModel) {
        viewModel.battleStarts.collect { nextRoom ->
            if (viewModel.isOver) {
                viewModel.leave {}
                navigator.replaceIfCurrent(AppRoute.PlayBattle(roomId), AppRoute.PlayBattle(nextRoom))
            }
        }
    }

    val leave = { if (viewModel.mustForfeitToLeave) askForfeit = true else viewModel.leave(navigator::pop) }
    InterceptBack(leave)
    // e.g. the battle ended while asking
    val canForfeit = viewModel.canForfeit
    LaunchedEffect(canForfeit) { if (!canForfeit) askForfeit = false }
    if (askForfeit) {
        val game = remember { viewModel.bestOf }
        // between two games of a best-of set, there's only the set to forfeit
        val isBetweenGames = viewModel.isOver
        AlertDialog(
            onDismissRequest = { askForfeit = false },
            title = { Text(if (isBetweenGames) "Leave the series?" else "Forfeit?") },
            text = {
                val secondsLeft = viewModel.nextGameSecondsLeft
                Text(
                    if (game == null) "Your opponent wins the battle."
                    else if (isBetweenGames) {
                        val start = if (secondsLeft != null && secondsLeft > 0) "in ${secondsLeft}s" else "soon"
                        "The next game starts $start. Leaving now forfeits the whole best-of-3."
                    }
                    else "Your opponent wins game ${game.number}, or the whole best-of-3 if you forfeit the series."
                )
            },
            confirmButton = {
                if (!isBetweenGames) TextButton(onClick = {
                    askForfeit = false
                    // staying on the screen, which shows the battle's end
                    viewModel.forfeit()
                }) { Text(if (game == null) "Forfeit" else "Forfeit game", color = MaterialTheme.colorScheme.error) }
                if (game != null) TextButton(onClick = {
                    askForfeit = false
                    viewModel.forfeitSeries()
                }) { Text("Forfeit series", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { askForfeit = false }) { Text(if (isBetweenGames) "Stay" else "Keep playing") } },
        )
    }

    var showTeams by remember { mutableStateOf(false) }
    var shownPokemon by remember { mutableStateOf<TeamMemberRef?>(null) }
    var showOts by remember { mutableStateOf(false) }
    val showPokemon: (TeamMemberRef) -> Unit = { shownPokemon = it }
    var fullCalc by remember { mutableStateOf<FullCalcRequest?>(null) }
    val html = field.html
    BoxWithConstraints(
        Modifier.fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .safeContentPadding()
            .padding(horizontal = if (isCompact) 0.dp else 8.dp),
    ) {
        // wide enough for the log beside the field (see liveBattleHtml), and the teams beside the actions below it
        val width = maxWidth
        val isWide = !isCompact && width >= LOG_BESIDE_MIN_WIDTH
        // as Showdown's "Skip animation": the field as the battle is now, only while it plays a turn
        val skipAnimations = if (field.isAnimating) field::skipAnimations else null
        Column(Modifier.fillMaxSize()) {
            BattleTopBar(
                viewModel,
                onBack = leave,
                onForfeit = { askForfeit = true },
                showLogButton = isCompact,
                showLog = showLog,
                onShowLogChange = { showLog = it },
                hasUnreadChat = chatMessageCount > readChatMessageCount,
                onShowTeams = if (isWide) null else ({ showTeams = true }),
                onShowOts = { showOts = true },
                // the Pokémon whose turn it is, else the first on the field, against the first opponent on the field
                onOpenCalc = viewModel.calc.calcOf(isMine = true, index = -1, viewModel.currentSlotPokemonName() ?: viewModel.calc.mine.firstOrNull { it.isActive }?.key)
                    ?.let { request -> { fullCalc = request } },
            )
            BattleNotices(viewModel)
            val fieldView: @Composable (Modifier) -> Unit = { modifier ->
                if (html != null) {
                    // the end card's dialogs too: the notes, the team to add the replay to
                    val obscured = askForfeit || showTeams || shownPokemon != null || showOts ||
                        viewModel.notesGame != null || viewModel.teamsToPick != null || fullCalc != null ||
                        chatMessage != null
                    HtmlView(html, LIVE_BATTLE_BASE_URL, field.bridge, modifier, obscured = obscured)
                } else Box(modifier, contentAlignment = Alignment.Center) { Waiting("Joining the battle…", Modifier, showsProgress = false) }
            }
            when {
                isCompact -> {
                    fieldView(if (showLog) Modifier.fillMaxWidth().weight(1f) else Modifier.fillMaxWidth().aspectRatio(FIELD_ASPECT_RATIO))
                    // the chat with its log
                    if (showLog) BattleChat(viewModel, Modifier.fillMaxWidth().padding(8.dp))
                    else {
                        BattleActions(
                            viewModel,
                            onLeave = leave,
                            wide = false,
                            onSkipAnimations = skipAnimations,
                            modifier = Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()).padding(12.dp),
                        )
                    }
                }
                // a very wide screen: the teams in a column of their own, as high as the screen, beside the field, its
                // log with the chat under it and the actions below them, which get all the width under the field
                width >= THREE_COLUMNS_MIN_WIDTH -> Row(Modifier.weight(1f).align(Alignment.CenterHorizontally)) {
                    Column(Modifier.width(FIELD_MAX_WIDTH + LOG_MAX_WIDTH).fillMaxHeight()) {
                        fieldView(Modifier.fillMaxWidth().height(FIELD_MAX_HEIGHT))
                        SkipAndChatRow(viewModel, skipAnimations)
                        BattleActions(
                            viewModel,
                            onLeave = leave,
                            wide = true,
                            onSkipAnimations = null,
                            modifier = Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState())
                                .padding(vertical = 12.dp),
                        )
                    }
                    BattleTeams(
                        viewModel,
                        onPokemonClick = showPokemon,
                        modifier = Modifier.width(TEAMS_COLUMN_WIDTH).fillMaxHeight().verticalScroll(rememberScrollState())
                            .padding(start = 16.dp, bottom = 12.dp),
                    )
                }
                // the field and its log as high as the battle, which doesn't grow past 640x360, the log no wider than
                // is easy to read; below them, the actions under the field, the chat and the teams under the log.
                // Centered: on a screen wider than all of it, the room left is on both sides
                isWide -> Column(
                    Modifier.widthIn(max = FIELD_MAX_WIDTH + LOG_MAX_WIDTH).weight(1f).align(Alignment.CenterHorizontally)
                ) {
                    fieldView(Modifier.fillMaxWidth().height(FIELD_MAX_HEIGHT))
                    SkipAndChatRow(viewModel, skipAnimations)
                    Row(Modifier.fillMaxWidth().weight(1f)) {
                        BattleActions(
                            viewModel,
                            onLeave = leave,
                            wide = true,
                            onSkipAnimations = null,
                            modifier = Modifier.width(FIELD_MAX_WIDTH).fillMaxHeight().verticalScroll(rememberScrollState())
                                .padding(vertical = 12.dp),
                        )
                        BattleTeams(
                            viewModel,
                            onPokemonClick = showPokemon,
                            modifier = Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState())
                                .padding(start = LOG_GAP + 12.dp, top = 12.dp, bottom = 12.dp),
                        )
                    }
                }
                // a tablet in portrait: the log below the field, the chat under it, the teams in a sheet
                else -> {
                    fieldView(Modifier.fillMaxWidth().height(minOf(width, FIELD_MAX_WIDTH) / FIELD_ASPECT_RATIO + LOG_BELOW_HEIGHT))
                    BattleChat(viewModel, Modifier.fillMaxWidth().padding(8.dp))
                    Box(Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()), contentAlignment = Alignment.TopCenter) {
                        BattleActions(
                            viewModel,
                            onLeave = leave,
                            wide = true,
                            onSkipAnimations = skipAnimations,
                            modifier = Modifier.widthIn(max = FIELD_MAX_WIDTH).fillMaxWidth().padding(vertical = 12.dp),
                        )
                    }
                }
            }
        }
    }
    if (showTeams) {
        ModalBottomSheet(onDismissRequest = { showTeams = false }) {
            BattleTeams(
                viewModel,
                onPokemonClick = showPokemon,
                modifier = Modifier.verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
            )
        }
    }
    shownPokemon?.let { ref ->
        val calcPokemonName = viewModel.team(ref.isMine).getOrNull(ref.index)?.name
        TeamPokemonDialog(
            viewModel,
            ref,
            onDismiss = { shownPokemon = null },
            // the full calc, filled from the battle, on this Pokémon against one of the other side on the field
            onOpenCalc = viewModel.calc.calcOf(ref.isMine, ref.index, calcPokemonName)?.let { request ->
                {
                    shownPokemon = null
                    showTeams = false
                    fullCalc = request
                }
            },
        )
    }
    fullCalc?.let { request ->
        FullCalcDialog(viewModel.calc, request, onDismiss = { fullCalc = null }) {
            // the time left to choose, not to forget it while calculating
            if (!viewModel.isOver) TimerChip(viewModel)
        }
    }
    chatMessage?.let { message ->
        ChatMessageDialog(
            message,
            roomId,
            onHide = { viewModel.hideChatFrom(message.name) },
            onDismiss = { chatMessage = null },
        )
    }
    val opponentSheet = viewModel.opponentSheet
    if (showOts && opponentSheet != null) {
        OtsDialog(
            playerName = viewModel.opponentName ?: "Opponent",
            format = viewModel.format,
            ots = opponentSheet.toOpenTeamSheet(),
            onDismissRequest = { showOts = false },
        )
    }
}

/**
 * Under the field and its log beside it: the button skipping the field's animations at the field's right, while it
 * plays a turn (its room always kept, not to move what's below), and the chat under the log, on the same line
 */
@Composable
private fun SkipAndChatRow(viewModel: PlayBattleViewModel, onSkipAnimations: (() -> Unit)?) {
    Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.width(FIELD_MAX_WIDTH + LOG_GAP), contentAlignment = Alignment.CenterEnd) {
            if (onSkipAnimations != null) TextButton(onClick = onSkipAnimations) { Text("Skip animation") }
        }
        BattleChat(viewModel, Modifier.weight(1f))
    }
}

@Composable
private fun BattleTopBar(
    viewModel: PlayBattleViewModel,
    onBack: () -> Unit,
    onForfeit: () -> Unit,
    showLogButton: Boolean,
    showLog: Boolean,
    onShowLogChange: (Boolean) -> Unit,
    hasUnreadChat: Boolean,
    onShowTeams: (() -> Unit)?,
    onShowOts: () -> Unit,
    onOpenCalc: (() -> Unit)?,
) {
    // no title: the field already shows the players and the turn
    Row(Modifier.fillMaxWidth().padding(end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        BackIconButton(onClick = onBack)
        // apart from the buttons used during a turn
        if (viewModel.canForfeit) TextButton(onClick = onForfeit) { Text("Forfeit", color = MaterialTheme.colorScheme.error) }
        Spacer(Modifier.weight(1f))
        // the opponent's whole open team sheet at once, rather than a Pokémon at a time
        if (viewModel.opponentSheet != null) TextButton(onClick = onShowOts) { Text("OTS") }
        // the full damage calc, filled from the battle
        if (onOpenCalc != null && !viewModel.isOver) {
            IconButton(onClick = onOpenCalc) {
                Icon(painterResource(Res.drawable.calculate), contentDescription = "Damage calc", modifier = Modifier.size(24.dp))
            }
        }
        if (!viewModel.isOver) TimerChip(viewModel)
        if (onShowTeams != null) {
            IconButton(onClick = onShowTeams) {
                Icon(painterResource(Res.drawable.pokeball_icon), contentDescription = "Show the teams", modifier = Modifier.size(24.dp))
            }
        }
        if (showLogButton) {
            IconToggleButton(checked = showLog, onCheckedChange = onShowLogChange) {
                // a dot, as a notification's: a message of the chat came while the log was hidden
                BadgedBox(badge = { if (hasUnreadChat) Badge() }) {
                    Icon(
                        painterResource(Res.drawable.notes),
                        contentDescription = when {
                            showLog -> "Hide the log"
                            hasUnreadChat -> "Show the log, new messages in the chat"
                            else -> "Show the log"
                        },
                        modifier = Modifier.size(24.dp),
                    )
                }
            }
        }
    }
}

/**
 * What goes wrong, a line each, as long as it does: the connection being down, the opponent's too, and why Showdown
 * refused something. Above the field, to be seen on a phone with the log shown too, which replaces the actions
 */
@Composable
private fun BattleNotices(viewModel: PlayBattleViewModel) {
    val status by viewModel.status.collectAsState()
    when (val current = status) {
        // trying again isn't a reconnection for the client, but the battle had begun
        is ShowdownStatus.Connecting -> if (current.isReconnection || viewModel.log != null) BattleNotice("Reconnecting to Showdown…")
        // it no longer tries on its own
        is ShowdownStatus.Failed -> BattleNotice(current.message, "Try again", viewModel::reconnect)
        else -> Unit
    }
    viewModel.opponentDisconnection?.let { BattleNotice(it) }
    viewModel.error?.let { BattleNotice(it, "OK", viewModel::dismissError) }
}

@Composable
private fun BattleNotice(text: String, action: String? = null, onAction: () -> Unit = {}) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(
            text,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.error,
            textAlign = TextAlign.Center,
            modifier = Modifier.weight(1f),
        )
        if (action != null) TextButton(onClick = onAction) { Text(action) }
    }
}

/**
 * The timer: off, or the seconds the player has left this turn, in bold on a bright red when they must hurry. A click
 * turns it on, or asks to turn it off (Showdown keeps it on while the opponent wants it)
 */
@Composable
private fun TimerChip(viewModel: PlayBattleViewModel) {
    val isOn = viewModel.state.timer.isOn
    val secondsLeft = viewModel.timerSecondsLeft
    val isTimeShort = viewModel.isTimeShort
    FilterChip(
        selected = isOn,
        onClick = { viewModel.setTimer(!isOn) },
        label = {
            Text(
                when {
                    !isOn -> "Timer"
                    secondsLeft != null -> "⏱ ${secondsLeft}s"
                    else -> "Timer on"
                },
                fontWeight = if (isTimeShort) FontWeight.Bold else null,
            )
        },
        colors = if (isTimeShort) FilterChipDefaults.filterChipColors(
            selectedContainerColor = SHORT_TIME_COLOR,
            selectedLabelColor = Color.White,
        ) else FilterChipDefaults.filterChipColors(),
    )
}

private val SHORT_TIME_COLOR = Color(0xFFD50000)

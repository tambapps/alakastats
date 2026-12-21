package com.tambapps.pokemon.alakastats.ui.screen.play

import alakastats.composeapp.generated.resources.Res
import alakastats.composeapp.generated.resources.notes
import alakastats.composeapp.generated.resources.pokeball_icon
import alakastats.composeapp.generated.resources.skip_next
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
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.tambapps.pokemon.alakastats.infrastructure.showdown.BattleTimer
import com.tambapps.pokemon.alakastats.ui.composables.BackIconButton
import com.tambapps.pokemon.alakastats.ui.composables.HtmlView
import com.tambapps.pokemon.alakastats.ui.screen.teamlytics.tabs.replay.OtsDialog
import com.tambapps.pokemon.alakastats.ui.navigation.AppRoute
import com.tambapps.pokemon.alakastats.ui.navigation.InterceptBack
import com.tambapps.pokemon.alakastats.ui.navigation.LocalAppNavigator
import com.tambapps.pokemon.alakastats.ui.theme.LocalIsCompact
import com.tambapps.pokemon.alakastats.ui.theme.isDarkThemeEnabled
import kotlinx.coroutines.delay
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
 * end forfeits, after asking, staying on the screen: it shows the end, from which the player leaves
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
    val field = remember(roomId) {
        LiveBattleField(roomId, dark, showLog = !isCompact || showLog, onCommand = viewModel::sendFieldCommand)
    }
    var askForfeit by remember { mutableStateOf(false) }

    LaunchedEffect(viewModel.log) { viewModel.log?.let(field::update) }
    val mySide = viewModel.mySide
    LaunchedEffect(mySide) { mySide?.let(field::setViewpoint) }
    LaunchedEffect(isCompact, showLog) { field.changeShowLog(!isCompact || showLog) }
    // the next game of a best-of set, once this one ended, opens in place of it
    LaunchedEffect(viewModel) {
        viewModel.battleStarts.collect { nextRoom ->
            if (viewModel.state.isEnded) {
                viewModel.leave {}
                navigator.replaceIfCurrent(AppRoute.PlayBattle(roomId), AppRoute.PlayBattle(nextRoom))
            }
        }
    }

    val leave = { viewModel.leave(navigator::pop) }
    val onBack = { if (viewModel.state.isEnded) leave() else askForfeit = true }
    InterceptBack(onBack)
    if (askForfeit) {
        AlertDialog(
            onDismissRequest = { askForfeit = false },
            title = { Text("Forfeit?") },
            text = { Text("Your opponent wins the battle.") },
            confirmButton = {
                TextButton(onClick = {
                    askForfeit = false
                    // staying on the screen, which shows the battle's end
                    viewModel.forfeit()
                }) { Text("Forfeit", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { askForfeit = false }) { Text("Keep playing") } },
        )
    }

    var showTeams by remember { mutableStateOf(false) }
    var shownPokemon by remember { mutableStateOf<TeamMemberRef?>(null) }
    var showOts by remember { mutableStateOf(false) }
    val showPokemon: (TeamMemberRef) -> Unit = { shownPokemon = it }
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
        Column(Modifier.fillMaxSize()) {
            BattleTopBar(
                viewModel,
                onBack = onBack,
                onForfeit = { askForfeit = true },
                showLogButton = isCompact,
                showLog = showLog,
                onShowLogChange = { showLog = it },
                onShowTeams = if (isWide) null else ({ showTeams = true }),
                onSkipAnimations = field::skipAnimations,
                onShowOts = { showOts = true },
            )
            val fieldView: @Composable (Modifier) -> Unit = { modifier ->
                if (html != null) {
                    // the end card's dialogs too: the notes, the team to add the replay to
                    val obscured = askForfeit || showTeams || shownPokemon != null || showOts ||
                        viewModel.notesGame != null || viewModel.teamsToPick != null
                    HtmlView(html, LIVE_BATTLE_BASE_URL, field.bridge, modifier, obscured = obscured)
                } else Box(modifier, contentAlignment = Alignment.Center) { Waiting("Joining the battle…", Modifier) }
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
                            modifier = Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()).padding(12.dp),
                        )
                    }
                }
                // a very wide screen: the teams in a column of their own, as high as the screen, beside the field, its
                // log with the chat under it and the actions below them, which get all the width under the field
                width >= THREE_COLUMNS_MIN_WIDTH -> Row(Modifier.weight(1f).align(Alignment.CenterHorizontally)) {
                    Column(Modifier.width(FIELD_MAX_WIDTH + LOG_MAX_WIDTH).fillMaxHeight()) {
                        fieldView(Modifier.fillMaxWidth().height(FIELD_MAX_HEIGHT))
                        BattleChat(viewModel, Modifier.fillMaxWidth().padding(start = FIELD_MAX_WIDTH + LOG_GAP, top = 8.dp))
                        BattleActions(
                            viewModel,
                            onLeave = leave,
                            wide = true,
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
                    Row(Modifier.fillMaxWidth().weight(1f)) {
                        BattleActions(
                            viewModel,
                            onLeave = leave,
                            wide = true,
                            modifier = Modifier.width(FIELD_MAX_WIDTH).fillMaxHeight().verticalScroll(rememberScrollState())
                                .padding(vertical = 12.dp),
                        )
                        Column(Modifier.weight(1f).fillMaxHeight().padding(start = LOG_GAP)) {
                            BattleChat(viewModel, Modifier.fillMaxWidth().padding(top = 8.dp))
                            BattleTeams(
                                viewModel,
                                onPokemonClick = showPokemon,
                                modifier = Modifier.weight(1f).verticalScroll(rememberScrollState())
                                    .padding(start = 12.dp, top = 12.dp, bottom = 12.dp),
                            )
                        }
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
    shownPokemon?.let { ref -> TeamPokemonDialog(viewModel, ref, onDismiss = { shownPokemon = null }) }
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

@Composable
private fun BattleTopBar(
    viewModel: PlayBattleViewModel,
    onBack: () -> Unit,
    onForfeit: () -> Unit,
    showLogButton: Boolean,
    showLog: Boolean,
    onShowLogChange: (Boolean) -> Unit,
    onShowTeams: (() -> Unit)?,
    onSkipAnimations: () -> Unit,
    onShowOts: () -> Unit,
) {
    val state = viewModel.state
    // no title: the field already shows the players and the turn
    Row(Modifier.fillMaxWidth().padding(end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        BackIconButton(onClick = onBack)
        Spacer(Modifier.weight(1f))
        // the opponent's whole open team sheet at once, rather than a Pokémon at a time
        if (viewModel.opponentSheet != null) TextButton(onClick = onShowOts) { Text("OTS") }
        // as Showdown's "Skip animation": the field as the battle is now, not to miss a turn while it plays
        IconButton(onClick = onSkipAnimations) {
            Icon(painterResource(Res.drawable.skip_next), contentDescription = "Skip the animations", modifier = Modifier.size(24.dp))
        }
        if (!state.isEnded) {
            TimerChip(state.timer, onToggle = { viewModel.setTimer(!state.timer.isOn) })
            TextButton(onClick = onForfeit) { Text("Forfeit", color = MaterialTheme.colorScheme.error) }
        }
        if (onShowTeams != null) {
            IconButton(onClick = onShowTeams) {
                Icon(painterResource(Res.drawable.pokeball_icon), contentDescription = "Show the teams", modifier = Modifier.size(24.dp))
            }
        }
        if (showLogButton) {
            IconToggleButton(checked = showLog, onCheckedChange = onShowLogChange) {
                Icon(painterResource(Res.drawable.notes), contentDescription = if (showLog) "Hide the log" else "Show the log", modifier = Modifier.size(24.dp))
            }
        }
    }
}

/**
 * The timer: off, or the seconds the player has left this turn, counted down from what Showdown last said. A click
 * turns it on, or asks to turn it off (Showdown keeps it on while the opponent wants it)
 */
@Composable
private fun TimerChip(timer: BattleTimer, onToggle: () -> Unit) {
    var secondsLeft by remember { mutableIntStateOf(timer.secondsLeft ?: 0) }
    LaunchedEffect(timer.secondsLeftIndex, timer.isOn) {
        secondsLeft = timer.secondsLeft ?: return@LaunchedEffect
        while (timer.isOn && secondsLeft > 0) {
            delay(1000)
            secondsLeft--
        }
    }
    FilterChip(
        selected = timer.isOn,
        onClick = onToggle,
        label = {
            Text(
                when {
                    !timer.isOn -> "Timer"
                    timer.secondsLeft != null -> "⏱ ${secondsLeft}s"
                    else -> "Timer on"
                }
            )
        },
    )
}

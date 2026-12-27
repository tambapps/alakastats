package com.tambapps.pokemon.alakastats.ui.screen.play

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.tambapps.pokemon.MoveName
import com.tambapps.pokemon.PokemonName
import com.tambapps.pokemon.alakastats.infrastructure.showdown.ActiveRequest
import com.tambapps.pokemon.alakastats.infrastructure.showdown.BattleRequest
import com.tambapps.pokemon.alakastats.infrastructure.showdown.MegaEvolution
import com.tambapps.pokemon.alakastats.ui.composables.BackIconButton
import com.tambapps.pokemon.alakastats.infrastructure.showdown.RequestMove
import com.tambapps.pokemon.alakastats.infrastructure.showdown.RequestPokemon
import com.tambapps.pokemon.alakastats.infrastructure.showdown.TurnChoices
import com.tambapps.pokemon.alakastats.infrastructure.showdown.selectableTargets
import com.tambapps.pokemon.alakastats.infrastructure.showdown.validTargets
import com.tambapps.pokemon.alakastats.ui.composables.LOOSE_COLOR
import com.tambapps.pokemon.alakastats.ui.composables.MegaSwitch
import com.tambapps.pokemon.alakastats.ui.composables.WIN_COLOR
import com.tambapps.pokemon.alakastats.ui.service.MoveSpecImages
import com.tambapps.pokemon.alakastats.ui.service.PokemonSprite

/**
 * What the player can do now, built from Showdown's request: bring their team at team preview, pick each active
 * Pokémon's move (its target in doubles, mega evolving) or switch, send a Pokémon in after a KO. Then waiting for the
 * opponent, and the result at the end
 * @param onLeave goes back to the lobby once the battle ended
 * @param wide whether to put the moves and the switches side by side
 * @param onSkipAnimations skips the turn the field is playing, null when it plays none: a button in the top corner,
 * over the actions rather than above them, not to move them each turn. Null too when the screen shows it elsewhere
 * (by the chat, on wide screens)
 */
@Composable
fun BattleActions(
    viewModel: PlayBattleViewModel,
    onLeave: () -> Unit,
    wide: Boolean,
    onSkipAnimations: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    Box(modifier) {
        BattleActionsContent(viewModel, onLeave, wide, Modifier.fillMaxWidth())
        if (onSkipAnimations != null) {
            TextButton(onClick = onSkipAnimations, modifier = Modifier.align(Alignment.TopEnd)) { Text("Skip animation") }
        }
    }
}

@Composable
private fun BattleActionsContent(viewModel: PlayBattleViewModel, onLeave: () -> Unit, wide: Boolean, modifier: Modifier) {
    val state = viewModel.state
    val request = state.request
    Column(modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        viewModel.error?.let { error ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(error, color = MaterialTheme.colorScheme.error, modifier = Modifier.weight(1f))
                TextButton(onClick = viewModel::dismissError) { Text("OK") }
            }
        }
        when {
            state.isEnded -> BattleEnd(viewModel, onLeave)
            viewModel.isLost -> Column(
                Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    "This battle ended while you were disconnected, and Showdown closed it: its result and its replay aren't available here",
                    textAlign = TextAlign.Center,
                )
                OutlinedButton(onClick = onLeave) { Text("Back to the lobby") }
            }
            request == null -> Waiting("Waiting for the battle to start…", Modifier.fillMaxWidth(), showsProgress = false)
            viewModel.isSending -> Waiting("Sending…", Modifier.fillMaxWidth(), showsProgress = false)
            viewModel.isWaiting -> {
                Waiting("Waiting for the opponent…", Modifier.fillMaxWidth(), showsProgress = false)
                if (viewModel.canUndo) {
                    OutlinedButton(onClick = viewModel::undo, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                        Text("Undo")
                    }
                }
            }
            request.kind == BattleRequest.Kind.TEAM_PREVIEW -> TeamPreview(viewModel, request)
            else -> viewModel.turnChoices?.let { TurnActions(viewModel, it, wide) }
        }
    }
}

@Composable
private fun BattleEnd(viewModel: PlayBattleViewModel, onLeave: () -> Unit) {
    val state = viewModel.state
    val hasWon = viewModel.hasWon
    val (title, color) = when {
        state.isTie -> "It's a tie" to MaterialTheme.colorScheme.onSurface
        hasWon == true -> "You won!" to WIN_COLOR
        else -> "${state.winner} won" to LOOSE_COLOR
    }
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(title, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, color = color)
        BattleReplays(viewModel, Modifier.fillMaxWidth())
        val nextGame = state.nextGame
        if (nextGame == null && viewModel.isSeriesForfeited) Text("You forfeited the series")
        if (nextGame != null) {
            if (nextGame.command != null) {
                Button(onClick = viewModel::readyForNextGame) { Text("Ready for the next game") }
            } else Waiting("Waiting for the opponent to be ready…", Modifier.fillMaxWidth(), showsProgress = false)
            // ready or not
            val secondsLeft = viewModel.nextGameSecondsLeft
            Text(
                when {
                    secondsLeft == null -> "The next game soon starts on its own"
                    secondsLeft > 0 -> "The next game starts on its own in ${secondsLeft}s"
                    else -> "The next game is about to start"
                },
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center,
            )
        }
        OutlinedButton(onClick = onLeave) { Text("Back to the lobby") }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TeamPreview(viewModel: PlayBattleViewModel, request: BattleRequest) {
    val order = viewModel.teamOrder
    val leads = request.activeCount
    Text(
        "Choose the ${request.teamSize} Pokémon to bring, in order: the first $leads lead",
        style = MaterialTheme.typography.titleMedium,
    )
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        request.side.pokemon.forEachIndexed { index, pokemon ->
            val position = order.indexOf(index + 1)
            PokemonChoice(
                pokemon,
                selected = position >= 0,
                badge = if (position >= 0) "${position + 1}" else null,
                onClick = { viewModel.toggleTeamMember(index + 1) },
            )
        }
    }
    Button(
        onClick = viewModel::confirmTeam,
        enabled = order.size == request.teamSize,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(if (order.size == request.teamSize) "Bring them" else "${order.size} / ${request.teamSize} chosen")
    }
}

@Composable
private fun TurnActions(viewModel: PlayBattleViewModel, turn: TurnChoices, wide: Boolean) {
    val slot = turn.currentSlot ?: return
    val request = turn.request
    val pokemon = request.side.pokemon.getOrNull(slot)
    val slots = turn.slotsToChoose
    val step = slots.indexOf(slot)
    val pendingMove = viewModel.pendingMove
    // back to the previous Pokémon's choice, before the question as a step back
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (step > 0) BackIconButton(onClick = viewModel::previousSlot)
        Column(Modifier.weight(1f)) {
            val question = when {
                turn.isReviving(slot) -> "Choose the Pokémon ${pokemon?.name} revives"
                request.kind == BattleRequest.Kind.FORCE_SWITCH -> "Send a Pokémon in for ${pokemon?.name ?: "slot ${slot + 1}"}"
                else -> "What will ${pokemon?.name} do?"
            }
            Text(question, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            if (slots.size > 1) Text("${step + 1} / ${slots.size}", style = MaterialTheme.typography.bodySmall)
        }
    }

    if (pendingMove != null) {
        TargetChoice(viewModel, pendingMove, slot, request.activeCount)
        return
    }
    val switches = @Composable { SwitchChoices(viewModel, turn, slot) }
    when {
        request.kind != BattleRequest.Kind.MOVE -> switches()
        // attacking or switching at a glance, without scrolling
        wide -> Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                MegaEvolutionChoice(viewModel, turn, slot)
                MoveGrid(viewModel, request.active.getOrNull(slot))
            }
            Column(Modifier.width(SWITCH_COLUMN_WIDTH), verticalArrangement = Arrangement.spacedBy(8.dp)) { switches() }
        }
        else -> {
            MegaEvolutionChoice(viewModel, turn, slot)
            MoveGrid(viewModel, request.active.getOrNull(slot))
            switches()
        }
    }
}

/** Mega evolving with the move to choose, above the moves it goes with, as Showdown's checkbox below them */
@Composable
private fun MegaEvolutionChoice(viewModel: PlayBattleViewModel, turn: TurnChoices, slot: Int) {
    val megaEvolution = turn.megaEvolution(slot) ?: return
    val species = turn.request.side.pokemon.getOrNull(slot)?.species
    val mega = when (megaEvolution) {
        MegaEvolution.MEGA -> species?.let { "Mega $it" }
        MegaEvolution.MEGA_X -> species?.let { "Mega $it X" }
        MegaEvolution.MEGA_Y -> species?.let { "Mega $it Y" }
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        MegaSwitch(viewModel.megaEvolve, onCheckedChange = { viewModel.megaEvolve = it })
        Text(
            if (mega != null) "Mega Evolve into $mega" else "Mega Evolve",
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(start = 4.dp),
        )
    }
}

// two Pokémon to switch to side by side, as many as a double battle of four leaves
private val SWITCH_COLUMN_WIDTH = 216.dp

@Composable
private fun MoveGrid(viewModel: PlayBattleViewModel, active: ActiveRequest?) {
    active?.moves?.chunked(2)?.forEachIndexed { row, moves ->
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            moves.forEachIndexed { column, move ->
                MoveButton(move, onClick = { viewModel.chooseMove(row * 2 + column + 1) }, modifier = Modifier.weight(1f))
            }
            if (moves.size == 1) Spacer(Modifier.weight(1f))
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SwitchChoices(viewModel: PlayBattleViewModel, turn: TurnChoices, slot: Int) {
    val request = turn.request
    val pokemon = request.side.pokemon.getOrNull(slot)
    val candidates = turn.switchCandidates(slot)
    if (request.kind == BattleRequest.Kind.MOVE) {
        Text("Switch", style = MaterialTheme.typography.titleSmall)
        if (candidates.isEmpty()) {
            val isTrapped = request.active.getOrNull(slot)?.trapped == true
            Text(if (isTrapped) "${pokemon?.name} can't switch out" else "No Pokémon to switch to", style = MaterialTheme.typography.bodySmall)
        }
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        for (candidate in candidates) {
            val benched = request.side.pokemon[candidate - 1]
            // a fainted one too, to revive
            PokemonChoice(benched, selected = false, badge = null, enabled = true, onClick = { viewModel.chooseSwitch(candidate) })
        }
    }
    if (turn.canPass(slot)) OutlinedButton(onClick = viewModel::passSlot) { Text("Leave this slot empty") }
}

@Composable
private fun TargetChoice(viewModel: PlayBattleViewModel, move: PendingMove, slot: Int, activeCount: Int) {
    val mySide = viewModel.mySide ?: "p1"
    Text("${move.name} on:", style = MaterialTheme.typography.titleSmall)
    val targets = validTargets(move.targetType, slot, activeCount)
    val selectable = selectableTargets(targets) { viewModel.state.targetAt(it, mySide)?.isFainted == true }
    // the foes on a row, then the player's side, as on the field
    for (row in listOf(targets.filter { it > 0 }.sortedDescending(), targets.filter { it < 0 }.sortedDescending())) {
        if (row.isEmpty()) continue
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (target in row) {
                val pokemon = viewModel.state.targetAt(target, mySide)
                val label = when {
                    pokemon == null -> if (target > 0) "Foe ${target}" else "Ally"
                    target == -(slot + 1) -> "${pokemon.name} (itself)"
                    pokemon.isFainted -> "${pokemon.name} (fainted)"
                    else -> pokemon.name
                }
                OutlinedButton(
                    onClick = { viewModel.chooseTarget(target) },
                    enabled = target in selectable,
                    modifier = Modifier.weight(1f),
                    border = BorderStroke(1.dp, if (target > 0) LOOSE_COLOR else WIN_COLOR),
                ) {
                    if (pokemon != null) PokemonSprite(PokemonName(pokemon.species), Modifier.size(32.dp))
                    Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 4.dp))
                }
            }
        }
    }
    TextButton(onClick = viewModel::cancelTarget) { Text("Cancel") }
}

@Composable
private fun MoveButton(move: RequestMove, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val isEnabled = !move.disabled
    OutlinedButton(
        onClick = onClick,
        enabled = isEnabled,
        modifier = modifier,
        shape = RoundedCornerShape(8.dp),
        contentPadding = ButtonDefaults.ContentPadding,
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(20.dp).alpha(if (isEnabled) 1f else 0.4f)) { MoveSpecImages(MoveName(move.name), Modifier.size(20.dp)) }
            Text(
                move.name,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).padding(horizontal = 6.dp),
            )
            if (move.pp != null && move.maxPp != null) {
                Text("${move.pp}/${move.maxPp}", style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}

@Composable
private fun PokemonChoice(
    pokemon: RequestPokemon,
    selected: Boolean,
    badge: String?,
    enabled: Boolean = !pokemon.isFainted,
    onClick: () -> Unit,
) {
    OutlinedCard(
        onClick = onClick,
        enabled = enabled,
        border = BorderStroke(if (selected) 2.dp else 1.dp, if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.width(104.dp),
    ) {
        Box {
            Column(Modifier.padding(6.dp).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                PokemonSprite(PokemonName(pokemon.species), Modifier.size(48.dp))
                Text(pokemon.name, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelLarge)
                val condition = listOf(pokemon.hp, pokemon.status.uppercase()).filter { it.isNotEmpty() }.joinToString(" ")
                Text(if (pokemon.isFainted) "Fainted" else condition, style = MaterialTheme.typography.labelSmall)
            }
            if (badge != null) {
                Text(
                    badge,
                    color = MaterialTheme.colorScheme.onPrimary,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.align(Alignment.TopStart).padding(4.dp)
                        .size(20.dp)
                        .background(MaterialTheme.colorScheme.primary, CircleShape)
                        .padding(top = 1.dp),
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

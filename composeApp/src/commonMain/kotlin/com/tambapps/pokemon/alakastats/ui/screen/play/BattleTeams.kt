package com.tambapps.pokemon.alakastats.ui.screen.play

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.tambapps.pokemon.AbilityName
import com.tambapps.pokemon.ItemName
import com.tambapps.pokemon.MoveName
import com.tambapps.pokemon.Nature
import com.tambapps.pokemon.PokemonName
import com.tambapps.pokemon.alakastats.domain.model.OpenTeamSheet
import com.tambapps.pokemon.alakastats.domain.model.applyChoiceScarf
import com.tambapps.pokemon.alakastats.domain.model.championsSpeedRange
import com.tambapps.pokemon.alakastats.domain.model.isHoldingChoiceScarf
import com.tambapps.pokemon.alakastats.domain.model.OtsPokemon
import com.tambapps.pokemon.alakastats.infrastructure.showdown.TeamPokemon
import com.tambapps.pokemon.alakastats.infrastructure.showdown.TeamSheetPokemon
import com.tambapps.pokemon.alakastats.infrastructure.showdown.sheetOf
import com.tambapps.pokemon.alakastats.ui.screen.damagecalc.natureText
import com.tambapps.pokemon.alakastats.ui.service.ItemImage
import com.tambapps.pokemon.alakastats.ui.service.MoveSpecImages
import com.tambapps.pokemon.alakastats.ui.service.PokemonSprite
import kotlin.math.roundToInt

/**
 * Both teams, as the Pokémon games' team screen: each Pokémon's HP and status, which are on the field, which fainted.
 * The player's from Showdown's request (exact HP), the opponent's from the battle (HP in %, the Pokémon not sent out
 * yet dimmed). A click on one shows all that is known of it, see [TeamPokemonDialog]
 */
@Composable
fun BattleTeams(viewModel: PlayBattleViewModel, onPokemonClick: (TeamMemberRef) -> Unit, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(16.dp)) {
        TeamSection("Your team", viewModel.team(isMine = true), exactHp = true) { onPokemonClick(TeamMemberRef(true, it)) }
        TeamSection(
            viewModel.opponentName?.let { "$it's team" } ?: "Opponent's team",
            viewModel.team(isMine = false),
            exactHp = false,
        ) { onPokemonClick(TeamMemberRef(false, it)) }
    }
}

/** A sheet Showdown showed as the app's open team sheet, to show it as the replays' ones */
fun List<TeamSheetPokemon>.toOpenTeamSheet() = OpenTeamSheet(
    map { pokemon ->
        OtsPokemon(
            name = PokemonName(pokemon.species),
            item = ItemName(pokemon.item.orEmpty()),
            ability = AbilityName(pokemon.ability.orEmpty()),
            moves = pokemon.moves.map(::MoveName),
            level = 50,
            teraType = null,
            nature = Nature.entries.find { it.name.equals(pokemon.nature, ignoreCase = true) },
        )
    }
)

/** A Pokémon of [BattleTeams]: the player's or the opponent's, by its index in its team */
data class TeamMemberRef(val isMine: Boolean, val index: Int)

private val PlayBattleViewModel.opponentSide get() = if ((mySide ?: "p1") == "p1") "p2" else "p1"

/**
 * The player's team is the request's, the Pokémon they brought with their exact HP, with what the battle revealed of
 * them; the opponent's all those team preview showed
 */
internal fun PlayBattleViewModel.team(isMine: Boolean): List<TeamPokemon> {
    val mySide = mySide ?: "p1"
    if (!isMine) return state.teams[opponentSide].orEmpty()
    val seen = state.teams[mySide].orEmpty()
    return state.request?.side?.pokemon?.map { requested ->
        val revealed = seen.find { it.name == requested.name }
        TeamPokemon(
            species = requested.species,
            name = requested.name,
            condition = requested.condition,
            isRevealed = true,
            isActive = requested.isActive,
            speed = requested.speed,
            moves = revealed?.moves.orEmpty(),
            item = revealed?.item,
            isItemUsed = revealed?.isItemUsed == true,
            ability = revealed?.ability,
        )
    } ?: seen
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TeamSection(title: String, team: List<TeamPokemon>, exactHp: Boolean, onClick: (Int) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (team.isEmpty()) Text("Not known yet", style = MaterialTheme.typography.bodySmall)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            team.forEachIndexed { index, pokemon -> TeamMemberCard(pokemon, exactHp, onClick = { onClick(index) }) }
        }
    }
}

/**
 * All that is known of a Pokémon of the teams: its HP and status, then its team sheet (the player's own team, the
 * opponent's open team sheet) or else what the battle revealed (moves used, item, ability)
 * @param onOpenCalc opens the damage calc on this Pokémon, with its nickname, null when it can't yet
 */
@Composable
fun TeamPokemonDialog(viewModel: PlayBattleViewModel, ref: TeamMemberRef, onDismiss: () -> Unit, onOpenCalc: ((String?) -> Unit)?) {
    val pokemon = viewModel.team(ref.isMine).getOrNull(ref.index) ?: return
    val sheets = if (ref.isMine) viewModel.mySheet else viewModel.state.sheets[viewModel.opponentSide].orEmpty()
    // the player's Pokémon always have one: Showdown's request's, without the nature
    val sheet = sheets.sheetOf(pokemon.species) ?: if (ref.isMine) viewModel.requestSheetOf(pokemon.name) else null
    val species = pokemon.species.removeSuffix("-*")
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } },
        dismissButton = onOpenCalc?.let { open -> { TextButton(onClick = { open(pokemon.name) }) { Text("Damage calc") } } },
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                PokemonSprite(PokemonName(species), Modifier.size(56.dp))
                Column(Modifier.padding(start = 8.dp)) {
                    Text(pokemon.name ?: species, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (pokemon.name != null && pokemon.name != species) {
                        Text(species, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(hpText(pokemon, ref.isMine), style = MaterialTheme.typography.titleSmall)
                    when {
                        pokemon.isFainted -> Text("Fainted", style = MaterialTheme.typography.labelMedium)
                        pokemon.status.isNotEmpty() -> StatusBadge(pokemon.status)
                    }
                    if (!pokemon.isRevealed) Text("Not seen yet", style = MaterialTheme.typography.labelMedium)
                }
                HpBar(pokemon.hpFraction)
                Text(
                    when {
                        ref.isMine -> "Your team's sheet"
                        sheet != null -> "Open team sheet"
                        else -> "Revealed so far"
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
                // the battle's first: it may have got another one since the sheet (Trick)
                val item = pokemon.item ?: sheet?.item
                InfoLine("Item") {
                    if (item != null) ItemImage(ItemName(item), Modifier.size(24.dp).padding(end = 4.dp))
                    Text(
                        when {
                            item == null -> "Not revealed"
                            pokemon.isItemUsed -> "$item (used)"
                            else -> item
                        }
                    )
                }
                InfoLine("Ability") {
                    Text(megaAbilityOf(pokemon.species) ?: sheet?.ability ?: pokemon.ability ?: "Not revealed")
                }
                sheet?.nature?.let { name ->
                    // with its boosted and lowered stats when the name is one
                    val nature = Nature.entries.find { it.name.equals(name, ignoreCase = true) }
                    InfoLine("Nature") { if (nature != null) Text(natureText(nature)) else Text(name) }
                }
                SpeedLine(viewModel, pokemon, sheet, item.takeUnless { pokemon.isItemUsed }, isMine = ref.isMine)
                val moves = sheet?.moves ?: pokemon.moves
                Text(
                    if (sheet != null) "Moves" else "Moves revealed (${pokemon.moves.size}/4)",
                    style = MaterialTheme.typography.titleSmall,
                )
                if (moves.isEmpty()) Text("None yet", style = MaterialTheme.typography.bodySmall)
                for (move in moves) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        MoveSpecImages(MoveName(move), Modifier.size(20.dp))
                        Text(move, modifier = Modifier.padding(start = 8.dp))
                    }
                }
            }
        },
    )
}

/**
 * The player's Pokémon's Speed, as Showdown computed it; the opponent's possible Speeds, from its base Speed: at its
 * nature when the open team sheet shows it, else from a nature lowering Speed to one raising it, with Choice Scarf when
 * it holds one. Without boosts, Tailwind or paralysis
 */
@Composable
private fun SpeedLine(viewModel: PlayBattleViewModel, pokemon: TeamPokemon, sheet: TeamSheetPokemon?, item: String?, isMine: Boolean) {
    if (isMine) {
        pokemon.speed?.let { speed -> InfoLine("Speed") { Text("$speed") } }
        return
    }
    val pokedex = viewModel.pokedex ?: return
    val baseStats = pokedex.species(PokemonName(pokemon.species.removeSuffix("-*")))?.baseStats ?: return
    val nature = sheet?.nature?.let { name -> Nature.entries.find { it.name.equals(name, ignoreCase = true) } }
    val range = championsSpeedRange(baseStats, nature)
    InfoLine("Speed") {
        Column {
            Text("${range.first}–${range.last}" + if (nature == null) " (any nature)" else " (${sheet.nature})")
            if (isHoldingChoiceScarf(item?.let(::ItemName))) {
                Text(
                    "${applyChoiceScarf(range.first)}–${applyChoiceScarf(range.last)} with Choice Scarf",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
    }
}

private fun hpText(pokemon: TeamPokemon, exactHp: Boolean) = when {
    pokemon.isFainted -> "0%"
    exactHp -> pokemon.condition.substringBefore(' ')
    else -> "${(pokemon.hpFraction * 100).roundToInt()}%"
}

@Composable
private fun InfoLine(label: String, value: @Composable () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("$label: ", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
        value()
    }
}

@Composable
private fun TeamMemberCard(pokemon: TeamPokemon, exactHp: Boolean, onClick: () -> Unit) {
    OutlinedCard(
        onClick = onClick,
        border = BorderStroke(
            if (pokemon.isActive) 2.dp else 1.dp,
            if (pokemon.isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
        ),
        modifier = Modifier.width(MEMBER_CARD_WIDTH).alpha(
            when {
                pokemon.isFainted -> 0.4f
                !pokemon.isRevealed -> 0.6f
                else -> 1f
            }
        ),
    ) {
        Column(Modifier.padding(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                // team preview hides some formes (Urshifu-*)
                PokemonSprite(PokemonName(pokemon.species.removeSuffix("-*")), Modifier.size(36.dp))
                Column(Modifier.weight(1f).padding(start = 4.dp)) {
                    Text(
                        pokemon.name ?: pokemon.species.removeSuffix("-*"),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    when {
                        pokemon.isFainted -> Text("Fainted", style = MaterialTheme.typography.labelSmall)
                        pokemon.status.isNotEmpty() -> StatusBadge(pokemon.status)
                        !pokemon.isRevealed -> Text("Not seen", style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
            HpBar(pokemon.hpFraction)
            Text(hpText(pokemon, exactHp), style = MaterialTheme.typography.labelSmall)
        }
    }
}

// three side by side in the panel beside the actions and in the phone's sheet
private val MEMBER_CARD_WIDTH = 118.dp

@Composable
private fun HpBar(fraction: Float) {
    // Showdown's colors: green, then yellow under half, red under a fifth
    val color = when {
        fraction > 0.5f -> Color(0xFF00C853)
        fraction > 0.2f -> Color(0xFFFFC400)
        else -> Color(0xFFFF3D00)
    }
    Box(
        Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Box(Modifier.fillMaxWidth(fraction).fillMaxHeight().background(color))
    }
}

@Composable
private fun StatusBadge(status: String) {
    Text(
        status.uppercase(),
        color = Color.White,
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.clip(RoundedCornerShape(3.dp)).background(statusColor(status)).padding(horizontal = 4.dp),
    )
}

// the colors of Showdown's status badges
private fun statusColor(status: String) = when (status) {
    "brn" -> Color(0xFFEE5533)
    "par" -> Color(0xFFB8B820)
    "slp" -> Color(0xFFA0A090)
    "frz" -> Color(0xFF6699CC)
    "psn", "tox" -> Color(0xFFA040A0)
    else -> Color.Gray
}

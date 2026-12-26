package com.tambapps.pokemon.alakastats.ui.screen.teamlytics.tabs.replay

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.tambapps.pokemon.PokemonName
import com.tambapps.pokemon.alakastats.domain.model.Player
import com.tambapps.pokemon.alakastats.domain.model.ReplayAnalytics
import com.tambapps.pokemon.alakastats.domain.model.Teamlytics
import com.tambapps.pokemon.alakastats.domain.model.getYouPlayer
import com.tambapps.pokemon.alakastats.domain.model.pickCountOf
import com.tambapps.pokemon.alakastats.domain.model.unseenCandidates
import com.tambapps.pokemon.alakastats.ui.LocalSnackBar
import com.tambapps.pokemon.alakastats.ui.service.PokemonSprite

internal const val UNSEEN_TOOLTIP = "Not seen in the battle"
internal const val UNSEEN_ALPHA = 0.4f

/**
 * A Pokémon of the selection a replay's card shows
 *
 * @property isSeen false when brought but not seen in the battle: the user told it
 */
internal data class BroughtPokemon(val name: PokemonName, val isSeen: Boolean)

/** The Pokémon seen, then the ones the user told */
internal val Player.broughtPokemons: List<BroughtPokemon>
    get() = selection.map { BroughtPokemon(it, isSeen = true) } + unseen.map { BroughtPokemon(it, isSeen = false) }

/**
 * The unseen Pokémon being told for a replay
 *
 * @property seen the Pokémon seen in the battle, which can't be changed
 * @property candidates the other Pokémon of the team
 * @property unseen the candidates picked
 * @property max how many of them were brought
 */
data class UnseenEdition(
    val replay: ReplayAnalytics,
    val seen: List<PokemonName>,
    val candidates: List<PokemonName>,
    val unseen: List<PokemonName>,
    val max: Int,
) {
    fun canToggle(pokemon: PokemonName) = pokemon in unseen || unseen.size < max

    fun toggle(pokemon: PokemonName) = when {
        pokemon in unseen -> copy(unseen = unseen - pokemon)
        canToggle(pokemon) -> copy(unseen = unseen + pokemon)
        else -> this
    }

    companion object {
        fun of(team: Teamlytics, replay: ReplayAnalytics): UnseenEdition {
            val you = team.getYouPlayer(replay)
            val candidates = team.unseenCandidates(replay)
            return UnseenEdition(
                replay = replay,
                seen = you.selection,
                candidates = candidates,
                // named as the candidates, e.g. when the team's paste changed since
                unseen = candidates.filter { candidate -> you.unseen.any { it.baseMatches(candidate) } },
                max = replay.pickCountOf(you) - you.selection.size,
            )
        }
    }
}

@Composable
internal fun UnseenDialog(viewModel: TeamReplayViewModel, edition: UnseenEdition) {
    val snackBar = LocalSnackBar.current
    AlertDialog(
        onDismissRequest = viewModel::hideUnseenDialog,
        title = { Text("Your selection") },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Text(
                    "Pick the Pokémon you brought that never entered the battle (${edition.unseen.size}/${edition.max}).",
                    style = MaterialTheme.typography.bodyMedium,
                )
                FlowRow(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    edition.seen.forEach { SelectionTile(it, "Seen", isSelected = true, onToggle = null) }
                    edition.candidates.forEach { pokemon ->
                        val isSelected = pokemon in edition.unseen
                        SelectionTile(
                            pokemon,
                            label = if (isSelected) "Not seen" else "",
                            isSelected = isSelected,
                            onToggle = if (edition.canToggle(pokemon)) ({ viewModel.toggleUnseen(pokemon) }) else null,
                        )
                    }
                }
            }
        },
        confirmButton = { Button(onClick = { viewModel.saveUnseen(snackBar) }) { Text("Save") } },
        dismissButton = { TextButton(onClick = viewModel::hideUnseenDialog) { Text("Cancel") } },
    )
}

/** @param onToggle null when it can't be changed: the Pokémon was seen, or enough others are picked */
@Composable
private fun SelectionTile(pokemon: PokemonName, label: String, isSelected: Boolean, onToggle: (() -> Unit)?) {
    val shape = RoundedCornerShape(12.dp)
    val colors = MaterialTheme.colorScheme
    val border = if (isSelected) BorderStroke(2.dp, if (onToggle != null) colors.primary else colors.outline)
    else BorderStroke(1.dp, colors.outlineVariant)
    Column(
        Modifier
            .width(80.dp)
            .clip(shape)
            .border(border, shape)
            .toggleable(isSelected, enabled = onToggle != null, role = Role.Checkbox) { onToggle?.invoke() }
            .alpha(if (onToggle != null || isSelected) 1f else UNSEEN_ALPHA)
            .padding(4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        PokemonSprite(pokemon, Modifier.size(56.dp))
        Text(
            pokemon.pretty,
            style = MaterialTheme.typography.labelMedium,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(label, style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
    }
}

package com.tambapps.pokemon.alakastats.ui.composables

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.unit.dp
import com.tambapps.pokemon.alakastats.domain.model.PopularTeam
import com.tambapps.pokemon.alakastats.ui.service.PokemonSprite
import com.tambapps.pokemon.alakastats.ui.theme.LocalIsCompact

// a phone is too narrow for a whole team on a single line
private const val MOBILE_POKEMONS_PER_LINE = 3

/**
 * A popular team to pick, e.g. in a dialog: its name, when it has one, above the sprites of its Pokémon
 */
@Composable
fun PopularTeamButton(
    team: PopularTeam,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isCompact = LocalIsCompact.current
    val iconSize = if (isCompact) 56.dp else 64.dp
    val offset = iconSize * -0.1f
    val lines = if (isCompact) team.pokemons.chunked(MOBILE_POKEMONS_PER_LINE) else listOf(team.pokemons)
    OutlinedButton(
        onClick = onClick,
        shape = RoundedCornerShape(8.dp),
        modifier = modifier.padding(all = 8.dp)
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            if (team.name.isNotBlank()) {
                Text(team.name, style = MaterialTheme.typography.titleSmall)
            }
            lines.forEach { line ->
                Row {
                    line.forEach {
                        PokemonSprite(
                            it,
                            Modifier.size(iconSize)
                                .scale(1.5f)
                                .padding(all = 4.dp)
                                .offset(y = offset)
                        )
                    }
                }
            }
        }
    }
}

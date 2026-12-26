package com.tambapps.pokemon.alakastats.ui.screen.teamlytics.tabs.usage

import alakastats.composeapp.generated.resources.Res
import alakastats.composeapp.generated.resources.help
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.tambapps.pokemon.alakastats.ui.composables.HelpDialog
import com.tambapps.pokemon.alakastats.ui.composables.HelpSection
import org.jetbrains.compose.resources.painterResource

/** Opens the dialog telling how the usage tab's statistics are computed */
@Composable
internal fun UsagesHelpButton(modifier: Modifier = Modifier) {
    var showHelp by remember { mutableStateOf(false) }
    if (showHelp) UsagesHelpDialog(onDismiss = { showHelp = false })
    IconButton(onClick = { showHelp = true }, modifier = modifier) {
        Icon(painterResource(Res.drawable.help), contentDescription = "Help", modifier = Modifier.size(24.dp))
    }
}

@Composable
private fun UsagesHelpDialog(onDismiss: () -> Unit) {
    HelpDialog("How usage is computed", onDismiss) {
        HelpSection(
            "Usage",
            "How often you bring the Pokémon. Only \"complete\" games count: the ones where all the Pokémon you " +
                "brought (e.g. 4 in VGC) are known. In the others, a Pokémon that wasn't seen may have been " +
                "brought, so counting it as absent would be unfair. If you have no complete game, all games count.",
        )
        HelpSection(
            "Completing a game",
            "If some Pokémon you brought never entered the battle, add them in the Replays tab, with " +
                "Complete selection in the replay's menu. They then count in the usage, but not in the winrate. " +
                "The games played from the app are completed for you.",
        )
        HelpSection(
            "Winrate",
            "How often you win when the Pokémon enters the battle, in all games, complete or not.",
        )
        HelpSection(
            "Moves, Tera and Mega Evolution",
            "Counted in all games too. A move's percentage is its share of all the moves the Pokémon used.",
        )
        HelpSection(
            "Games left out",
            "Games without a known result for you, and games between two of the team's own Showdown names, " +
                "are never counted. The filters apply to all the statistics.",
        )
    }
}

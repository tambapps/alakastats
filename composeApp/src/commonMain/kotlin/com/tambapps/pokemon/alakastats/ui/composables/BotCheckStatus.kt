package com.tambapps.pokemon.alakastats.ui.composables

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.tambapps.pokemon.alakastats.domain.model.ShowdownBotCheck

/** E.g. 10,000 */
internal fun formatCount(count: Int) = count.toString().reversed().chunked(3).joinToString(",").reversed()

internal fun uncheckedPlayersText(count: Int) =
    (if (count == 1) "1 player" else "${formatCount(count)} players") + " couldn't be checked and may be bots"

/** Where the search for bots among the replays' players is at, below the filters. Nothing once they were all checked */
@Composable
internal fun BotCheckStatus(check: ShowdownBotCheck) {
    val text = when {
        check.done < check.total -> "Looking for bots… ${formatCount(check.done)} / ${formatCount(check.total)} players"
        check.failed.isNotEmpty() -> uncheckedPlayersText(check.failed.size)
        else -> return
    }
    Text(
        text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 8.dp, bottom = 8.dp),
    )
}

package com.tambapps.pokemon.alakastats.ui.screen.teamlytics.tabs

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.tambapps.pokemon.alakastats.domain.usecase.ConsultTeamlyticsUseCase
import com.tambapps.pokemon.alakastats.ui.screen.teamlytics.NbReplaysText
import com.tambapps.pokemon.alakastats.ui.screen.teamlytics.WinRateText

@Composable
internal fun Header(
    useCase: ConsultTeamlyticsUseCase,
    // under the replays and the winrate
    subtitle: (@Composable () -> Unit)? = null,
    // at the end of the row, e.g. a help button
    action: (@Composable () -> Unit)? = null,
) {
    if (useCase.originalTeam.replays.isEmpty()) {
        NbReplaysText(
            team = useCase.originalTeam,
            modifier = Modifier.fillMaxWidth(),
            textAlign = TextAlign.Center,
        )
        return
    }
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                NbReplaysText(useCase)
                Spacer(Modifier.width(32.dp))
                WinRateText(useCase)
            }
            subtitle?.invoke()
        }
        action?.invoke()
    }
    Spacer(Modifier.height(32.dp))
}

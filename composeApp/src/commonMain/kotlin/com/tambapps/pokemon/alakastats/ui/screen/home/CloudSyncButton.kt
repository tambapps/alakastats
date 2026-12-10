package com.tambapps.pokemon.alakastats.ui.screen.home

import alakastats.composeapp.generated.resources.Res
import alakastats.composeapp.generated.resources.cloud_alert
import alakastats.composeapp.generated.resources.cloud_done
import alakastats.composeapp.generated.resources.cloud_off
import alakastats.composeapp.generated.resources.cloud_upload
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.tambapps.pokemon.alakastats.infrastructure.cloud.CloudError
import com.tambapps.pokemon.alakastats.infrastructure.sync.SyncStatus
import com.tambapps.pokemon.alakastats.infrastructure.sync.TeamSyncService
import com.tambapps.pokemon.alakastats.ui.navigation.AppRoute
import com.tambapps.pokemon.alakastats.ui.navigation.LocalAppNavigator
import com.tambapps.pokemon.alakastats.ui.theme.LocalIsCompact
import org.jetbrains.compose.resources.painterResource
import org.koin.compose.koinInject

/**
 * Where the sync stands, as the Sync button shows it
 */
internal enum class SyncIndicator(val description: String) {
    NOT_CONNECTED("not connected"),
    SYNCED("up to date"),
    SYNCING("syncing"),
    /** The last sync failed, for a reason that goes away by itself, e.g. no connection */
    INTERRUPTED("the last sync failed"),
    /** The user has something to do for all the teams to be synced */
    ATTENTION("needs your attention"),
}

internal fun SyncStatus.toIndicator(): SyncIndicator = when (this) {
    SyncStatus.Unavailable, SyncStatus.Disconnected -> SyncIndicator.NOT_CONNECTED
    is SyncStatus.Syncing -> SyncIndicator.SYNCING
    is SyncStatus.Idle ->
        if (failures.isNotEmpty() || sharingNeedsConsent) SyncIndicator.ATTENTION else SyncIndicator.SYNCED
    is SyncStatus.Failed -> when (error) {
        is CloudError.Network, is CloudError.RateLimited -> SyncIndicator.INTERRUPTED
        else -> SyncIndicator.ATTENTION
    }
}

/**
 * Opens the Sync screen, its icon telling where the sync stands. Only shown on the platforms supporting the cloud sync
 */
@Composable
internal fun CloudSyncButton(modifier: Modifier = Modifier) {
    val syncService = koinInject<TeamSyncService>()
    if (!syncService.isAvailable) return
    val navigator = LocalAppNavigator.current
    val status by syncService.status.collectAsState()
    val indicator = status.toIndicator()
    val openSync = { navigator.push(AppRoute.CloudSync) }

    // not connected, the label stays on mobile too: the icon alone doesn't tell what could be connected
    if (LocalIsCompact.current && indicator != SyncIndicator.NOT_CONNECTED) {
        // the padding is the one of the navigation's menu button, on the other side
        IconButton(onClick = openSync, modifier = modifier.padding(4.dp)) {
            SyncIcon(indicator)
        }
    } else {
        TextButton(onClick = openSync, modifier = modifier) {
            SyncIcon(indicator, Modifier.size(ButtonDefaults.IconSize))
            Spacer(Modifier.width(ButtonDefaults.IconSpacing))
            Text("Sync", style = buttonTextStyle, color = indicator.color)
        }
    }
}

@Composable
private fun SyncIcon(indicator: SyncIndicator, modifier: Modifier = Modifier) {
    Icon(
        painter = painterResource(
            when (indicator) {
                SyncIndicator.NOT_CONNECTED -> Res.drawable.cloud_off
                SyncIndicator.SYNCED -> Res.drawable.cloud_done
                SyncIndicator.SYNCING -> Res.drawable.cloud_upload
                SyncIndicator.INTERRUPTED, SyncIndicator.ATTENTION -> Res.drawable.cloud_alert
            }
        ),
        contentDescription = "Sync: ${indicator.description}",
        tint = indicator.color,
        modifier = modifier,
    )
}

private val SyncIndicator.color
    @Composable get() =
        if (this == SyncIndicator.ATTENTION) MaterialTheme.colorScheme.error else LocalContentColor.current

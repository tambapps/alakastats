package com.tambapps.pokemon.alakastats.ui.screen.home

import com.tambapps.pokemon.alakastats.infrastructure.cloud.CloudError
import com.tambapps.pokemon.alakastats.infrastructure.sync.SyncFailure
import com.tambapps.pokemon.alakastats.infrastructure.sync.SyncStatus
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.uuid.Uuid

class SyncIndicatorTest {

    @Test
    fun withoutAnAccountItIsNotConnected() {
        assertEquals(SyncIndicator.NOT_CONNECTED, SyncStatus.Disconnected.toIndicator())
    }

    @Test
    fun onceEveryTeamIsSyncedItIsUpToDate() {
        assertEquals(SyncIndicator.SYNCING, SyncStatus.Syncing(null).toIndicator())
        assertEquals(SyncIndicator.SYNCED, SyncStatus.Idle(null).toIndicator())
    }

    @Test
    fun whatTheUserHasToDoNeedsTheirAttention() {
        val failures = listOf(SyncFailure(Uuid.random(), "FoxFlo", "reason"))
        assertEquals(SyncIndicator.ATTENTION, SyncStatus.Idle(null, failures = failures).toIndicator())
        assertEquals(SyncIndicator.ATTENTION, SyncStatus.Idle(null, sharingNeedsConsent = true).toIndicator())
        listOf(CloudError.NeedsUserInteraction(), CloudError.AccessRevoked(), CloudError.StorageFull()).forEach {
            assertEquals(SyncIndicator.ATTENTION, SyncStatus.Failed(it, null).toIndicator(), it.message)
        }
    }

    @Test
    fun whatGoesAwayByItselfDoesNotNeedTheirAttention() {
        listOf(CloudError.Network("offline"), CloudError.RateLimited()).forEach {
            assertEquals(SyncIndicator.INTERRUPTED, SyncStatus.Failed(it, null).toIndicator(), it.message)
        }
    }
}

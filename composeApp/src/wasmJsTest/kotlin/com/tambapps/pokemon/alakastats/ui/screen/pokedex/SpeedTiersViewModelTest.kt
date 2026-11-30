package com.tambapps.pokemon.alakastats.ui.screen.pokedex

import com.tambapps.pokemon.alakastats.infrastructure.preferences.AppPreferences
import com.tambapps.pokemon.alakastats.infrastructure.preferences.AppPreferencesRepository
import com.tambapps.pokemon.alakastats.infrastructure.repository.LocalPokedexRepository
import io.github.xxfast.kstore.Codec
import io.github.xxfast.kstore.storeOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** The speed tiers, on the bundled Pokédex */
class SpeedTiersViewModelTest {

    private class MemoryCodec : Codec<AppPreferences> {
        var value: AppPreferences? = null
        override suspend fun encode(value: AppPreferences?) { this.value = value }
        override suspend fun decode(): AppPreferences? = value
    }

    private val pokedexRepository = LocalPokedexRepository(Json { ignoreUnknownKeys = true })
    private val preferences = AppPreferencesRepository(storeOf(MemoryCodec(), enableCache = false))
    private val viewModel = newViewModel()

    // as when the screen is left and opened again
    private fun newViewModel() = SpeedTiersViewModel(pokedexRepository, preferences)

    private fun tier(baseSpeed: Int) = viewModel.tiers.first { it.baseSpeed == baseSpeed }

    @Test
    fun theTiersAreTheBaseSpeedsFastestFirst() = runTest {
        viewModel.load()
        val baseSpeeds = viewModel.tiers.map { it.baseSpeed }
        assertEquals(baseSpeeds.sortedDescending(), baseSpeeds)
        assertEquals(baseSpeeds.distinct(), baseSpeeds)
        assertTrue("charizard" in tier(100).pokemons.map { it.id })
    }

    @Test
    fun theSpeedsAreTheLevelFiftyOnes() = runTest {
        viewModel.load()
        assertEquals(
            listOf(100, 167, 152, 120, 108, 250, 228, 334),
            SpeedTierColumn.entries.map { it.valueOf(tier(100)) },
        )
    }

    @Test
    fun theMegasCanBeLeftOut() = runTest {
        viewModel.load()
        assertTrue("charizard-mega-y" in tier(100).pokemons.map { it.id })
        viewModel.toggleMegas()
        assertTrue(viewModel.tiers.none { tier -> tier.pokemons.any { it.isMega } })
    }

    @Test
    fun theColumnsAndTheMegasAreKept() = runTest {
        viewModel.load()
        viewModel.toggleColumn(SpeedTierColumn.BASE)
        viewModel.toggleColumn(SpeedTierColumn.TAILWIND_MAX)
        viewModel.toggleMegas()
        // the preferences are saved in the background
        withContext(Dispatchers.Default) { delay(100) }
        val reopened = newViewModel()
        reopened.load()
        assertEquals(viewModel.columns, reopened.columns)
        assertFalse(SpeedTierColumn.BASE in reopened.columns)
        assertFalse(reopened.includeMegas)
    }

    @Test
    fun anUnknownSavedColumnIsIgnored() = runTest {
        preferences.update { it.copy(speedTiersColumns = listOf("REMOVED", "MIN")) }
        viewModel.load()
        assertEquals(listOf(SpeedTierColumn.MIN), viewModel.columns)
        preferences.update { it.copy(speedTiersColumns = listOf("REMOVED")) }
        val reopened = newViewModel()
        reopened.load()
        assertEquals(SpeedTierColumn.DEFAULTS, reopened.columns)
    }

    @Test
    fun aSearchFindsItsTier() = runTest {
        viewModel.load()
        viewModel.query = "dracaufeu"
        assertEquals(viewModel.tiers.indexOfFirst { it.baseSpeed == 100 }, viewModel.firstMatchIndex)
        assertTrue(tier(100).matchesQuery)
        viewModel.query = ""
        assertEquals(null, viewModel.firstMatchIndex)
    }

    @Test
    fun theColumnsKeepTheirOrderAndOneIsAlwaysShown() = runTest {
        viewModel.toggleColumn(SpeedTierColumn.TAILWIND_MAX)
        viewModel.toggleColumn(SpeedTierColumn.NO_STAT_POINTS)
        assertEquals(SpeedTierColumn.entries.filter { it != SpeedTierColumn.SCARF_NEUTRAL }, viewModel.columns)
        // all but Scarf Neu off (the base speed too), then Scarf Neu on
        for (column in SpeedTierColumn.entries) viewModel.toggleColumn(column)
        assertEquals(listOf(SpeedTierColumn.SCARF_NEUTRAL), viewModel.columns)
        // the last one stays
        viewModel.toggleColumn(SpeedTierColumn.SCARF_NEUTRAL)
        assertEquals(listOf(SpeedTierColumn.SCARF_NEUTRAL), viewModel.columns)
    }

    @Test
    fun inRevisionModeASpeedIsHiddenUntilRevealed() = runTest {
        viewModel.load()
        val tier = tier(100)
        assertFalse(viewModel.isHidden(tier, SpeedTierColumn.MAX))
        viewModel.toggleRevisionMode()
        assertTrue(viewModel.isHidden(tier, SpeedTierColumn.MAX))
        assertFalse(viewModel.isHidden(tier, SpeedTierColumn.BASE))
        viewModel.toggleReveal(tier, SpeedTierColumn.MAX)
        assertFalse(viewModel.isHidden(tier, SpeedTierColumn.MAX))
        assertTrue(viewModel.isHidden(tier, SpeedTierColumn.MIN))
        viewModel.hideAll()
        assertTrue(viewModel.isHidden(tier, SpeedTierColumn.MAX))
    }
}

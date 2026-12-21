package com.tambapps.pokemon.alakastats.ui.navigation

import com.tambapps.pokemon.alakastats.ui.screen.teamlytics.TeamlyticsTab
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.uuid.Uuid

class PageTitlesTest {

    private fun titleOf(vararg backStack: AppRoute) = PageTitles.titleOf(backStack.toList(), pokedex = null)

    @Test
    fun theScreensWithoutDescriptionHaveTheAppsName() {
        assertEquals("Alakastats", titleOf(AppRoute.Home))
        assertEquals("Alakastats", titleOf())
    }

    @Test
    fun theTitleIsTheOneOfTheLastScreen() {
        assertEquals("Pokedex | Alakastats", titleOf(AppRoute.Home, AppRoute.Pokedex))
        assertEquals("Pokedex | Alakastats", titleOf(AppRoute.Home, AppRoute.Pokedex, AppRoute.PokedexPokemon()))
        assertEquals("Moves | Alakastats", titleOf(AppRoute.Home, AppRoute.Pokedex, AppRoute.PokedexMoves))
        assertEquals("Abilities | Alakastats", titleOf(AppRoute.Home, AppRoute.Pokedex, AppRoute.PokedexAbilities))
        assertEquals("Speed Tiers | Alakastats", titleOf(AppRoute.Home, AppRoute.Pokedex, AppRoute.SpeedTiers))
        assertEquals("Damage Calc | Alakastats", titleOf(AppRoute.Home, AppRoute.DamageCalc))
        assertEquals("Champions Ladder | Alakastats", titleOf(AppRoute.Home, AppRoute.Ladder))
        assertEquals("Champions Usage | Alakastats", titleOf(AppRoute.Home, AppRoute.ChampionsUsage))
        assertEquals("About | Alakastats", titleOf(AppRoute.Home, AppRoute.About))
        assertEquals("Showdown Replays | Alakastats", titleOf(AppRoute.Home, AppRoute.ShowdownReplays))
        assertEquals("Play | Alakastats", titleOf(AppRoute.Home, AppRoute.Play()))
        assertEquals("Play | Alakastats", titleOf(AppRoute.Home, AppRoute.Play(Uuid.random())))
        assertEquals("Battle | Alakastats", titleOf(AppRoute.Home, AppRoute.Play(), AppRoute.PlayBattle("battle-gen9vgc2026-1")))
    }

    @Test
    fun aTeamsTabHasItsName() {
        val id = Uuid.random()
        assertEquals("Overview | Alakastats", titleOf(AppRoute.Home, AppRoute.Teamlytics(id)))
        assertEquals("Replays | Alakastats", titleOf(AppRoute.Home, AppRoute.Teamlytics(id, TeamlyticsTab.REPLAYS)))
        assertEquals("Damage Calc | Alakastats", titleOf(AppRoute.Home, AppRoute.Teamlytics(id, TeamlyticsTab.DAMAGE_CALC)))
    }

    @Test
    fun theNamesAreMadeFromTheIdsWhileThePokedexIsLoading() {
        assertEquals("Metagross | Alakastats", titleOf(AppRoute.Home, AppRoute.Pokedex, AppRoute.PokedexPokemon("metagross")))
        assertEquals("Metagross's Usage | Alakastats", titleOf(AppRoute.Home, AppRoute.ChampionsUsage, AppRoute.ChampionsUsagePokemon("metagross")))
    }
}

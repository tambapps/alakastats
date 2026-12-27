package com.tambapps.pokemon.alakastats.infrastructure.showdown

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ShowdownTeamSheetTest {

    @Test
    fun readsAnOpenTeamSheet() {
        val sheet = parsePackedTeam(
            "Charizard||CharizarditeY|SolarPower|HeatWave,AirSlash,Protect,WeatherBall||||||50|]" +
                "Urshifu|Urshifu-Rapid-Strike|ChoiceScarf|UnseenFist|SurgingStrikes,CloseCombat,U-turn,AquaJet|Adamant|||||50|"
        )
        assertEquals(2, sheet.size)
        val charizard = sheet[0]
        assertEquals("Charizard", charizard.species)
        assertEquals("Charizardite Y", charizard.item)
        assertEquals("Solar Power", charizard.ability)
        assertEquals(listOf("Heat Wave", "Air Slash", "Protect", "Weather Ball"), charizard.moves)
        assertNull(charizard.nature)
        val urshifu = sheet[1]
        assertEquals("Urshifu-Rapid-Strike", urshifu.species)
        assertEquals(listOf("Surging Strikes", "Close Combat", "U-turn", "Aqua Jet"), urshifu.moves)
        assertEquals("Adamant", urshifu.nature)
    }

    @Test
    fun findsTheSheetOfAPokemonSeenInBattle() {
        val sheet = parsePackedTeam("Charizard||CharizarditeY|Blaze|HeatWave||||||50|]Urshifu|Urshifu-Rapid-Strike|||Protect||||||50|")
        assertEquals("Charizard", sheet.sheetOf("Charizard-Mega-Y")?.species)
        assertEquals("Urshifu-Rapid-Strike", sheet.sheetOf("Urshifu-Rapid-Strike")?.species)
        assertNull(sheet.sheetOf("Garchomp"))
        assertTrue(parsePackedTeam(null).isEmpty())
    }

    @Test
    fun findsTheSheetOfAFormeWithANickname() {
        val sheet = parsePackedTeam("Washy|RotomWash|Leftovers|Levitate|HydroPump|Calm|||||50|]Flo|FloetteEternal|Floettite|FlowerVeil|Moonblast|Timid|||||50|")
        assertEquals("Calm", sheet.sheetOf("Rotom-Wash")?.nature)
        assertNull(sheet.sheetOf("Rotom-Heat"))
        assertEquals("Timid", sheet.sheetOf("Floette-Eternal")?.nature)
        assertEquals("Timid", sheet.sheetOf("Floette-Mega")?.nature)
        assertNull(sheet.sheetOf("Charizard-Mega-Y"))
    }
}

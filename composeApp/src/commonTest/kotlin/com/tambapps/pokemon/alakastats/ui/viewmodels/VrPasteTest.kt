package com.tambapps.pokemon.alakastats.ui.viewmodels

import com.tambapps.pokemon.pokepaste.parser.PokepasteParser
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class VrPasteTest {

    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun recognizesVrPasteUrls() {
        assertEquals("CGUmhrop", vrPasteId("https://www.vrpastes.com/CGUmhrop"))
        assertEquals("CGUmhrop", vrPasteId(" https://vrpastes.com/CGUmhrop/ "))
        assertEquals("CGUmhrop", vrPasteId("https://www.vrpastes.com/CGUmhrop?lang=fr"))
        assertNull(vrPasteId("https://pokepast.es/1234abcd"))
        assertNull(vrPasteId("https://www.vrpastes.com/"))
        assertTrue(isVrPasteUrl("https://www.vrpastes.com/CGUmhrop"))
        assertFalse(isVrPasteUrl("https://pokepast.es/1234abcd"))
    }

    @Test
    fun convertsToPokePaste() {
        // trimmed from the API's answer for https://www.vrpastes.com/CGUmhrop, with stats added
        val paste = json.decodeFromString<VrPaste>(
            """
            {"id":"CGUmhrop","is_public":true,"is_encrypted":false,"title":"VR October","format":null,"hasPassword":false,
             "teams":[
              {"name":"Sneasler","species":"Sneasler","item":"White Herb","ability":"Unburden",
               "moves":["Dire Claw","Close Combat","Rock Slide","Protect"],"nature":"Adamant","level":50,"shiny":true,
               "type1":"Fighting","baseStats":{"hp":80,"atk":130,"def":60,"spa":40,"spd":80,"spe":120},
               "evs":{"hp":4,"atk":252,"def":0,"spa":0,"spd":0,"spe":252},"ivs":{"hp":31,"atk":31,"def":31,"spa":0,"spd":31,"spe":31}},
              {"name":"Basculegion-F","species":"Basculegion-F","gender":"F","item":"Choice Scarf","ability":"Adaptability",
               "moves":["Wave Crash","Last Respects","Aqua Jet","Flip Turn"],"nature":"Adamant","level":50,"shiny":false}
             ]}
            """.trimIndent()
        )
        val text = paste.toPokePasteString()
        assertEquals(
            """
            Sneasler @ White Herb
            Ability: Unburden
            Level: 50
            Shiny: Yes
            EVs: 4 HP / 252 Atk / 252 Spe
            IVs: 0 SpA
            Adamant Nature
            - Dire Claw
            - Close Combat
            - Rock Slide
            - Protect

            Basculegion-F (F) @ Choice Scarf
            Ability: Adaptability
            Level: 50
            Adamant Nature
            - Wave Crash
            - Last Respects
            - Aqua Jet
            - Flip Turn
            """.trimIndent(),
            text
        )
        val parsed = PokepasteParser().parse(text)
        assertEquals(2, parsed.pokemons.size)
        assertEquals(252, parsed.pokemons[0].evs.attack)
    }
}

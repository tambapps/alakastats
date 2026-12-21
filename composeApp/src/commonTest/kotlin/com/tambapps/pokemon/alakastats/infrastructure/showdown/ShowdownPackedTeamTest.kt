package com.tambapps.pokemon.alakastats.infrastructure.showdown

import com.tambapps.pokemon.pokepaste.parser.PokepasteParser
import kotlin.test.Test
import kotlin.test.assertEquals

class ShowdownPackedTeamTest {

    private val parser = PokepasteParser()

    @Test
    fun packsAPokemonAsShowdownDoes() {
        val paste = parser.parse(
            """
            Incineroar @ Sitrus Berry
            Ability: Intimidate
            Level: 50
            EVs: 32 HP / 2 Atk / 20 Def / 12 SpD
            Careful Nature
            IVs: 29 Spe
            - Fake Out
            - Flare Blitz
            - Parting Shot
            - Knock Off
            """.trimIndent()
        )
        // the same as Showdown's Teams.pack
        assertEquals(
            "Incineroar||SitrusBerry|Intimidate|FakeOut,FlareBlitz,PartingShot,KnockOff|Careful|32,2,20,,12,||,,,,,29||50|",
            paste.toShowdownPackedTeam(),
        )
    }

    @Test
    fun keepsTheNicknameGenderShinyHappinessAndTeraType() {
        val paste = parser.parse(
            """
            Sparky (Raichu-Alola) (F) @ Focus Sash
            Ability: Surge Surfer
            Shiny: Yes
            Happiness: 0
            Tera Type: Fairy
            EVs: 252 SpA / 4 SpD / 252 Spe
            Timid Nature
            IVs: 0 Atk
            - Thunderbolt
            - Psychic
            - Fake Out
            - Protect
            """.trimIndent()
        )
        assertEquals(
            "Sparky|RaichuAlola|FocusSash|SurgeSurfer|Thunderbolt,Psychic,FakeOut,Protect|Timid|,,,252,4,252|F|,0,,,,|S||0,,,,,Fairy",
            paste.toShowdownPackedTeam(),
        )
    }

    @Test
    fun separatesThePokemonWithABracket() {
        val paste = parser.parse(
            """
            Iron-Bundle @ Booster Energy
            Ability: Quark Drive
            - Freeze-Dry
            - Protect

            Farfetch’d
            Ability: Inner Focus
            - U-turn
            """.trimIndent()
        )
        assertEquals(
            "Iron-Bundle||BoosterEnergy|QuarkDrive|FreezeDry,Protect|||||||]Farfetch’d|||InnerFocus|Uturn|||||||",
            paste.toShowdownPackedTeam(),
        )
    }
}

package com.tambapps.pokemon.alakastats.domain.model

import com.tambapps.pokemon.PokeStats
import com.tambapps.pokemon.alakastats.domain.transformer.toDomain
import com.tambapps.pokemon.alakastats.domain.transformer.toEntity
import com.tambapps.pokemon.alakastats.infrastructure.repository.storage.entity.TeamlyticsEntity
import com.tambapps.pokemon.pokepaste.parser.PokepasteParser
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant
import kotlin.uuid.Uuid

class FormatTest {

    private fun entity(format: String?) = TeamlyticsEntity(
        id = Uuid.random(),
        name = "Rain",
        pokePaste = "",
        replays = emptyList(),
        sdNames = emptyList(),
        lastUpdatedAt = Instant.fromEpochSeconds(1_700_000_000),
        format = format,
    )

    // e.g. a team of a regulation a newer version of the app added, edited on this device: the sync spreads the save
    @Test
    fun aSaveKeepsAFormatThisVersionDoesntKnow() {
        val team = entity("REGULATION_MZ").toDomain(PokepasteParser())
        assertEquals(Format("REGULATION_MZ"), team.format)
        assertEquals("REGULATION_MZ", team.toEntity().format)
    }

    @Test
    fun aKnownFormatIsReadBack() {
        assertEquals(Format.REGULATION_MC, entity("REGULATION_MC").toDomain(PokepasteParser()).format)
        assertEquals("REGULATION_MC", entity("REGULATION_MC").toDomain(PokepasteParser()).toEntity().format)
    }

    @Test
    fun noFormatIsNone() {
        assertEquals(Format.NONE, entity(null).toDomain(PokepasteParser()).format)
        assertEquals(Format.NONE, entity("").toDomain(PokepasteParser()).format)
        assertEquals("NONE", entity("NONE").toDomain(PokepasteParser()).toEntity().format)
    }

    // the routes and the saves have the JSON of the enum it replaced: its name
    @Test
    fun itIsSerializedAsItsId() {
        assertEquals("\"REGULATION_MC\"", Json.encodeToString(Format.REGULATION_MC))
        assertEquals(Format("REGULATION_MZ"), Json.decodeFromString<Format>("\"REGULATION_MZ\""))
    }

    @Test
    fun anUnknownFormatIsHandledLikeNone() {
        val unknown = Format("REGULATION_MZ")
        assertFalse(unknown.isRegulation)
        assertFalse(Format.NONE.isRegulation)
        assertTrue(Format.CURRENT.isRegulation)
        assertEquals("REGULATION_MZ", unknown.displayedName)
        assertEquals("<none>", Format.NONE.displayedName)
        assertNull(unknown.showdownId)
        assertNull(unknown.showdownBo3Id)
        assertNull(unknown.pokemonLevel)
    }

    @Test
    fun onlyAFormatOutsideTheKnownRegulationsUsesTheMainGamesEvs() {
        val evs = PokeStats(hp = 252, attack = 0, defense = 4, specialAttack = 252, specialDefense = 0, speed = 0)
        assertTrue(Format("REGULATION_H").usesLegacySystem(evs))
        assertTrue(Format.NONE.usesLegacySystem(evs))
        assertFalse(Format.REGULATION_MC.usesLegacySystem(evs))
    }

    @Test
    fun theKnownRegulationsHaveTheirShowdownIds() {
        assertEquals("gen9championsvgc2026regmc", Format.REGULATION_MC.showdownId)
        assertEquals("gen9championsvgc2026regmcbo3", Format.REGULATION_MC.showdownBo3Id)
        assertEquals(listOf(Format.NONE, Format.REGULATION_MC, Format.REGULATION_MB, Format.REGULATION_MA), Format.entries)
    }
}

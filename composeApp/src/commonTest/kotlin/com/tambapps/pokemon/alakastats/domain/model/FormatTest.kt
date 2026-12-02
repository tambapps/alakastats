package com.tambapps.pokemon.alakastats.domain.model

import com.tambapps.pokemon.Mechanic
import com.tambapps.pokemon.PokeStats
import com.tambapps.pokemon.alakastats.domain.transformer.toDomain
import com.tambapps.pokemon.alakastats.domain.transformer.toEntity
import com.tambapps.pokemon.alakastats.infrastructure.repository.FORMAT_INDEX_SCHEMA_VERSION
import com.tambapps.pokemon.alakastats.infrastructure.repository.FormatDeclarationEntity
import com.tambapps.pokemon.alakastats.infrastructure.repository.FormatIndexEntity
import com.tambapps.pokemon.alakastats.infrastructure.repository.storage.entity.TeamlyticsEntity
import com.tambapps.pokemon.alakastats.infrastructure.repository.toDomain
import com.tambapps.pokemon.pokepaste.parser.PokepasteParser
import kotlinx.serialization.json.Json
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant
import kotlin.uuid.Uuid

class FormatTest {

    @BeforeTest
    fun declareFormats() = declareTestFormats()

    private fun entity(format: String?) = TeamlyticsEntity(
        id = Uuid.random(),
        name = "Rain",
        pokePaste = "",
        replays = emptyList(),
        sdNames = emptyList(),
        lastUpdatedAt = Instant.fromEpochSeconds(1_700_000_000),
        format = format,
    )

    private fun declaration(id: String, vararg mechanics: String) =
        FormatDeclarationEntity(id = id, name = "Regulation $id", mechanics = mechanics.toList(), pokemonLevel = 50, showdownId = "gen9${id.lowercase()}")

    // e.g. a team of a regulation a newer version of the app added, edited on this device: the sync spreads the save
    @Test
    fun aSaveKeepsAFormatThisVersionDoesntKnow() {
        val team = entity("REGULATION_MZ").toDomain(PokepasteParser())
        assertEquals(Format("REGULATION_MZ"), team.format)
        assertEquals("REGULATION_MZ", team.toEntity().format)
    }

    @Test
    fun aKnownFormatIsReadBack() {
        assertEquals(REGULATION_MC, entity("REGULATION_MC").toDomain(PokepasteParser()).format)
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
        assertEquals("\"REGULATION_MC\"", Json.encodeToString(REGULATION_MC))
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
        assertFalse(REGULATION_MC.usesLegacySystem(evs))
    }

    @Test
    fun theDeclaredRegulationsHaveTheirData() {
        assertEquals("Regulation M-C", REGULATION_MC.displayedName)
        assertEquals(listOf(Mechanic.MEGA_EVOLUTION), REGULATION_MC.allowedMechanics)
        assertEquals(50, REGULATION_MC.pokemonLevel)
        assertEquals("gen9championsvgc2026regmc", REGULATION_MC.showdownId)
        assertEquals("gen9championsvgc2026regmcbo3", REGULATION_MC.showdownBo3Id)
        assertEquals(listOf(Format.NONE, REGULATION_MD, REGULATION_MC, REGULATION_MB, REGULATION_MA), Format.entries)
        assertEquals(REGULATION_MD, Format.CURRENT)
    }

    // e.g. a regulation published after this version, which can then propose it
    @Test
    fun theRegulationsAreTheIndexs() {
        val index = FormatIndexEntity(FORMAT_INDEX_SCHEMA_VERSION, "REGULATION_MD", listOf(declaration("REGULATION_MD", "MEGA_EVOLUTION"), declaration("REGULATION_MC", "MEGA_EVOLUTION")))
        FormatRegistry.set(index.toDomain())
        assertEquals(listOf(Format.NONE, Format("REGULATION_MD"), REGULATION_MC), Format.entries)
        assertEquals(Format("REGULATION_MD"), Format.CURRENT)
        assertTrue(Format("REGULATION_MD").isRegulation)
        assertEquals("Regulation REGULATION_MD", Format("REGULATION_MD").displayedName)
        assertFalse(REGULATION_MA.isRegulation)
    }

    // this version couldn't handle it: like a format it doesn't know
    @Test
    fun aRegulationWithAMechanicThisVersionDoesntKnowIsLeftOut() {
        val index = FormatIndexEntity(FORMAT_INDEX_SCHEMA_VERSION, "REGULATION_MC", listOf(declaration("REGULATION_MD", "DYNAMAX"), declaration("REGULATION_MC", "MEGA_EVOLUTION")))
        FormatRegistry.set(index.toDomain())
        assertEquals(listOf(Format.NONE, REGULATION_MC), Format.entries)
        assertFalse(Format("REGULATION_MD").isRegulation)
    }

    @Test
    fun theCurrentRegulationIsTheFirstWhenTheIndexsIsntDeclared() {
        val index = FormatIndexEntity(FORMAT_INDEX_SCHEMA_VERSION, "REGULATION_MD", listOf(declaration("REGULATION_MD", "DYNAMAX"), declaration("REGULATION_MC", "MEGA_EVOLUTION")))
        FormatRegistry.set(index.toDomain())
        assertEquals(REGULATION_MC, Format.CURRENT)
        FormatRegistry.set(FormatIndex.EMPTY)
        assertEquals(Format.NONE, Format.CURRENT)
        assertEquals(listOf(Format.NONE), Format.entries)
    }

    @Test
    fun anIndexOfAnotherSchemaIsntRead() {
        assertFailsWith<IllegalStateException> {
            FormatIndexEntity(FORMAT_INDEX_SCHEMA_VERSION + 1, "REGULATION_MC", listOf(declaration("REGULATION_MC"))).toDomain()
        }
    }
}

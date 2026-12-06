package com.tambapps.pokemon.alakastats.infrastructure.repository

import com.tambapps.pokemon.AbilityName
import com.tambapps.pokemon.ItemName
import com.tambapps.pokemon.MoveName
import com.tambapps.pokemon.Nature
import com.tambapps.pokemon.PokeStats
import com.tambapps.pokemon.PokemonName
import com.tambapps.pokemon.alakastats.domain.model.Teamlytics
import com.tambapps.pokemon.alakastats.domain.transformer.toDomain
import com.tambapps.pokemon.alakastats.infrastructure.repository.storage.entity.TeamSetEntity
import com.tambapps.pokemon.alakastats.infrastructure.repository.storage.entity.TeamlyticsEntity
import com.tambapps.pokemon.pokepaste.parser.PokepasteParser
import io.github.xxfast.kstore.Codec
import io.github.xxfast.kstore.storeOf
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Instant
import kotlin.uuid.Uuid

class KStoreTeamSetRepositoryTest {

    private class MemoryCodec<T : Any> : Codec<T> {
        var value: T? = null
        override suspend fun encode(value: T?) { this.value = value }
        override suspend fun decode(): T? = value
    }

    private val repository = KStoreTeamSetRepository(storeOf(MemoryCodec<List<TeamSetEntity>>(), enableCache = false))
    private val parser = PokepasteParser()

    private val incineroar = """
        Incineroar @ Sitrus Berry
        Ability: Intimidate
        EVs: 32 HP / 2 Atk / 16 Def / 16 SpD
        Careful Nature
        - Fake Out
        - Flare Blitz
        - Knock Off
        - Parting Shot
    """.trimIndent()

    private val garchomp = """
        Garchomp @ Choice Scarf
        Ability: Rough Skin
        EVs: 4 HP / 252 Atk / 252 Spe
        Jolly Nature
        - Earthquake
        - Dragon Claw
        - Rock Slide
        - Protect
    """.trimIndent()

    private fun team(name: String, paste: String, id: Uuid = Uuid.random()): Teamlytics = TeamlyticsEntity(
        id = id,
        name = name,
        pokePaste = paste,
        replays = emptyList(),
        sdNames = emptyList(),
        lastUpdatedAt = Instant.fromEpochSeconds(1_700_000_000),
    ).toDomain(parser)

    private suspend fun sets() = repository.get().getOrNull()!!

    @Test
    fun theSetsOfASavedTeamAreNamedAfterIt() = runTest {
        repository.addFrom(team("Sun", "$incineroar\n\n$garchomp"))

        val set = sets().of(PokemonName("Incineroar")).single()
        assertEquals("Sun", set.name)
        assertEquals(Nature.CAREFUL, set.nature)
        assertEquals(AbilityName("Intimidate"), set.ability)
        assertEquals(ItemName("Sitrus Berry"), set.item)
        assertEquals(
            PokeStats(hp = 32, attack = 2, defense = 16, specialAttack = 0, specialDefense = 16, speed = 0),
            set.statPoints,
        )
        assertEquals(MoveName("Fake Out"), set.moves.first())
        assertEquals(1, sets().of(PokemonName("Garchomp")).size)
    }

    @Test
    fun evsAreConvertedToStatPoints() = runTest {
        repository.addFrom(team("Sand", garchomp))

        assertEquals(
            PokeStats(hp = 1, attack = 32, defense = 0, specialAttack = 0, specialDefense = 0, speed = 32),
            sets().of(PokemonName("Garchomp")).single().statPoints,
        )
    }

    @Test
    fun savingATeamAgainReplacesItsSets() = runTest {
        val id = Uuid.random()
        repository.addFrom(team("Sun", "$incineroar\n\n$garchomp", id))
        repository.addFrom(team("Sun v2", incineroar.replace("Careful", "Impish"), id))

        assertEquals(listOf("Sun v2"), sets().of(PokemonName("Incineroar")).map { it.name })
        assertEquals(Nature.IMPISH, sets().of(PokemonName("Incineroar")).single().nature)
        // a pokemon removed from the team has its set removed too
        assertEquals(emptyList(), sets().of(PokemonName("Garchomp")))
    }

    @Test
    fun theSetsOfTheOtherTeamsAreKept() = runTest {
        repository.addFrom(team("Sun", incineroar))
        repository.addFrom(team("Rain", incineroar.replace("Sitrus Berry", "Safety Goggles")))

        assertEquals(listOf("Sun", "Rain"), sets().of(PokemonName("Incineroar")).map { it.name })
    }

    @Test
    fun aSetAnotherTeamHasIsOnlyKeptOnceAsTheLatestSaved() = runTest {
        repository.addFrom(team("Sun", incineroar))
        repository.addFrom(team("Rain", incineroar))

        assertEquals(listOf("Rain"), sets().of(PokemonName("Incineroar")).map { it.name })
    }
}

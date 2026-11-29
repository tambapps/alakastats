package com.tambapps.pokemon.alakastats.infrastructure.repository

import com.tambapps.pokemon.ItemName
import com.tambapps.pokemon.PokemonName
import com.tambapps.pokemon.alakastats.domain.model.BestOf
import com.tambapps.pokemon.alakastats.domain.model.ShowdownReplayPlayer
import com.tambapps.pokemon.alakastats.domain.model.ShowdownReplaySummary
import com.tambapps.pokemon.alakastats.domain.model.UserName
import io.github.xxfast.kstore.Codec
import com.tambapps.pokemon.alakastats.infrastructure.repository.storage.entity.ShowdownReplaySummaryEntity
import io.github.xxfast.kstore.storeOf
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class KStoreShowdownReplayRepositoryTest {

    private class MemoryCodec<T : Any> : Codec<T> {
        var value: T? = null
        override suspend fun encode(value: T?) { this.value = value }
        override suspend fun decode(): T? = value
    }

    private val daysCodecs = mutableMapOf<String, MemoryCodec<List<Long>>>()
    private val dayCodecs = mutableMapOf<Pair<String, Long>, MemoryCodec<List<ShowdownReplaySummaryEntity>>>()
    private val formatsCodec = MemoryCodec<List<String>>()

    private fun repository(formatIdsBeforeIndex: List<String> = emptyList()) = KStoreShowdownReplayRepository(
        daysStore = { formatId -> storeOf(daysCodecs.getOrPut(formatId) { MemoryCodec() }, enableCache = false) },
        dayStore = { formatId, day -> storeOf(dayCodecs.getOrPut(formatId to day) { MemoryCodec() }, enableCache = false) },
        formatsStore = storeOf(formatsCodec, enableCache = false),
        formatIdsBeforeIndex = formatIdsBeforeIndex,
    )

    private val repository = repository()

    private fun replay(id: String, uploadTime: Long, rating: Int? = 1500) = ShowdownReplaySummary(
        id = id,
        formatId = "gen9vgc",
        uploadTime = uploadTime,
        rating = rating,
        winner = UserName("Alaka"),
        players = listOf(
            ShowdownReplayPlayer(UserName("Alaka"), listOf(PokemonName("whimsicott"), PokemonName("garchomp")), listOf(ItemName("focus-sash"), null), listOf(PokemonName("whimsicott")), 1500, 1520),
            ShowdownReplayPlayer(UserName("Opponent"), listOf(PokemonName("pelipper")), emptyList(), emptyList(), null, null),
        ),
        bestOf = BestOf(1, 3, "series"),
    )

    @Test
    fun theSavedReplaysAreListedAsTheyWere() = runTest {
        val replays = listOf(replay("a", 100), replay("b", 200, rating = null))
        repository.save("gen9vgc", replays)
        assertEquals(replays, repository.list("gen9vgc"))
    }

    @Test
    fun theReplaysAreSavedByDayOfUpload() = runTest {
        repository.save("gen9vgc", listOf(replay("a", 100), replay("b", 86_400 + 5), replay("c", 200)))
        assertEquals(listOf(0L, 1L), daysCodecs.getValue("gen9vgc").value)
        assertEquals(setOf("gen9vgc" to 0L, "gen9vgc" to 1L), dayCodecs.keys)
    }

    @Test
    fun aSaveAddsToTheSavedReplaysAndReplacesTheSameOnes() = runTest {
        repository.save("gen9vgc", listOf(replay("a", 100), replay("b", 200)))
        repository.save("gen9vgc", listOf(replay("b", 200, rating = 1700), replay("c", 86_400 * 2)))
        val saved = repository.list("gen9vgc")
        assertEquals(listOf("a", "b", "c"), saved.map { it.id })
        assertEquals(1700, saved.single { it.id == "b" }.rating)
        assertEquals(listOf(0L, 2L), daysCodecs.getValue("gen9vgc").value)
    }

    @Test
    fun deletedReplaysAreNotListedAnymore() = runTest {
        val a = replay("a", 100)
        val b = replay("b", 200)
        val c = replay("c", 86_400 + 5)
        repository.save("gen9vgc", listOf(a, b, c))
        repository.delete("gen9vgc", listOf(b))
        assertEquals(listOf("a", "c"), repository.list("gen9vgc").map { it.id })
        assertEquals(listOf(0L, 1L), daysCodecs.getValue("gen9vgc").value)
    }

    @Test
    fun aDayWithoutReplaysLeftIsDeleted() = runTest {
        repository.save("gen9vgc", listOf(replay("a", 100), replay("b", 86_400 + 5)))
        repository.delete("gen9vgc", listOf(replay("b", 86_400 + 5)))
        assertEquals(listOf(0L), daysCodecs.getValue("gen9vgc").value)
        assertEquals(null, dayCodecs.getValue("gen9vgc" to 1L).value)
        assertEquals(listOf("a"), repository.list("gen9vgc").map { it.id })
    }

    @Test
    fun theStorageTellsHowManyReplaysAreSavedAndTheirSize() = runTest {
        assertEquals(0, repository.storage("gen9vgc").count)
        assertEquals(0L, repository.storage("gen9vgc").bytes)
        repository.save("gen9vgc", listOf(replay("a", 100), replay("b", 86_400 + 5)))
        val storage = repository.storage("gen9vgc")
        assertEquals(2, storage.count)
        assertTrue(storage.bytes > 0)
    }

    @Test
    fun deletingAFormatDeletesAllItsDays() = runTest {
        repository.save("gen9vgc", listOf(replay("a", 100), replay("b", 86_400 + 5)))
        repository.save("gen9vgcbo3", listOf(replay("c", 100)))
        repository.deleteAll("gen9vgc")
        assertEquals(emptyList(), repository.list("gen9vgc"))
        assertEquals(null, daysCodecs.getValue("gen9vgc").value)
        assertEquals(null, dayCodecs.getValue("gen9vgc" to 0L).value)
        assertEquals(listOf("c"), repository.list("gen9vgcbo3").map { it.id })
    }

    @Test
    fun eachFormatHasItsOwnReplays() = runTest {
        repository.save("gen9vgc", listOf(replay("a", 100)))
        repository.save("gen9vgcbo3", listOf(replay("b", 100)))
        assertEquals(listOf("a"), repository.list("gen9vgc").map { it.id })
        assertEquals(listOf("b"), repository.list("gen9vgcbo3").map { it.id })
        assertEquals(emptyList(), repository.list("other"))
    }

    @Test
    fun theFormatsHavingReplaysAreListed() = runTest {
        assertEquals(emptyList(), repository.formatIds())
        repository.save("gen9vgc", listOf(replay("a", 100)))
        repository.save("gen9vgcbo3", listOf(replay("b", 100)))
        repository.save("gen9vgc", listOf(replay("c", 200)))
        assertEquals(listOf("gen9vgc", "gen9vgcbo3"), repository.formatIds())
    }

    @Test
    fun aSaveWithoutReplaysDoesntListItsFormat() = runTest {
        repository.save("gen9vgc", emptyList())
        assertEquals(emptyList(), repository.formatIds())
    }

    @Test
    fun aFormatWhoseReplaysAreAllDeletedIsNotListedAnymore() = runTest {
        repository.save("gen9vgc", listOf(replay("a", 100), replay("b", 86_400 + 5)))
        repository.save("gen9vgcbo3", listOf(replay("c", 100)))
        repository.delete("gen9vgc", listOf(replay("a", 100)))
        assertEquals(listOf("gen9vgc", "gen9vgcbo3"), repository.formatIds())
        repository.delete("gen9vgc", listOf(replay("b", 86_400 + 5)))
        assertEquals(listOf("gen9vgcbo3"), repository.formatIds())
        repository.deleteAll("gen9vgcbo3")
        assertEquals(emptyList(), repository.formatIds())
    }

    // e.g. the replays of a regulation removed before the formats were listed: they can still be found and deleted
    @Test
    fun theFormatsHavingReplaysBeforeTheyWereListedAreFound() = runTest {
        repository().save("gen9vgc2025regi", listOf(replay("a", 100)))
        repository().save("gen9vgc2025regh", listOf(replay("b", 100)))
        // as saved by a version not listing the formats
        formatsCodec.value = null

        val repository = repository(formatIdsBeforeIndex = listOf("gen9vgc2025regi", "gen9vgc2025regibo3", "gen9vgc2026regf"))

        assertEquals(listOf("gen9vgc2025regi"), repository.formatIds())
        assertEquals(listOf("gen9vgc2025regi"), formatsCodec.value)
        repository.save("gen9vgc", listOf(replay("c", 100)))
        assertEquals(listOf("gen9vgc2025regi", "gen9vgc"), repository.formatIds())
    }

    @Test
    fun theFormatsThatCouldHaveReplaysBeforeTheyWereListedAreTheAppsOnesBo1AndBo3() {
        assertTrue("gen9vgc2025regi" in SHOWDOWN_FORMAT_IDS_BEFORE_INDEX)
        assertTrue("gen9vgc2025regibo3" in SHOWDOWN_FORMAT_IDS_BEFORE_INDEX)
        assertTrue("gen9championsvgc2026regmcbo3" in SHOWDOWN_FORMAT_IDS_BEFORE_INDEX)
        assertEquals(12, SHOWDOWN_FORMAT_IDS_BEFORE_INDEX.size)
    }
}

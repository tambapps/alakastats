package com.tambapps.pokemon.alakastats.infrastructure.repository

import com.tambapps.pokemon.alakastats.domain.model.ShowdownBotCheck
import com.tambapps.pokemon.alakastats.domain.model.toShowdownUserId
import com.tambapps.pokemon.alakastats.domain.repository.ShowdownBotRepository
import com.tambapps.pokemon.alakastats.infrastructure.repository.storage.entity.ShowdownPlayerCheckEntity
import io.github.xxfast.kstore.KStore
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.get
import io.ktor.http.HttpStatusCode
import io.ktor.http.isSuccess
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.serialization.Serializable
import kotlin.time.Clock

private const val SHOWDOWN_USERS_URL = "https://pokemonshowdown.com/users"

// the group of the accounts Showdown's staff marked as bots
private const val BOT_GROUP = 10

// an account may be marked as a bot, or not anymore, after it was looked up
private const val CHECK_MAX_AGE_SECONDS = 7 * 86_400L

// players kept each time this many are looked up: what was before a cancellation is
private const val SAVE_BATCH_SIZE = 50

// requests to Showdown at once, not to overload it
private const val PARALLEL_REQUESTS = 4

@Serializable
private data class ShowdownUser(val group: Int = 0)

/**
 * Looks the players up on Showdown, whose profiles tell their group. What was found is kept on the device
 *
 * @param store the players looked up, by their Showdown id
 */
class HttpShowdownBotRepository(
    private val httpClient: HttpClient,
    private val store: KStore<Map<String, ShowdownPlayerCheckEntity>>,
    private val clock: Clock = Clock.System,
) : ShowdownBotRepository {

    override suspend fun check(userNames: Collection<String>, onProgress: (ShowdownBotCheck) -> Unit): ShowdownBotCheck {
        val ids = userNames.map(::toShowdownUserId).filter { it.isNotEmpty() }.toSet()
        val known = store.get().orEmpty()
        val now = clock.now().epochSeconds
        val toLookUp = ids.filter { id -> known[id]?.isRecent(now) != true }
        // a bot stays one until looked up again
        var check = ShowdownBotCheck(
            bots = ids.filterTo(mutableSetOf()) { known[it]?.bot == true },
            done = ids.size - toLookUp.size,
            total = ids.size,
        )
        onProgress(check)
        val semaphore = Semaphore(PARALLEL_REQUESTS)
        for (batch in toLookUp.chunked(SAVE_BATCH_SIZE)) {
            val found = coroutineScope {
                batch.map { id ->
                    async {
                        val isBot = semaphore.withPermit { isBot(id) }
                        check = check.copy(
                            bots = when (isBot) {
                                true -> check.bots + id
                                false -> check.bots - id
                                null -> check.bots
                            },
                            done = check.done + 1,
                            failed = if (isBot == null) check.failed + id else check.failed,
                        )
                        onProgress(check)
                        isBot?.let { id to ShowdownPlayerCheckEntity(it, now) }
                    }
                }.awaitAll()
            }.filterNotNull()
            // the players to look up again anyway are dropped, for the store not to grow forever
            store.update { saved -> saved.orEmpty().filterValues { it.bot || it.isRecent(now) } + found }
        }
        return check
    }

    /** Whether the player is a bot, null when Showdown couldn't tell */
    private suspend fun isBot(id: String): Boolean? = try {
        val response = httpClient.get("$SHOWDOWN_USERS_URL/$id.json")
        when {
            // a name without an account: a bot has one
            response.status == HttpStatusCode.NotFound -> false
            response.status.isSuccess() -> response.body<ShowdownUser>().group == BOT_GROUP
            else -> null
        }
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }

    private fun ShowdownPlayerCheckEntity.isRecent(now: Long) = now - checkedAt < CHECK_MAX_AGE_SECONDS
}

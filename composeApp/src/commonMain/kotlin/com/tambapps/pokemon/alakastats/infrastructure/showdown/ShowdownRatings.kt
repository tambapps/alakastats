package com.tambapps.pokemon.alakastats.infrastructure.showdown

import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsText
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlin.math.roundToInt

/**
 * A user's rating on a ladder of Showdown
 * @param gxe the chance to win against a random player of the ladder, in percent
 */
data class ShowdownRating(val elo: Int, val gxe: Double?, val wins: Int, val losses: Int)

/**
 * The ratings of a user's page on Showdown (`https://pokemonshowdown.com/users/USERID.json`), by format id. Empty for a
 * user who never played on a ladder, null for an answer that isn't one
 */
fun parseUserRatings(body: String): Map<String, ShowdownRating>? {
    val user = runCatching { Json.parseToJsonElement(body) }.getOrNull() as? JsonObject ?: return null
    // an empty array rather than an object, for a user without rating
    val ratings = user["ratings"] as? JsonObject ?: return emptyMap()
    return ratings.mapNotNull { (formatId, rating) ->
        val fields = rating as? JsonObject ?: return@mapNotNull null
        val elo = (fields["elo"] as? JsonPrimitive)?.doubleOrNull ?: return@mapNotNull null
        formatId to ShowdownRating(
            elo = elo.roundToInt(),
            gxe = (fields["gxe"] as? JsonPrimitive)?.doubleOrNull,
            wins = (fields["w"] as? JsonPrimitive)?.intOrNull ?: 0,
            losses = (fields["l"] as? JsonPrimitive)?.intOrNull ?: 0,
        )
    }.toMap()
}

/**
 * Reads the users' ratings on Showdown's ladders, from their public page, which any origin can read (the web too)
 */
class ShowdownRatingsClient(private val httpClient: HttpClient) {

    /** @return the user's ratings by format id, null when they couldn't be read */
    suspend fun ratings(userName: String): Map<String, ShowdownRating>? = try {
        parseUserRatings(httpClient.get("$USERS_URL/${showdownId(userName)}.json").bodyAsText())
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }

    private companion object {
        const val USERS_URL = "https://pokemonshowdown.com/users"
    }
}

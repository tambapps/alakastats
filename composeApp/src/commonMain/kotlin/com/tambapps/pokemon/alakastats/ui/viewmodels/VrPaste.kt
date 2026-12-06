package com.tambapps.pokemon.alakastats.ui.viewmodels

import arrow.core.Either
import com.tambapps.pokemon.alakastats.domain.error.DomainError
import com.tambapps.pokemon.alakastats.domain.error.NetworkError
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsText
import io.ktor.http.isSuccess
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/*
 * VRPaste (vrpastes.com), Victory Road's alternative to PokePaste. Its pages show no raw text: they load the paste from
 * an undocumented JSON API, the one used here, so this may break if they change it
 */

private val VR_PASTE_URL = Regex("""^https?://(?:www\.)?vrpastes\.com/([A-Za-z0-9_-]+)/?(?:[?#].*)?$""", RegexOption.IGNORE_CASE)
private const val VR_PASTE_API_URL = "https://vrpaste-backend.vercel.app/api/paste"

private val vrPasteJson = Json { ignoreUnknownKeys = true }

fun isVrPasteUrl(url: String): Boolean = VR_PASTE_URL.matches(url.trim())

internal fun vrPasteId(url: String): String? = VR_PASTE_URL.matchEntire(url.trim())?.groupValues?.get(1)

/**
 * The text of a VRPaste, in the PokePaste format, from its page's URL
 */
suspend fun HttpClient.fetchVrPaste(url: String): Either<DomainError, String> = Either.catch {
    val id = requireNotNull(vrPasteId(url)) { "not a VRPaste URL" }
    val response = get("$VR_PASTE_API_URL/$id?lang=en")
    check(response.status.isSuccess()) { "the server answered ${response.status}" }
    val paste = vrPasteJson.decodeFromString<VrPaste>(response.bodyAsText())
    check(!paste.hasPassword && !paste.isEncrypted) { "it is password protected" }
    check(paste.teams.isNotEmpty()) { "it has no Pokémon" }
    paste.toPokePasteString()
}.mapLeft { error -> NetworkError(error.message ?: "unknown error", error) }

@Serializable
internal data class VrPaste(
    val teams: List<VrPastePokemon> = emptyList(),
    val hasPassword: Boolean = false,
    @SerialName("is_encrypted") val isEncrypted: Boolean = false,
) {
    fun toPokePasteString(): String = teams.joinToString("\n\n") { it.toPokePasteString() }
}

@Serializable
internal data class VrPastePokemon(
    val name: String? = null,
    val species: String? = null,
    val gender: String? = null,
    val item: String? = null,
    val ability: String? = null,
    val level: Int? = null,
    val shiny: Boolean = false,
    val teraType: String? = null,
    val evs: Map<String, Int>? = null,
    val ivs: Map<String, Int>? = null,
    val nature: String? = null,
    val moves: List<String> = emptyList(),
) {
    fun toPokePasteString(): String = buildList {
        val species = species?.takeIf { it.isNotBlank() } ?: name ?: "Unknown"
        var header = if (!name.isNullOrBlank() && name != species) "$name ($species)" else species
        if (gender == "M" || gender == "F") header += " ($gender)"
        if (!item.isNullOrBlank()) header += " @ $item"
        add(header)
        if (!ability.isNullOrBlank()) add("Ability: $ability")
        level?.let { add("Level: $it") }
        if (shiny) add("Shiny: Yes")
        if (!teraType.isNullOrBlank()) add("Tera Type: $teraType")
        statsLine(evs) { it > 0 }?.let { add("EVs: $it") }
        statsLine(ivs) { it != 31 }?.let { add("IVs: $it") }
        if (!nature.isNullOrBlank()) add("$nature Nature")
        moves.forEach { add("- $it") }
    }.joinToString("\n")

    /**
     * The stats as the PokePaste format writes them, e.g. "252 Atk / 4 SpD", in their usual order
     */
    private fun statsLine(stats: Map<String, Int>?, shown: (Int) -> Boolean): String? =
        STAT_NAMES.mapNotNull { (key, statName) ->
            stats?.get(key)?.takeIf(shown)?.let { "$it $statName" }
        }.takeIf { it.isNotEmpty() }?.joinToString(" / ")

    private companion object {
        val STAT_NAMES = listOf("hp" to "HP", "atk" to "Atk", "def" to "Def", "spa" to "SpA", "spd" to "SpD", "spe" to "Spe")
    }
}

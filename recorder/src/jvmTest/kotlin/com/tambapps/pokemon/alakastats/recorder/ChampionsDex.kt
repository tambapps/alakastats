package com.tambapps.pokemon.alakastats.recorder

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import java.util.zip.GZIPInputStream

/** the French names of the Champions Pokédex of the app */
internal fun championsDex(): RecorderDex {
    val file = File("../composeApp/src/commonMain/composeResources/files/pokedex/champions.json")
    val json = Json.parseToJsonElement(file.readText()).jsonObject
    fun named(key: String, filter: (JsonObject) -> Boolean = { true }) = json.getValue(key).jsonArray
        .map { it.jsonObject }
        .filter(filter)
        .mapNotNull { o ->
            val name = o["nameFr"]?.jsonPrimitive?.content ?: return@mapNotNull null
            RecorderDex.Named(o.getValue("id").jsonPrimitive.content, name)
        }
    val species = json.getValue("species").jsonArray.map { it.jsonObject }
    fun JsonObject.string(key: String) = get(key)?.let { (it as? JsonPrimitive)?.contentOrNull }
    fun JsonObject.strings(key: String) = get(key)?.let { it as? JsonArray }?.map { it.jsonPrimitive.content }.orEmpty()
    return RecorderDex(
        species = named("species") { it["isMega"]?.jsonPrimitive?.booleanOrNull != true },
        items = named("items"),
        abilities = named("abilities"),
        moves = named("moves"),
        learnsets = species.associate { it.getValue("id").jsonPrimitive.content to it.strings("moves").toSet() },
        speciesAbilities = species.associate { s ->
            s.getValue("id").jsonPrimitive.content to (s.strings("abilities") + listOfNotNull(s.string("hiddenAbility"))).toSet()
        },
        // charizard-mega-y: charizardite-y, of charizard
        megaStones = species.mapNotNull { s -> s.string("megaStone")?.let { stone -> s.string("megaOf")?.let { stone to it } } }
            .toMap(),
        foreignSpecies = species.filter { it["isMega"]?.jsonPrimitive?.booleanOrNull != true }
            .mapNotNull { s -> s.string("name")?.let { RecorderDex.Named(s.getValue("id").jsonPrimitive.content, it) } },
        speciesTypes = species.filter { it["isMega"]?.jsonPrimitive?.booleanOrNull != true }
            .associate { it.getValue("id").jsonPrimitive.content to it.strings("types") },
    )
}

/** the text read by Vision on a video, a frame every 0.5 s, from a gzipped resource */
internal fun transcript(resource: String): List<FrameText> = ChampionsDexMarker::class.java.getResourceAsStream(resource)!!
    .let { GZIPInputStream(it).readBytes().decodeToString() }
    .let { Json.decodeFromString(it) }

private object ChampionsDexMarker

package com.tambapps.pokemon.alakastats.recorder

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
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
    return RecorderDex(
        species = named("species") { it["isMega"]?.jsonPrimitive?.booleanOrNull != true },
        items = named("items"),
        abilities = named("abilities"),
        moves = named("moves"),
    )
}

/** the text read by Vision on a video, a frame every 0.5 s, from a gzipped resource */
internal fun transcript(resource: String): List<FrameText> = ChampionsDexMarker::class.java.getResourceAsStream(resource)!!
    .let { GZIPInputStream(it).readBytes().decodeToString() }
    .let { Json.decodeFromString(it) }

private object ChampionsDexMarker

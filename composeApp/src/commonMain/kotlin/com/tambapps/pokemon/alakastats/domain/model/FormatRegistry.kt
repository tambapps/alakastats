package com.tambapps.pokemon.alakastats.domain.model

import com.tambapps.pokemon.Mechanic
import kotlin.concurrent.Volatile

/** A regulation the app knows, as declared in files/formats/index.json */
data class FormatDeclaration(
    val format: Format,
    val displayedName: String,
    val allowedMechanics: List<Mechanic>,
    val pokemonLevel: Int?,
    /** The regulation's id on Pokémon Showdown, in best of 1, null for none */
    val showdownId: String?,
)

/** The regulations declared in files/formats/index.json, in the order they're proposed, and the one played now */
data class FormatIndex(val declarations: List<FormatDeclaration>, val current: Format) {
    companion object {
        val EMPTY = FormatIndex(emptyList(), Format.NONE)
    }
}

/**
 * The regulations the app knows, and the one played now. Filled once at start (see App), before any screen reads a
 * [Format]: until then, no format is a regulation
 */
object FormatRegistry {

    private class Content(val declarations: Map<Format, FormatDeclaration>, val regulations: List<Format>, val current: Format)

    @Volatile
    private var content = Content(emptyMap(), emptyList(), Format.NONE)

    val isLoaded: Boolean get() = content.declarations.isNotEmpty()

    /** The regulations, in the order they're proposed */
    val regulations: List<Format> get() = content.regulations

    /** The regulation played now, none if none is declared */
    val current: Format get() = content.current

    fun declaration(format: Format): FormatDeclaration? = content.declarations[format]

    /** The index's current regulation is the first of its regulations when it isn't one of them */
    fun set(index: FormatIndex) {
        val formats = index.declarations.map { it.format }.distinct()
        content = Content(
            declarations = index.declarations.associateBy { it.format },
            regulations = formats,
            current = index.current.takeIf { it in formats } ?: formats.firstOrNull() ?: Format.NONE,
        )
    }
}

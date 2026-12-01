package com.tambapps.pokemon.alakastats.infrastructure.datafiles

import alakastats.composeapp.generated.resources.Res

/**
 * The data files of the app, by their path in its resources (e.g. files/formats/index.json): the regulations, their
 * legal Pokémon and the Pokédex
 */
fun interface DataFiles {
    suspend fun read(path: String): ByteArray
}

/** The files bundled with the app. On the web, they're the deployed ones: always the newest */
object BundledDataFiles : DataFiles {
    override suspend fun read(path: String): ByteArray = Res.readBytes(path)
}

/**
 * Gets the newest data files, on the platforms that can't otherwise have them without a new version of the app (the
 * mobile ones)
 */
fun interface DataFilesUpdates {

    /** Checks for newer files, unless it was done recently. Never fails: offline, it's for the next time */
    suspend fun updateIfStale()

    companion object {
        /** The web app is always up to date */
        val NONE = DataFilesUpdates {}
    }
}

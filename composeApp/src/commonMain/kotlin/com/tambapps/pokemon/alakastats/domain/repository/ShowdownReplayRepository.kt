package com.tambapps.pokemon.alakastats.domain.repository

import com.tambapps.pokemon.alakastats.domain.model.ShowdownReplayStorage
import com.tambapps.pokemon.alakastats.domain.model.ShowdownReplaySummary

/**
 * The public Showdown replays saved on the device, by format
 */
interface ShowdownReplayRepository {

    /** @param formatId the format's id on Showdown, e.g. gen9championsvgc2026regmcbo3 */
    suspend fun list(formatId: String): List<ShowdownReplaySummary>

    /** Adds the replays to the saved ones of their format, a replay already saved being replaced */
    suspend fun save(formatId: String, replays: List<ShowdownReplaySummary>)

    /** Deletes saved replays of the format */
    suspend fun delete(formatId: String, replays: List<ShowdownReplaySummary>)

    /** Deletes all the saved replays of the format */
    suspend fun deleteAll(formatId: String)

    /** How many replays of the format are saved, and the room they take */
    suspend fun storage(formatId: String): ShowdownReplayStorage

    /**
     * The formats having saved replays, the ones the app no longer knows included (e.g. a removed regulation), for
     * them to be found and deleted
     */
    suspend fun formatIds(): List<String>
}

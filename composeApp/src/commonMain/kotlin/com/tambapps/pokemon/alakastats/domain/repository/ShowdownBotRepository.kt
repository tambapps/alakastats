package com.tambapps.pokemon.alakastats.domain.repository

import com.tambapps.pokemon.alakastats.domain.model.ShowdownBotCheck

/**
 * Tells the Showdown players that are bots: the accounts Showdown's staff marked as such. A bot they don't know of isn't
 * told apart from a person
 */
interface ShowdownBotRepository {

    /**
     * To call from a single thread, e.g. the main one: the players are looked up several at once
     *
     * @param userNames the players' names, whatever their case
     * @param onProgress called with what's known at first, then after each player looked up on Showdown
     */
    suspend fun check(userNames: Collection<String>, onProgress: (ShowdownBotCheck) -> Unit = {}): ShowdownBotCheck
}

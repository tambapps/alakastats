package com.tambapps.pokemon.alakastats.domain.repository

import com.tambapps.pokemon.alakastats.domain.model.FormatIndex

interface FormatIndexRepository {

    /** The regulations the app knows, and the one played now */
    suspend fun get(): FormatIndex

}

package com.tambapps.pokemon.alakastats.domain.repository

import com.tambapps.pokemon.alakastats.domain.model.Format
import com.tambapps.pokemon.alakastats.domain.model.StaticFormatData

interface StaticFormatDataRepository {

    /** The static data of a regulation, empty when it has none (e.g. no regulation) */
    suspend fun get(format: Format): StaticFormatData

}

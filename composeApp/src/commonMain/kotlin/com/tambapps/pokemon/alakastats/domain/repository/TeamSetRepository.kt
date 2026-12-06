package com.tambapps.pokemon.alakastats.domain.repository

import arrow.core.Either
import com.tambapps.pokemon.alakastats.domain.error.StorageError
import com.tambapps.pokemon.alakastats.domain.model.Teamlytics

/**
 * The sets of the pokemon of the teams the user saved on this device, proposed in the damage calc like the preset ones.
 * Kept when their team is deleted
 */
interface TeamSetRepository : PresetSetRepository {

    /**
     * Add the sets of [team]'s pokemon, named after the team, replacing the ones of its previous save. A set another
     * team already has is only kept once, as the latest saved one
     */
    suspend fun addFrom(team: Teamlytics): Either<StorageError, Unit>
}

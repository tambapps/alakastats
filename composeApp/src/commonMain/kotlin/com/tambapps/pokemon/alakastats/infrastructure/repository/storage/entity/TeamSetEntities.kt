package com.tambapps.pokemon.alakastats.infrastructure.repository.storage.entity

import com.tambapps.pokemon.alakastats.infrastructure.repository.PresetSetEntity
import kotlinx.serialization.Serializable

/**
 * The set of a pokemon of a team saved on this device, named after its team
 *
 * @param teamId the team it comes from, whose next save replaces its sets
 * @param species the pokemon's name in its team's paste
 */
@Serializable
data class TeamSetEntity(
    val teamId: String,
    val species: String,
    val set: PresetSetEntity,
)

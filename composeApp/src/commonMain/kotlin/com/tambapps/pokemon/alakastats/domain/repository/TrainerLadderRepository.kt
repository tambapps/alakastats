package com.tambapps.pokemon.alakastats.domain.repository

import arrow.core.Either
import com.tambapps.pokemon.alakastats.domain.error.LoadTrainerLadderError
import com.tambapps.pokemon.alakastats.domain.model.Cached
import com.tambapps.pokemon.alakastats.domain.model.LadderFormat
import com.tambapps.pokemon.alakastats.domain.model.TrainerLadder

interface TrainerLadderRepository {

    /** The ladder last downloaded, kept on the device, null if it never was */
    suspend fun cached(format: LadderFormat): Cached<TrainerLadder>?

    /** Downloads the ladder, and keeps it on the device */
    suspend fun fetch(format: LadderFormat): Either<LoadTrainerLadderError, Cached<TrainerLadder>>
}
